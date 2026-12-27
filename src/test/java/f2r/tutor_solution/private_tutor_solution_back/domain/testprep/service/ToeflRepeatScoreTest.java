package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ToeflRepeatScoreTest {
  static final String LONG = "The visitor’s center, located near the front entrance, can give you more information.";

  @ParameterizedTest(name = "{0} → {1}")
  @DisplayName("ETS 공개 채점표의 단계대로 따라 말하기 점수를 낸다")
  @CsvSource(delimiter = '|', value = {
      "The visitor's center, located near the front entrance, can give you more information.|5",
      "Um the visitor's center located near the front entrance can give you more information|5",
      "The visitor's center located near front entrance can give you more information|4",
      "The visitor's center located near the main entrance can give you more information|4",
      "The visitor's center near the entrance can give information|3",
      "The visitor's center located|2",
      "The visitor|1",
      "I don't know|0"})
  void followsPublishedLevels(String heard, int expected) {
    // given: 또렷하게 들린 녹음 / when
    var result = ToeflRepeatScore.score(LONG, heard, 5);
    // then
    assertThat(result.score()).isEqualTo(expected);
  }

  @Test
  @DisplayName("숫자를 숫자로 받아써도 말로 읽은 것과 같게 본다")
  void readsNumbersAsWords() {
    // given
    String prompt = "The bus leaves at exactly three o'clock, and the museum is two hundred years old.";
    // when
    var result = ToeflRepeatScore.score(prompt, "The bus leaves at exactly 3 o'clock and the museum is 200 years old", 5);
    // then
    assertThat(result.score()).isEqualTo(5);
  }

  @Test
  @DisplayName("낱말이 모두 맞아도 알아듣기 어려우면 점수를 낮추고, 답이 없으면 0점")
  void clarityLowersScore() {
    // given / when / then
    assertThat(ToeflRepeatScore.score(LONG, LONG, 4).score()).isEqualTo(4);
    assertThat(ToeflRepeatScore.score(LONG, LONG, 2).score()).isEqualTo(2);
    assertThat(ToeflRepeatScore.score(LONG, "", 5).score()).isZero();
  }
}
