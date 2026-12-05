package f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.AcademyAssistantAdapter;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.UnifiedAssistantService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ParentNoticeOwnershipTest {
  private final AcademyAssistantAdapter academy = mock(AcademyAssistantAdapter.class);
  private final UnifiedAssistantService assistant = mock(UnifiedAssistantService.class);
  private final ParentNoticeStorage storage = mock(ParentNoticeStorage.class);
  private final f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository academies = mock(f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository.class);
  private final ParentNoticeService notices = new ParentNoticeService(
      mock(ParentNoticeDraftRepository.class), assistant, academy, storage, academies);

  @Test
  void givenAdminWithoutAnOwnerAcademy_whenReadingUsage_thenNoAcademyIsChargedOrDisclosed() {
    var admin = new AuthenticatedPrincipal(9L, "test-admin", "ADMIN");

    long confirmed = notices.monthlyConfirmed(admin);

    assertThat(confirmed).isZero();
    verify(assistant).actor(admin);
    verifyNoInteractions(academy, storage);
  }

  @Test
  void givenIncompleteOwnerContext_whenReadingUsage_thenNeverGuessAnAcademy() {
    var owner = new AuthenticatedPrincipal(10L, "test-owner", "TUTOR");
    when(academy.context(owner)).thenReturn(JsonNodeFactory.instance.objectNode()
        .put("role", "ACADEMY_OWNER"));

    assertThatThrownBy(() -> notices.monthlyConfirmed(owner))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
    verifyNoInteractions(storage);
  }
  @Test void givenDefaultAcademyChangedDuringModelCall_whenAgentSaves_then409BeforeInsertOrMeter() {
    // given
    var owner = new AuthenticatedPrincipal(10L,"test-owner","TUTOR");
    when(academy.context(owner)).thenReturn(JsonNodeFactory.instance.objectNode().put("role","ACADEMY_OWNER").put("academyId",2L));
    var request = new ParentNoticeService.Request(java.util.UUID.randomUUID().toString(),ParentNoticeService.Kind.NOTICE,"휴원","금요일 휴원");
    // when / then
    assertThatThrownBy(() -> notices.saveForAcademy(owner,request,ParentNoticeService.Source.DASHBOARD,1L))
        .isInstanceOfSatisfying(ResponseStatusException.class,e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    assertThatThrownBy(() -> notices.monthlyConfirmedForAcademy(owner,1L))
        .isInstanceOfSatisfying(ResponseStatusException.class,e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    verifyNoInteractions(storage);
  }


  @Test void givenAdminOwner_whenUsingCodi_thenBoundAcademyIsRecheckedBeforeUsingIt() {
    // given
    var principal = new AuthenticatedPrincipal(9L, "admin", "ADMIN").forCodiAcademy(12L);
    var owned = mock(f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy.class);
    when(owned.getAcademyId()).thenReturn(12L);
    when(academies.findByTutor_UserId(9L)).thenReturn(java.util.Optional.of(owned), java.util.Optional.empty());
    // when / then
    assertThat(notices.ownerAcademyId(principal)).isEqualTo(12L);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> notices.ownerAcademyId(principal))
        .isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(storage);
  }
}
