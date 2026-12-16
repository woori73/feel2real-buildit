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
}
