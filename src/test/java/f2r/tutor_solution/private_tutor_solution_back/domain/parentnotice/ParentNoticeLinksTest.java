package f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.AcademyAssistantAdapter;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ParentNoticeLinksTest {
  final ParentNoticeDraftRepository drafts = mock(ParentNoticeDraftRepository.class);
  final ParentNoticeLinkRepository links = mock(ParentNoticeLinkRepository.class);
  final AcademyAssistantAdapter academy = mock(AcademyAssistantAdapter.class);
  final AcademyRepository academies = mock(AcademyRepository.class);
  final ParentNoticeLinks service = new ParentNoticeLinks(drafts, links, mock(ParentNoticeService.class),
      academy, academies, mock(EasyTutorAccessService.class), mock(CoordIdentityRepository.class));
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "fixture", "TUTOR");

  @Test void givenPrivateDraft_whenExplicitlyShared_thenOnlyItsFullPublicFieldsAreReturned() throws Exception {
    // given
    String body = "가".repeat(900);
    var draft = mock(ParentNoticeDraft.class);
    when(draft.getId()).thenReturn("one");
    when(draft.getTitle()).thenReturn("수업 안내");
    when(draft.getBody()).thenReturn(body);
    when(drafts.lockForShare("one", 7L, "TUTOR")).thenReturn(Optional.of(draft));
    when(drafts.findById("one")).thenReturn(Optional.of(draft));
    var school = mock(Academy.class);
    when(academies.findById(3L)).thenReturn(Optional.of(school));
    when(school.getName()).thenReturn("연습 학원");
    when(academy.codiOwnerAcademyId(owner)).thenReturn(3L);
    var saved = new HashMap<String,ParentNoticeLink>();
    when(links.save(any(ParentNoticeLink.class))).thenAnswer(i -> {
      ParentNoticeLink l = i.getArgument(0); saved.put(l.tokenHash,l); return l;
    });
    when(links.findByTokenHashAndExpiresAtAfter(anyString(), any())).thenAnswer(i ->
        Optional.ofNullable(saved.get(i.<String>getArgument(0))).filter(l -> l.expiresAt.isAfter(i.getArgument(1))));
    doAnswer(i -> {saved.values().removeIf(l -> l.draftId.equals(i.getArgument(0))); return null;})
        .when(links).deleteByDraftId(anyString());
    // when
    assertThatThrownBy(() -> service.issue(owner, "one", false)).isInstanceOf(ResponseStatusException.class);
    assertThat(saved).isEmpty();
    String token = service.issue(owner, "one", true).substring("/parent-notices/read/".length());
    // then
    assertThat(token).matches("[a-zA-Z0-9_-]{43}");
    assertThat(saved.keySet()).singleElement().asString().matches("[a-f0-9]{64}").isNotEqualTo(token);
    assertThat(service.read(token)).isEqualTo(new ParentNoticeLinks.Page("연습 학원","수업 안내",body));
    verify(drafts, never()).findById("two");
    assertThatThrownBy(() -> service.issue(owner,"two",true)).hasMessageContaining("404");
    var first = saved.values().iterator().next();
    assertThat(first.expiresAt).isBetween(Instant.now().plusSeconds(30L*86400-10), Instant.now().plusSeconds(30L*86400+10));
    first.expiresAt = Instant.now().minusSeconds(1);
    assertThatThrownBy(() -> service.read(token)).hasMessageContaining("404");
    String other = service.issue(owner,"one",true).substring("/parent-notices/read/".length());
    assertThat(other).isNotEqualTo(token);
    service.revoke(owner,"one");
    assertThatThrownBy(() -> service.read(other)).hasMessageContaining("404");
    assertThatThrownBy(() -> service.read("one")).hasMessageContaining("404");
  }
}
