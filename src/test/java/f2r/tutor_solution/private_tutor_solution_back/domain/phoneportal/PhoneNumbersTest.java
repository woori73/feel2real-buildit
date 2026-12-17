package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PhoneNumbersTest {

  @Test
  void givenNumberShapes_whenNormalize_thenDigitsOnlyWithCountryCodeAsZero() {
    // given
    String hyphen = "010-0000-0000";
    String country = "+82 10-0000-0000";

    // when / then
    assertThat(PhoneNumbers.normalize(hyphen)).isEqualTo("01000000000");
    assertThat(PhoneNumbers.normalize(country)).isEqualTo("01000000000");
    assertThat(PhoneNumbers.normalize("010 0000 0000")).isEqualTo("01000000000");
    assertThat(PhoneNumbers.normalize(null)).isEmpty();
  }

  @Test
  void givenText_whenFindingNumbers_thenNormalizedDistinctNumbersOnly() {
    // given
    String text = "가상친구 010-0000-0000 · 집 02-000-0000 · 다시 01000000000 · 2026-12-18";

    // when
    var found = PhoneNumbers.in(text);

    // then
    assertThat(found).containsExactly("01000000000", "020000000");
    assertThat(PhoneNumbers.in(null)).isEmpty();
  }

  @Test
  void givenTwoSpellings_whenSame_thenHyphensIgnoredButDifferentDigitsDiffer() {
    // given / when / then
    assertThat(PhoneNumbers.same("010-0000-0000", "01000000000")).isTrue();
    assertThat(PhoneNumbers.same("010-0000-0000", "011-0000-0000")).isFalse();
    assertThat(PhoneNumbers.same("", "")).isFalse();
  }

  @Test
  void givenGoalNumberAndScreenText_whenCheck_thenTextDecidesAndNoTextFallsBackToImage() {
    // given: 사진에서는 011로 잘못 읽었지만 화면 글은 010
    String goal = "가상친구(010-0000-0000)에게 문자 보내 주세요";

    // when
    String match = PhoneNumbers.check(goal, List.of("가상친구", "010 0000 0000"));
    String miss = PhoneNumbers.check(goal, List.of("가상친구", "011-0000-0000"));
    String noText = PhoneNumbers.check(goal, List.of("가상친구"));
    String noGoalNumber = PhoneNumbers.check("가상친구에게 문자", List.of("010-0000-0000"));

    // then
    assertThat(match).contains("01000000000", "화면 글에 있음");
    assertThat(miss).contains("화면 글에 없음", "01100000000");
    assertThat(noText).isNull();
    assertThat(noGoalNumber).isNull();
  }
}
