package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** 코디 대화에서 승인해 저장한 안내문이 「보강이 안 잡힌 결석」 알림의 어느 결석을 해결하는지(알림 단추로 연결된 것만). */
class CodiAbsenceAlertResolutionTest {
  private static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "TUTOR");

  private final ParentNoticeService notices = mock(ParentNoticeService.class);
  private final CodiAgentModel model = mock(CodiAgentModel.class);
  private final AssistantModelBudget budget = mock(AssistantModelBudget.class);
  private final CodiProactiveAlerts alerts = mock(CodiProactiveAlerts.class);

  private CodiWorkAgent agent() {
    return new CodiWorkAgent(notices, mock(DashboardAttendanceService.class), model, budget, null, null, null, null, null);
  }

  @SuppressWarnings("unchecked")
  private static ObjectProvider<CodiProactiveAlerts> provider(CodiProactiveAlerts alerts) {
    ObjectProvider<CodiProactiveAlerts> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(alerts);
    return provider;
  }

  private static CodiWorkAgent.Request ask(String text, String alertRef) {
    return new CodiWorkAgent.Request(UUID.randomUUID(), null, text, null, null, false, List.of(), false, null, List.of(),
        null, null, alertRef);
  }

  /** 안내문 초안을 만들고 승인 단추로 저장한다. */
  private void draftAndApprove(CodiWorkAgent agent, CodiWorkAgent.Request request, String title, String body) {
    when(notices.ownerAcademyId(any())).thenReturn(3L);
    when(budget.tryAcquireCodi(any())).thenReturn(true);
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(List.of(CodiAgentModel.Part.call(
        UUID.randomUUID().toString(), "save_parent_notice_draft", Map.of("title", title, "body", body))));
    var draft = agent.send(OWNER, request);
    String id = draft.cards().getFirst().id();
    when(model.workReply(anyList(), anyInt(), eq("f2r_confirm"))).thenReturn(List.of(CodiAgentModel.Part.call(
        UUID.randomUUID().toString(), "f2r_confirm", Map.of("draftId", id))));
    agent.send(OWNER, new CodiWorkAgent.Request(UUID.randomUUID(), draft.conversationId(), null,
        new CodiWorkAgent.Action("APPROVE", id, null)));
    verify(notices).saveForAcademy(eq(OWNER), any(), eq(ParentNoticeService.Source.DASHBOARD), eq(3L));
  }

  @Test
  void givenGeneralNoticeMentioningMakeup_whenApprovedWithoutAlertLink_thenNoAbsenceIsResolved() {
    // given
    var agent = agent();
    agent.proactiveAlerts(provider(alerts));

    // when: 알림 단추 없이 직접 쓴 공지(「보강」 포함)
    draftAndApprove(agent, ask("다음 주 보강 수업 일정 공지 써 줘", null), "보강 수업 일정", "다음 주 보강 수업이 있습니다.");

    // then
    verifyNoInteractions(alerts);
  }

  @Test
  void givenDraftFromStudentAsMakeupButton_whenApproved_thenOnlyAsAbsencesAreResolved() {
    // given: A 학생 단추가 붙인 연결값(10·11). B(12)는 붙지 않았다
    var agent = agent();
    agent.proactiveAlerts(provider(alerts));

    // when
    draftAndApprove(agent, ask("김○수(중2반, 12월 8일) 학부모님께 보낼 보강 안내문 초안 써 줘", "ABSENCE_MAKEUP:10-11"),
        "보강 안내", "보강 날짜를 알려 드릴게요.");

    // then
    verify(alerts).resolveByNotice(OWNER, 3L, List.of(10L, 11L));
  }

  @Test
  void givenMalformedAlertLink_whenRequestIsBuilt_thenLinkIsDropped() {
    // given / when
    var request = ask("보강 안내문 써 줘", "ABSENCE_MAKEUP:10;DROP");

    // then
    assertThat(request.alertRef()).isNull();
    assertThat(ask("보강 안내문 써 줘", "ABSENCE_MAKEUP:10").alertRef()).isEqualTo("ABSENCE_MAKEUP:10");
  }

  @Test
  void givenLinkedIds_whenResolvingAbsenceAlert_thenPassesThoseIdsToAlerts() {
    // given
    var agent = agent();
    agent.proactiveAlerts(provider(alerts));

    // when
    agent.resolveAbsenceAlert(OWNER, 3L, List.of(10L));

    // then
    verify(alerts).resolveByNotice(OWNER, 3L, List.of(10L));
  }

  @Test
  void givenAlertsFailing_whenResolvingAbsenceAlert_thenSavedNoticeIsNotAffected() {
    // given
    doThrow(new IllegalStateException("db down")).when(alerts).resolveByNotice(any(), anyLong(), anyList());
    var agent = agent();
    agent.proactiveAlerts(provider(alerts));

    // when / then
    assertThatCode(() -> agent.resolveAbsenceAlert(OWNER, 3L, List.of(10L))).doesNotThrowAnyException();
  }

  @Test
  void givenNoAlertsBeanNoAcademyOrNoLink_whenResolvingAbsenceAlert_thenNothingHappens() {
    // given
    var wired = agent();
    wired.proactiveAlerts(provider(alerts));

    // when / then
    assertThatCode(() -> agent().resolveAbsenceAlert(OWNER, 3L, List.of(10L))).doesNotThrowAnyException();
    wired.resolveAbsenceAlert(OWNER, null, List.of(10L));
    wired.resolveAbsenceAlert(OWNER, 3L, List.of());
    verify(alerts, never()).resolveByNotice(any(), anyLong(), anyList());
  }
}
