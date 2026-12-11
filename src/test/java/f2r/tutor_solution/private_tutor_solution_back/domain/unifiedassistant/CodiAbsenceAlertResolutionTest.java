package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** 코디 대화에서 승인해 저장한 안내문이 「보강이 안 잡힌 결석」 알림 해결로 이어지는지. */
class CodiAbsenceAlertResolutionTest {
  private static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  private static final ParentNoticeService.Request NOTICE = new ParentNoticeService.Request(
      "b7a1c1f0-0000-4000-8000-000000000001", ParentNoticeService.Kind.NOTICE, "보강 안내", "보강 날짜를 알려 드릴게요.");

  private static CodiWorkAgent agent() {
    return new CodiWorkAgent(mock(ParentNoticeService.class), mock(DashboardAttendanceService.class),
        mock(CodiAgentModel.class), mock(AssistantModelBudget.class), null, null, null, null, null);
  }

  @SuppressWarnings("unchecked")
  private static ObjectProvider<CodiProactiveAlerts> provider(CodiProactiveAlerts alerts) {
    ObjectProvider<CodiProactiveAlerts> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(alerts);
    return provider;
  }

  @Test
  void givenSavedNotice_whenResolvingAbsenceAlert_thenPassesTitleAndBodyToAlerts() {
    // given
    var alerts = mock(CodiProactiveAlerts.class);
    var agent = agent();
    agent.proactiveAlerts(provider(alerts));

    // when
    agent.resolveAbsenceAlert(OWNER, 3L, NOTICE);

    // then
    verify(alerts).resolveByNotice(OWNER, 3L, "보강 안내", "보강 날짜를 알려 드릴게요.");
  }

  @Test
  void givenAlertsFailing_whenResolvingAbsenceAlert_thenSavedNoticeIsNotAffected() {
    // given
    var alerts = mock(CodiProactiveAlerts.class);
    doThrow(new IllegalStateException("db down")).when(alerts).resolveByNotice(any(), anyLong(), any(), any());
    var agent = agent();
    agent.proactiveAlerts(provider(alerts));

    // when / then
    assertThatCode(() -> agent.resolveAbsenceAlert(OWNER, 3L, NOTICE)).doesNotThrowAnyException();
  }

  @Test
  void givenNoAlertsBeanOrNoAcademy_whenResolvingAbsenceAlert_thenNothingHappens() {
    // given
    var alerts = mock(CodiProactiveAlerts.class);
    var wired = agent();
    wired.proactiveAlerts(provider(alerts));

    // when / then
    assertThatCode(() -> agent().resolveAbsenceAlert(OWNER, 3L, NOTICE)).doesNotThrowAnyException();
    wired.resolveAbsenceAlert(OWNER, null, NOTICE);
    verifyNoInteractions(alerts);
  }
}
