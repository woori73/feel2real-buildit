package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 글을 알려 주지 않는 AI 비서 앱(에이닷올 등) 화면에서만 사진 위치로 누른다(원장 실사용 2026-12-17). */
class PhoneBlindSpotTest {
  static PhoneScreen.Node label(String text) {
    return new PhoneScreen.Node(0, "TextView", text, "", "", 0, 0, 100, 50, false, false, false, false);
  }

  static PhoneScreen.Node button(String text) {
    return new PhoneScreen.Node(1, "Button", text, "", "", 0, 0, 100, 50, true, false, false, false);
  }

  @Test
  void givenScreens_whenBlindAiScreen_thenOnlyAiAppWithoutTappableNodes() {
    // given
    var blindAdot = new PhoneScreen("에이닷올", "com.skt.nugu.apollo", false, 1080, 2400, List.of());
    var blindWithText = new PhoneScreen("에이닷올", "com.skt.nugu.apollo", false, 1080, 2400, List.of(label("무엇이 궁금하세요?")));
    var adotWithButton = new PhoneScreen("에이닷올", "com.skt.nugu.apollo", false, 1080, 2400, List.of(button("전송")));
    var blindBank = new PhoneScreen("은행", "com.example.bank", false, 1080, 2400, List.of());
    var noSize = new PhoneScreen("에이닷올", "com.skt.nugu.apollo", false, 0, 0, List.of());

    // when / then
    assertThat(PhoneTaskLoop.blindAiScreen(blindAdot)).isTrue();
    assertThat(PhoneTaskLoop.blindAiScreen(blindWithText)).isTrue();
    assertThat(PhoneTaskLoop.blindAiScreen(adotWithButton)).isFalse();
    assertThat(PhoneTaskLoop.blindAiScreen(blindBank)).isFalse();
    assertThat(PhoneTaskLoop.blindAiScreen(noSize)).isFalse();
    assertThat(PhoneTaskLoop.blindAiScreen(null)).isFalse();
  }

  @Test
  void givenOnlyBottomMenuButtons_whenBlindAiScreen_thenSpotAllowed() {
    // given: 이음큐브처럼 아래 메뉴(홈·일정·발견·공공·마이)만 글로 오고 입력칸·답은 사진에만 있음
    var menu = java.util.stream.Stream.of("홈", "일정", "발견", "공공", "마이")
        .map(t -> new PhoneScreen.Node(1, "Button", t, "", "", 0, 2250, 200, 2350, true, false, false, false)).toList();
    var eumcube = new PhoneScreen("이음큐브", "net.daum.moai", false, 1080, 2400, menu);
    var topButton = new PhoneScreen("이음큐브", "net.daum.moai", false, 1080, 2400,
        List.of(new PhoneScreen.Node(1, "Button", "보내기", "", "", 900, 1500, 1000, 1600, true, false, false, false)));
    // when / then: 아래 메뉴만이면 사진 위치로 누르고, 위쪽에 단추가 글로 오면 번호로 누른다
    assertThat(PhoneTaskLoop.blindAiScreen(eumcube)).isTrue();
    assertThat(PhoneTaskLoop.blindAiScreen(topButton)).isFalse();
  }

  @Test
  void givenPermille_whenSpot_thenScreenPointOrNullOutOfRange() {
    // given
    var screen = new PhoneScreen("에이닷올", "com.skt.nugu.apollo", false, 1080, 2400, List.of());

    // when
    int[] middle = PhoneTaskLoop.spot(screen, 500, 900);
    int[] corner = PhoneTaskLoop.spot(screen, "1000", 1000);

    // then
    assertThat(middle).containsExactly(540, 2160);
    assertThat(corner).containsExactly(1079, 2399);
    assertThat(PhoneTaskLoop.spot(screen, -1, 10)).isNull();
    assertThat(PhoneTaskLoop.spot(screen, 10, 1001)).isNull();
    assertThat(PhoneTaskLoop.spot(screen, "가운데", 10)).isNull();
  }
}
