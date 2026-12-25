package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PhoneTaskNowControllerTest {
  @Test void givenNoTask_whenView_thenNotRunning() {
    // given
    var snap = PhoneTaskRunner.Snapshot.of(true);
    // when
    var body = PhoneTaskNowController.view(snap);
    // then
    assertThat(body).containsEntry("running", false).doesNotContainKey("line");
  }

  @Test void givenCodiActing_whenView_thenShowsWhatCodiDoes() {
    // given
    var snap = new PhoneTaskRunner.Snapshot(true, false, "카드 명세서 받기", Instant.now(), 3, "「명세서」 누름");
    // when
    var body = PhoneTaskNowController.view(snap);
    // then
    assertThat(body).containsEntry("running", true).containsEntry("yourTurn", false)
        .containsEntry("line", "코디가 하는 중: 「명세서」 누름").containsEntry("step", 3);
  }

  @Test void givenExternalAssistantSingleStep_whenView_thenNotReportedAsTask() {
    // given: 외부 비서가 스스로 이어 가는 한 동작(마침으로 알리면 앱이 코디 화면으로 돌아간다)
    for (String goal : new String[] {PhoneTaskLoop.DIRECT_GOAL}) {
      var snap = new PhoneTaskRunner.Snapshot(true, false, goal, Instant.now(), 0, null);
      // when
      var body = PhoneTaskNowController.view(snap);
      // then
      assertThat(body).containsEntry("running", false).doesNotContainKey("line");
    }
  }

  @Test void givenLoginStep_whenView_thenYourTurnLineAsIs() {
    // given
    var snap = new PhoneTaskRunner.Snapshot(true, false, "카드 명세서 받기", Instant.now(), 4,
        "원장님 차례: 로그인·인증 — 끝나면 코디가 이어서 해요");
    // when
    var body = PhoneTaskNowController.view(snap);
    // then
    assertThat(body).containsEntry("yourTurn", true)
        .containsEntry("line", "원장님 차례: 로그인·인증 — 끝나면 코디가 이어서 해요");
  }

  @Test void givenRunningTask_whenStop_thenCancelsForThatUser() {
    // given
    var runner = mock(PhoneTaskRunner.class);
    when(runner.cancel(7L)).thenReturn(true);
    var controller = new PhoneTaskNowController(runner);
    // when
    var res = controller.stop(new AuthenticatedPrincipal(7L, "o", "TUTOR"));
    // then
    assertThat(res.getBody()).containsEntry("stopped", true);
    verify(runner).cancel(7L);
  }

  @Test
  void givenInternalTapRecord_whenShownAsProgress_thenReadsLikeSpeech() {
    // given
    String last = "눌렀음: 31 파일 등 추가";

    // when
    String line = PhoneTaskNowController.readable(last);

    // then
    assertThat(line).isEqualTo("「31 파일 등 추가」 누름");
    assertThat(PhoneTaskNowController.readable("블로그 읽는 중")).isEqualTo("블로그 읽는 중");
    assertThat(PhoneTaskNowController.readable(null)).isNull();
  }

  @Test void givenSpokenGoal_whenBegin_thenHandsStartWithoutSendButton() {
    // given
    var runner = mock(PhoneTaskRunner.class);
    when(runner.start(eq(7L), eq("버드에게 날씨 물어봐"), anyString(), any(), isNull()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.RUNNING, "진행 중"));
    // when
    var body = PhoneTaskNowController.begin(runner, 7L, " 버드에게 날씨 물어봐 ", false);
    // then
    assertThat(body).containsEntry("started", true).containsEntry("status", "RUNNING")
        .containsEntry("line", "코디 손이 시작했어요: 버드에게 날씨 물어봐");
  }

  @Test void givenPhoneAsking_whenBegin_thenSpeechIsTheAnswer() {
    // given
    var runner = mock(PhoneTaskRunner.class);
    when(runner.asking(7L)).thenReturn("「보내기」 누를까요?");
    when(runner.reply(7L, "응 보내")).thenReturn(true);
    // when
    var body = PhoneTaskNowController.begin(runner, 7L, "응 보내", false);
    // then
    assertThat(body).containsEntry("started", true);
    verify(runner, never()).start(anyLong(), anyString(), anyString(), any(), any());
  }

  @Test void givenNotConnected_whenBegin_thenNotStartedWithReason() {
    // given
    var runner = mock(PhoneTaskRunner.class);
    when(runner.start(anyLong(), anyString(), anyString(), any(), any()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.NOT_CONNECTED, "내 폰 연결이 필요해요."));
    // when
    var body = PhoneTaskNowController.begin(runner, 7L, "유튜브 열어", false);
    // then
    assertThat(body).containsEntry("started", false).containsEntry("line", "내 폰 연결이 필요해요.");
  }

  @Test void givenNoise_whenBegin_thenNothingStarts() {
    // given
    var runner = mock(PhoneTaskRunner.class);
    // when
    var body = PhoneTaskNowController.begin(runner, 7L, " 아", false);
    // then
    assertThat(body).containsEntry("started", false);
    verifyNoInteractions(runner);
  }

  @Test void givenStaffAndMember_whenSpeak_thenOnlyStaffTaskIsMarkedSpoken() {
    // given
    var runner = mock(PhoneTaskRunner.class);
    when(runner.start(anyLong(), anyString(), anyString(), any(), any()))
        .thenReturn(PhoneTaskRunner.Result.of(PhoneTaskRunner.Status.RUNNING, "진행 중"));
    var controller = new PhoneTaskNowController(runner);
    // when
    controller.start(new AuthenticatedPrincipal(7L, "o", "ADMIN"), "유튜브 열어");
    controller.start(new AuthenticatedPrincipal(8L, "t", "TUTOR"), "유튜브 열어");
    controller.start(new AuthenticatedPrincipal(9L, "m", "STUDENT"), "유튜브 열어");
    // then
    verify(runner).start(eq(7L), anyString(), startsWith(PhoneTaskRunner.SPOKEN), any(), isNull());
    verify(runner).start(eq(8L), anyString(), startsWith(PhoneTaskRunner.SPOKEN), any(), isNull());
    verify(runner).start(eq(9L), anyString(), startsWith("floating-"), any(), isNull());
  }
}
