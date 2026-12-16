package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PhoneInstantTest {

  @Test
  void givenPlainCommands_whenParsed_thenRunWithoutModel() {
    // given / when / then
    assertThat(PhoneInstant.parse("스크롤 내려 줘")).isEqualTo(new PhoneInstant(PhoneInstant.Kind.SCROLL, "down"));
    assertThat(PhoneInstant.parse("아래로 내려")).isEqualTo(new PhoneInstant(PhoneInstant.Kind.SCROLL, "down"));
    assertThat(PhoneInstant.parse("위로 올려 주세요")).isEqualTo(new PhoneInstant(PhoneInstant.Kind.SCROLL, "up"));
    assertThat(PhoneInstant.parse("뒤로 가")).isEqualTo(new PhoneInstant(PhoneInstant.Kind.BACK, null));
    assertThat(PhoneInstant.parse("알림창 열어")).isEqualTo(new PhoneInstant(PhoneInstant.Kind.NOTIFICATIONS, null));
    assertThat(PhoneInstant.parse("빠른 설정 열어 줘")).isEqualTo(new PhoneInstant(PhoneInstant.Kind.QUICK_SETTINGS, null));
    assertThat(PhoneInstant.parse("유튜브 열어 줘")).isEqualTo(new PhoneInstant(PhoneInstant.Kind.OPEN_APP, "유튜브"));
    assertThat(PhoneInstant.parse("카톡 앱 켜")).isEqualTo(new PhoneInstant(PhoneInstant.Kind.OPEN_APP, "카톡"));
    assertThat(PhoneInstant.parse("유튜브 앱 열기")).isEqualTo(new PhoneInstant(PhoneInstant.Kind.OPEN_APP, "유튜브"));
  }

  @Test
  void givenWorkWithConditions_whenParsed_thenLeftToBrain() {
    // given / when / then: 일이 더 붙은 말·「켜」만 있는 말은 두뇌가 맡는다
    assertThat(PhoneInstant.parse("유튜브에서 수능 영어 강의 찾아 줘")).isNull();
    assertThat(PhoneInstant.parse("알람 켜 줘")).isNull();
    assertThat(PhoneInstant.parse("카톡 열어서 엄마한테 보내")).isNull();
    assertThat(PhoneInstant.parse("이 블로그 읽고 정리해 줘")).isNull();
    assertThat(PhoneInstant.parse(null)).isNull();
  }

  @Test
  void givenCommand_whenDone_thenShortKoreanLine() {
    // given / when / then
    assertThat(new PhoneInstant(PhoneInstant.Kind.OPEN_APP, "유튜브").done()).isEqualTo("완료 · 유튜브을(를) 열었어요.");
    assertThat(new PhoneInstant(PhoneInstant.Kind.SCROLL, "up").done()).contains("위로");
  }
}
