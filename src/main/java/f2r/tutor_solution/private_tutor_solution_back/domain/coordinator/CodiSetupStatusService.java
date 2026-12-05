package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyCollectionFreshnessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CodiSetupStatusService {
  private final EasyTutorAccessService access;
  private final AcademyRepository academies;
  private final AcademyEasyBusinessLinkRepository links;
  private final CoordIdentityRepository students;
  private final EasyCollectionFreshnessService freshness;
  private final McpOAuth oauth;

  public record Item<T>(T value, boolean done, String next) {}

  public record Step(boolean done) {}

  public record Status(Item<String> academyName, Item<Boolean> businessConnected,
      Item<Long> enrolledStudents, Item<Long> classes, Item<Long> unassignedStudents,
      Item<Long> noFeeStudents, Item<Boolean> billedThisMonth, Item<String> ledgerLastCollectedOn,
      Item<Boolean> claudeConnected) {

    @com.fasterxml.jackson.annotation.JsonProperty("next")
    public List<String> next() {
      return Stream.of(academyName, businessConnected, claudeConnected, enrolledStudents, classes,
              unassignedStudents, noFeeStudents, billedThisMonth, ledgerLastCollectedOn)
          .filter(item -> !item.done()).map(Item::next).toList();
    }

    public Map<String, Step> appSteps() {
      Step connected = new Step(claudeConnected.done());
      return Map.of("claude", connected, "connect", connected,
          "academy", new Step(academyName.done() && businessConnected.done()),
          "students", new Step(enrolledStudents.done()), "ledger", new Step(ledgerLastCollectedOn.done()));
    }
  }

  public Status status(AuthenticatedPrincipal principal, Long businessId) {
    if (principal == null || !List.of("ADMIN", "TUTOR").contains(principal.role()))
      throw new AccessDeniedException("학원 원장 또는 관리자만 세팅을 확인할 수 있습니다.");
    String name;
    if ("ADMIN".equals(principal.role())) {
      if (businessId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "사업체를 선택해 주세요.");
      access.requireAllowedBusiness(principal, businessId);
      name = links.academyNamesForBusiness(businessId).stream().findFirst().orElse(null);
      if (name == null) businessId = null;
    } else {
      // Always authorize an explicit selector, even for an owner with no linked business.
      if (businessId != null) access.requireAllowedBusiness(principal, businessId);
      name = academies.findByTutor_UserId(principal.userId()).map(Academy::getName).orElse(null);
      if (businessId == null && name != null) {
        businessId = access.allowedBusinesses(principal).stream().map(EasyBusinessResponse::businessId)
            .findFirst().orElse(null);
        if (businessId != null) access.requireAllowedBusiness(principal, businessId);
      }
    }

    var now = Instant.now();
    boolean connected = oauth.connectionStatus(principal).stream().anyMatch(grant -> grant.activeAt(now));
    CoordIdentityRepository.SetupCounts counts = null;
    LocalDate collected = null;
    if (businessId != null) {
      var today = now.atZone(KstTime.ZONE).toLocalDate();
      counts = students.setupCounts(businessId, YearMonth.from(today).toString());
      collected = freshness.check(businessId, today).stream().map(EasyCollectionFreshnessService.Row::collectedOn)
          .filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
    }
    long enrolled = counts == null ? 0 : counts.getEnrolled();
    long classes = counts == null ? 0 : counts.getClasses();
    long unassigned = counts == null ? 0 : counts.getUnassigned();
    long noFee = counts == null ? 0 : counts.getNoFee();
    boolean billed = counts != null && counts.getBills() > 0;
    return new Status(
        new Item<>(name, name != null && !name.isBlank(), "우리 학원 이름 확인해 줘"),
        new Item<>(businessId != null, businessId != null, "우리 학원 사업체 연결을 확인해 줘"),
        new Item<>(enrolled, enrolled > 0, enrolled > 0 ? "학생 명단 확인해 줘" : "출석부 사진으로 학생 명단 등록해 줘"),
        new Item<>(classes, classes > 0, "우리 학원 반 목록을 확인해 줘"),
        new Item<>(unassigned, enrolled > 0 && unassigned == 0, "반 배정이 필요한 학생을 확인해 줘"),
        new Item<>(noFee, enrolled > 0 && noFee == 0, enrolled > 0 && noFee == 0 ? "기본 수강료 확인해 줘" : "학생별 수강료 알려 줄게"),
        new Item<>(billed, billed, billed ? "이번 달 청구 내역 확인해 줘" : "이번 달 수강료 청구해 줘"),
        new Item<>(collected == null ? null : collected.toString(), collected != null,
            collected != null ? "최근 장부 수집일 확인해 줘" : "통장 거래내역 장부에 넣어 줘"),
        new Item<>(connected, connected, "F2R 코디 연결 상태를 확인해 줘"));
  }
}
