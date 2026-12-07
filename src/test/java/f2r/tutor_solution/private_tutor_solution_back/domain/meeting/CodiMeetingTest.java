package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CodiMeeting — 두 사람 동의·거부와 상태")
class CodiMeetingTest {

  static CodiMeeting meeting() {
    return new CodiMeeting(1L, 3L, 11L, null, CodiMeeting.Purpose.LESSON, "영어 화상 수업", "선생님", "김○수 학생",
        Instant.parse("2026-12-08T07:00:00Z"), "https://meet.google.com/abc-defg-hij", null, "host-token",
        "guest-token", Instant.parse("2026-12-07T07:00:00Z"));
  }

  @Test
  @DisplayName("토큰으로 역할을 찾고, 모르는 토큰은 null")
  void roleOf() {
    // given
    var m = meeting();
    // when / then
    assertThat(m.roleOf("host-token")).isEqualTo(CodiMeeting.Role.HOST);
    assertThat(m.roleOf("guest-token")).isEqualTo(CodiMeeting.Role.GUEST);
    assertThat(m.roleOf("other")).isNull();
    assertThat(m.roleOf(null)).isNull();
  }

  @Test
  @DisplayName("한쪽만 동의하면 아직 기록하지 않고, 둘 다 동의하면 RECORDING")
  void bothAgree() {
    // given
    var m = meeting();
    // when
    m.consent(CodiMeeting.Role.HOST, true);
    // then
    assertThat(m.recordingAllowed()).isFalse();
    // when
    m.consent(CodiMeeting.Role.GUEST, true);
    // then
    assertThat(m.getStatus()).isEqualTo(CodiMeeting.Status.RECORDING);
    assertThat(m.recordingAllowed()).isTrue();
  }

  @Test
  @DisplayName("한쪽이라도 거부하면 DECLINED이고 이후 동의는 받지 않는다")
  void oneDeclines() {
    // given
    var m = meeting();
    m.consent(CodiMeeting.Role.HOST, true);
    // when
    m.consent(CodiMeeting.Role.GUEST, false);
    // then
    assertThat(m.getStatus()).isEqualTo(CodiMeeting.Status.DECLINED);
    assertThat(m.recordingAllowed()).isFalse();
    assertThatThrownBy(() -> m.consent(CodiMeeting.Role.GUEST, true)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("끝내면 ENDED, 거부된 만남은 DECLINED 유지")
  void end() {
    // given
    var recorded = meeting();
    recorded.consent(CodiMeeting.Role.HOST, true);
    recorded.consent(CodiMeeting.Role.GUEST, true);
    var declined = meeting();
    declined.consent(CodiMeeting.Role.HOST, false);
    // when
    recorded.end(Instant.parse("2026-12-08T08:00:00Z"));
    declined.end(Instant.parse("2026-12-08T08:00:00Z"));
    // then
    assertThat(recorded.getStatus()).isEqualTo(CodiMeeting.Status.ENDED);
    assertThat(recorded.getEndedAt()).isNotNull();
    assertThat(declined.getStatus()).isEqualTo(CodiMeeting.Status.DECLINED);
  }
}
