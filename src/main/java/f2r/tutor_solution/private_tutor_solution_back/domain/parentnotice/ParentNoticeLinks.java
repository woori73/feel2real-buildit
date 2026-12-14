package f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.AcademyAssistantAdapter;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

interface ParentNoticeLinkRepository extends JpaRepository<ParentNoticeLink, String> {
  Optional<ParentNoticeLink> findByTokenHashAndExpiresAtAfter(String hash, Instant at);
  void deleteByDraftId(String draftId);
}

@Service
@RequiredArgsConstructor
class ParentNoticeLinks {
  record Page(String academy, String title, String body) {}
  private static final SecureRandom RANDOM = new SecureRandom();
  private final ParentNoticeDraftRepository drafts;
  private final ParentNoticeLinkRepository links;
  private final ParentNoticeService notices;
  private final AcademyAssistantAdapter academy;
  private final AcademyRepository academies;
  private final EasyTutorAccessService access;
  private final CoordIdentityRepository roster;

  @Transactional
  public String issue(AuthenticatedPrincipal owner, String id, boolean confirmed) {
    notices.requireOwner(owner);
    var draft = drafts.lockForShare(id, owner.userId(), owner.role()).orElseThrow(ParentNoticeLinks::missing);
    if (!confirmed) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "공유할 문구를 확인해 주세요.");
    long academyId = academy.codiOwnerAcademyId(owner);
    String name = academies.findById(academyId).orElseThrow(ParentNoticeLinks::missing).getName();
    String text = draft.getTitle() + "\n" + draft.getBody();
    if (text.matches("(?s).*(?<![0-9])0(?:2|[3-6][1-5]|70)[ .-]*[0-9]{3,4}[ .-]*[0-9]{4}(?![0-9]).*")
        || !McpRedaction.text(text).equals(text) || text.matches("(?s).*01[0-9](?:[ .-]*[0-9]){7,8}.*")
        || access.allowedBusinesses(owner.forCodiAcademy(academyId)).stream()
            .flatMap(b -> roster.linkedNames(b.businessId()).stream())
            .anyMatch(n -> n != null && !n.isBlank() && text.contains(n))) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "학생 이름과 연락처를 뺀 뒤 공유해 주세요.");
    }
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    links.save(new ParentNoticeLink(hash(token), id, name, Instant.now().plus(Duration.ofDays(30))));
    return "/parent-notices/read/" + token;
  }

  @Transactional
  public void revoke(AuthenticatedPrincipal owner, String id) {
    notices.requireOwner(owner);
    var draft = drafts.lockForShare(id, owner.userId(), owner.role()).orElseThrow(ParentNoticeLinks::missing);
    links.deleteByDraftId(draft.getId());
  }

  @Transactional(readOnly = true)
  public Page read(String token) {
    if (!token.matches("[A-Za-z0-9_-]{43}")) throw missing();
    var link = links.findByTokenHashAndExpiresAtAfter(hash(token), Instant.now()).orElseThrow(ParentNoticeLinks::missing);
    var draft = drafts.findById(link.draftId).orElseThrow(ParentNoticeLinks::missing);
    return new Page(link.academyName, draft.getTitle(), draft.getBody());
  }

  private static String hash(String token) {
    return HexFormat.of().formatHex(org.apache.commons.codec.digest.DigestUtils.sha256(token.getBytes(StandardCharsets.US_ASCII)));
  }

  private static ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND); }
}
