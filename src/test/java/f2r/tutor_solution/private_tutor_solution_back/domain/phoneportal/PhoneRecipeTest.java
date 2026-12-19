package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.button;
import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.state;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PhoneRecipeTest {
  static PhoneHowToStore.Row row(List<String> steps, Boolean last) {
    return new PhoneHowToStore.Row(1, "목표", steps, null, PhoneRecipe.SOURCE, last, 1, 0, Instant.EPOCH);
  }

  @Test
  void givenNamedRecipeWithDifferentPosts_whenMakingKey_thenSameKey() {
    // given: 블로그 시리즈 글마다 제목·본문이 다르다(원장 2026-12-19)
    String first = "[레시피: 블로그 시리즈 발행] 2-① 제목 「수시 일정」 본문 …";
    String second = "[레시피:블로그 시리즈 발행] 2-② 제목 「정시 일정」 본문 …";

    // when / then: 이름이 같으면 같은 일, 이름이 없으면 지금처럼 글 전체로 본다
    assertThat(PhoneRecipe.key(first)).isEqualTo(PhoneRecipe.key(second));
    assertThat(PhoneRecipe.key("2-① 올려 줘")).isNotEqualTo(PhoneRecipe.key("2-② 올려 줘"));
  }

  @Test
  void givenSameGoalWithDifferentSpacing_whenMakingKey_thenKeysMatch() {
    // given
    String card = "휴대폰의 캘린더 앱과 날씨 앱을 열어, 오늘 일정을 알려 줘.";
    String spoken = "휴대폰의 캘린더 앱과 날씨 앱을 열어 오늘 일정을 알려줘";
    // when / then
    assertThat(PhoneRecipe.key(card)).isEqualTo(PhoneRecipe.key(spoken)).doesNotContain(" ");
    assertThat(PhoneRecipe.key("가".repeat(300))).hasSize(PhoneRecipe.KEY_LIMIT);
  }

  @Test
  void givenActionLines_whenMakingSteps_thenTapsKeptWithoutNodeNumberAndTypingDropped() {
    // given
    String seen = "앱 「설정」, 화면 위쪽 글 「디바이스 케어」";
    // when / then
    assertThat(PhoneRecipe.step(seen, "눌렀음: 15 저장공간")).isEqualTo(seen + "에서 → 눌렀음: 저장공간");
    assertThat(PhoneRecipe.step(null, "홈 화면(바탕화면)으로 갔음")).isEqualTo("홈 화면(바탕화면)으로 갔음");
    assertThat(PhoneRecipe.step(seen, "입력했음: 3 안녕하세요 어머님")).isNull();
    assertThat(PhoneRecipe.step(seen, "원장님께 물음: 누구에게? → 원장님 답: 엄마")).isNull();
    assertThat(PhoneRecipe.step(seen, "주소로 열었음: sms:01012345678")).isNull();
  }

  @Test
  void givenRecipeRows_whenCheckingUseAndHint_thenFailedOrEmptyRecipesAreNotUsed() {
    // given
    var ok = row(List.of("앱을 열었음: 내 파일", "눌렀음: 저장공간 분석"), true);
    var failed = row(List.of("앱을 열었음: 내 파일"), false);
    // when / then
    assertThat(PhoneRecipe.hint(ok)).contains("1) 앱을 열었음: 내 파일", "2) 눌렀음: 저장공간 분석", "참고만");
    assertThat(PhoneRecipe.hint(failed)).isEmpty();
    assertThat(PhoneRecipe.hint(null)).isEmpty();
    assertThat(PhoneRecipe.usable(row(List.of(), null))).isFalse();
  }

  @Test
  void givenPaths_whenDecidingToSave_thenOnlyShortNewOrShorterPathsAreSaved() {
    // given
    var known = row(List.of("a", "b", "c"), true);
    // when / then
    assertThat(PhoneRecipe.worthSaving(List.of("a", "b"), null)).isTrue();
    assertThat(PhoneRecipe.worthSaving(List.of("a", "b"), known)).isTrue();
    assertThat(PhoneRecipe.worthSaving(List.of("a", "b", "c", "d"), known)).isFalse();
    assertThat(PhoneRecipe.worthSaving(java.util.Collections.nCopies(PhoneRecipe.MAX_STEPS + 1, "x"), null)).isFalse();
    assertThat(PhoneRecipe.worthSaving(List.of(), null)).isFalse();
  }

  static PhoneScreen screen(String... nodes) throws Exception {
    return PhoneScreen.parse(PortalProtocol.JSON.readTree(state("설정", nodes)));
  }

  @Test
  void givenRecipeLines_whenReplayingOnMatchingScreen_thenMovesAreMadeWithoutTheEye() throws Exception {
    // given: 저장공간 단추가 하나 있는 화면
    var screen = screen(button("디바이스 케어", 200), button("저장공간", 300));

    // when
    var tap = PhoneRecipe.replay("앱 「설정」, 화면 위쪽 글 「디바이스 케어」에서 → 눌렀음: 저장공간", screen);
    var open = PhoneRecipe.replay("앱을 열었음: 캘린더", screen);
    var back = PhoneRecipe.replay("앱 「설정」에서 → 뒤로 갔음", screen);
    var home = PhoneRecipe.replay("홈 화면(바탕화면)으로 갔음", screen);
    var scroll = PhoneRecipe.replay("넘겼음: down", screen);

    // then: 같은 이름 단추를 지금 번호로 누르고, 앱 열기·뒤로·홈·넘기기는 그대로
    assertThat(tap.tool()).isEqualTo("phone_tap");
    assertThat(tap.args()).containsEntry("node", 2);
    assertThat(open.tool()).isEqualTo("phone_open_app");
    assertThat(open.args()).containsEntry("name", "캘린더");
    assertThat(back.tool()).isEqualTo("phone_back");
    assertThat(home.tool()).isEqualTo("phone_home");
    assertThat(scroll.args()).containsEntry("dir", "down");
  }

  @Test
  void givenScreenDiffersOrStepIsRisky_whenReplaying_thenNullSoTheEyeTakesOver() throws Exception {
    // given: 단추가 없거나 같은 이름이 둘인 화면, 좌표 동작·승인 누름
    var none = screen(button("배터리", 300));
    var twice = screen(button("저장공간", 300), button("저장공간", 500));

    // when / then
    assertThat(PhoneRecipe.replay("눌렀음: 저장공간", none)).isNull();
    assertThat(PhoneRecipe.replay("눌렀음: 저장공간", twice)).isNull();
    assertThat(PhoneRecipe.replay("끌어 옮겼음: (1,2) → (3,4)", none)).isNull();
    assertThat(PhoneRecipe.replay("원장님이 승인한 단추를 눌렀음: 보내기", none)).isNull();
    assertThat(PhoneRecipe.replay(null, none)).isNull();
  }

  @Test
  void givenGoalWithRecipeTag_whenNamed_thenTrueOtherwiseFalse() {
    // given / when / then
    assertThat(PhoneRecipe.named("[레시피: 블로그 시리즈 발행] 2-② 올리기")).isTrue();
    assertThat(PhoneRecipe.named("블로그에 글 올리기")).isFalse();
    assertThat(PhoneRecipe.named(null)).isFalse();
  }
}
