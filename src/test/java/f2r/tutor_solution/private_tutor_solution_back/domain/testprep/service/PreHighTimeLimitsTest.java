package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PreHighTimeLimitsTest {

  @Test
  @DisplayName("given 고1 독해(1·2부) when 제한 시간을 보면 then 처음(9분·45분)의 1.5배인 13분 30초·67분 30초다")
  void gradeOneReadingIsOneAndAHalfTimes() {
    // given
    int before1 = 9 * 60;
    int before2 = 45 * 60;
    // when
    int part1 = PreHighTimeLimits.readingSeconds(1);
    int part2 = PreHighTimeLimits.readingSeconds(2);
    // then
    assertThat(part1).isEqualTo(before1 * 3 / 2).isEqualTo(810);
    assertThat(part2).isEqualTo(before2 * 3 / 2).isEqualTo(4050);
  }

  @Test
  @DisplayName("given 고2 독해 when 제한 시간을 보면 then 5부는 9분의 1.3배(11분 42초), 6부는 50분이다")
  void gradeTwoReading() {
    // given
    int part5Before = 9 * 60;
    // when
    int part5 = PreHighTimeLimits.readingSeconds(5);
    int part6 = PreHighTimeLimits.readingSeconds(6);
    // then
    assertThat(part5).isEqualTo(part5Before * 13 / 10).isEqualTo(702);
    assertThat(part6).isEqualTo(3000);
  }

  @Test
  @DisplayName("given 어휘·어법 when 문항당 시간을 보면 then 고1은 1.5배(8·15·30초), 고2는 1.3배 올림(7·13초)")
  void perQuestionLimits() {
    // given
    boolean gradeTwo = true;
    // when / then
    assertThat(PreHighTimeLimits.wordSeconds(1)).isEqualTo(8);
    assertThat(PreHighTimeLimits.wordSeconds(2)).isEqualTo(8);
    assertThat(PreHighTimeLimits.wordSeconds(5)).isEqualTo(7);
    assertThat(PreHighTimeLimits.wordSeconds(6)).isEqualTo(7);
    assertThat(PreHighTimeLimits.vocabularySeconds(!gradeTwo, false)).isEqualTo(8);
    assertThat(PreHighTimeLimits.vocabularySeconds(!gradeTwo, true)).isEqualTo(15);
    assertThat(PreHighTimeLimits.vocabularySeconds(gradeTwo, false)).isEqualTo(7);
    assertThat(PreHighTimeLimits.vocabularySeconds(gradeTwo, true)).isEqualTo(13);
    assertThat(PreHighTimeLimits.GRAMMAR_SECONDS).isEqualTo(30);
  }

  @Test
  @DisplayName("given 독해가 없는 부 when 독해 시간을 물으면 then 거절한다")
  void readingSecondsRejectsPartsWithoutReading() {
    // given
    int part = 3;
    // when / then
    assertThatThrownBy(() -> PreHighTimeLimits.readingSeconds(part)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 초 when 화면 글로 바꾸면 then 「13분 30초」「50분」「8초」, 시계는 「67:30」")
  void labelAndClock() {
    // given
    int seconds = 4050;
    // when
    String label = PreHighTimeLimits.label(810);
    String clock = PreHighTimeLimits.clock(seconds);
    // then
    assertThat(label).isEqualTo("13분 30초");
    assertThat(PreHighTimeLimits.label(3000)).isEqualTo("50분");
    assertThat(PreHighTimeLimits.label(8)).isEqualTo("8초");
    assertThat(clock).isEqualTo("67:30");
  }
}
