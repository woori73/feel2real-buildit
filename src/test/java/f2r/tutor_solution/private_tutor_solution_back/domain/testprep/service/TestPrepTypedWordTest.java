package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("iBT Complete the Words 서답형 채점 — 빠진 글자 또는 낱말 전체")
class TestPrepTypedWordTest {

  private static final String KEY = "ve|university";

  @Test
  @DisplayName("given 정답 키 ve|university, when 빠진 글자만 쓰면, then 맞다(대소문자·띄어쓰기·밑줄 무시)")
  void missingLettersAreCorrect() {
    // given / when / then
    assertThat(TestPrepService.isTypedWordCorrect("ve", KEY)).isTrue();
    assertThat(TestPrepService.isTypedWordCorrect(" V E ", KEY)).isTrue();
    assertThat(TestPrepService.isTypedWordCorrect("v_e", KEY)).isTrue();
  }

  @Test
  @DisplayName("given 정답 키 ve|university, when 낱말 전체를 쓰면, then 맞다")
  void wholeWordIsCorrect() {
    // given / when / then
    assertThat(TestPrepService.isTypedWordCorrect("University", KEY)).isTrue();
    assertThat(TestPrepService.isTypedWordCorrect("uni ve rsity", KEY)).isTrue();
  }

  @Test
  @DisplayName("given 정답 키 ve|university, when 틀린 글자·빈 답·일부만 쓰면, then 틀리다")
  void wrongOrBlankIsIncorrect() {
    // given / when / then
    assertThat(TestPrepService.isTypedWordCorrect("vi", KEY)).isFalse();
    assertThat(TestPrepService.isTypedWordCorrect("univirsity", KEY)).isFalse();
    assertThat(TestPrepService.isTypedWordCorrect("v", KEY)).isFalse();
    assertThat(TestPrepService.isTypedWordCorrect("   ", KEY)).isFalse();
    assertThat(TestPrepService.isTypedWordCorrect(null, KEY)).isFalse();
  }

  @Test
  @DisplayName("given 예전 객관식 키 B, when 보기 글자 B를 고르면, then 그대로 맞다")
  void legacyLetterKeyStillWorks() {
    // given / when / then
    assertThat(TestPrepService.isTypedWordCorrect("B", "B")).isTrue();
    assertThat(TestPrepService.isTypedWordCorrect("A", "B")).isFalse();
  }
}
