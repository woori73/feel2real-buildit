package f2r.tutor_solution.private_tutor_solution_back.domain.easy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentGradeTest {
  @Test
  @DisplayName("label — given 1~12로 저장된 학년 when 이름으로 바꾸면 then 초·중·고 이름이 된다")
  void namesTwelveScale() {
    // given / when / then
    assertThat(StudentGrade.label("", 6)).isEqualTo("초6");
    assertThat(StudentGrade.label(null, 7)).isEqualTo("중1");
    assertThat(StudentGrade.label("가명중", (byte) 8)).isEqualTo("중2");
    assertThat(StudentGrade.label("가명고", 12)).isEqualTo("고3");
  }

  @Test
  @DisplayName("label — given 학교 안 학년(1~3) when 이름으로 바꾸면 then 학교 이름으로 정하고, 모르면 N학년")
  void usesSchoolForSmallNumbers() {
    // given / when / then
    assertThat(StudentGrade.label("가명중", 2)).isEqualTo("중2");
    assertThat(StudentGrade.label("가명고등학교", 1)).isEqualTo("고1");
    assertThat(StudentGrade.label("가명초", 3)).isEqualTo("초3");
    assertThat(StudentGrade.label(null, 2)).isEqualTo("2학년");
  }

  @Test
  @DisplayName("label — given 비었거나 0 when 이름으로 바꾸면 then null(0학년으로 보이지 않는다)")
  void emptyIsNull() {
    // given / when / then
    assertThat(StudentGrade.label("가명중", null)).isNull();
    assertThat(StudentGrade.label("가명중", 0)).isNull();
  }
}
