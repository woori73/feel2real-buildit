package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PhoneRecipeTest {
  static PhoneHowToStore.Row row(List<String> steps, Boolean last) {
    return new PhoneHowToStore.Row(1, "목표", steps, null, PhoneRecipe.SOURCE, last, 1, 0, Instant.EPOCH);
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
}
