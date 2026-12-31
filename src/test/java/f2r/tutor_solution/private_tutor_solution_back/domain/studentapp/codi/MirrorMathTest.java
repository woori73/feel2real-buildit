package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.MirrorMath.Score;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.MirrorMath.State;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class MirrorMathTest {
  static final LocalDate TODAY = LocalDate.of(2026, 12, 27);

  static Score at(int daysAgo, int score) {
    return new Score(TODAY.minusDays(daysAgo), "견본", score);
  }

  @Test
  void 최근_세_번만_평균한다() {
    // given
    var scores = List.of(at(40, 10), at(30, 80), at(20, 84), at(10, 90));
    // when / then
    assertThat(MirrorMath.recent(scores)).isEqualTo(85);
    assertThat(MirrorMath.recent(List.of())).isNull();
  }

  @Test
  void 흐름이_오르면_시험날_점수도_오르고_100점을_넘지_않는다() {
    // given 열흘에 5점씩 오른 기록
    var scores = List.of(at(30, 70), at(20, 75), at(10, 80), at(0, 85));
    // when / then
    assertThat(MirrorMath.forecast(scores, TODAY.plusDays(10), TODAY)).isEqualTo(90);
    assertThat(MirrorMath.forecast(scores, TODAY.plusDays(60), TODAY)).isEqualTo(100);
  }

  @Test
  void 기록이_적거나_시험이_멀거나_지났으면_추정하지_않는다() {
    // given
    var few = List.of(at(20, 75), at(10, 80), at(0, 85));
    var sameDays = List.of(at(1, 75), at(1, 80), at(0, 85), at(0, 90));
    var enough = List.of(at(30, 70), at(20, 75), at(10, 80), at(0, 85));
    // when / then
    assertThat(MirrorMath.forecast(few, TODAY.plusDays(10), TODAY)).isNull();
    assertThat(MirrorMath.forecast(sameDays, TODAY.plusDays(10), TODAY)).isNull();
    assertThat(MirrorMath.forecast(enough, TODAY.plusDays(61), TODAY)).isNull();
    assertThat(MirrorMath.forecast(enough, TODAY.minusDays(1), TODAY)).isNull();
    assertThat(MirrorMath.forecast(enough, null, TODAY)).isNull();
  }

  @Test
  void 익힘_정도는_맞힐수록_오르고_세_문항_전에는_판정하지_않는다() {
    // given / when / then
    assertThat(MirrorMath.level(MirrorMath.mastery(List.of(true, true)))).isNull();
    assertThat(MirrorMath.level(MirrorMath.mastery(List.of(false, false, false)))).isEqualTo("낮음");
    assertThat(MirrorMath.level(MirrorMath.mastery(List.of(false, true, true, true)))).isEqualTo("높음");
  }

  @Test
  void 영어_등급은_10점마다_한_등급이다() {
    // given / when / then
    assertThat(List.of(100, 90, 89, 80, 79, 25, 19, 0).stream().map(MirrorMath::englishGrade)).containsExactly(1, 1, 2, 2, 3, 8, 9, 9);
  }

  @Test
  void 습관은_기준값으로_나누고_기록이_모자라면_판정하지_않는다() {
    // given / when / then
    assertThat(MirrorMath.reviewDelay(List.of(1, 1, 1, 1)).state()).isEqualTo(State.NONE);
    assertThat(MirrorMath.reviewDelay(Collections.nCopies(5, 3)).state()).isEqualTo(State.GOOD);
    assertThat(MirrorMath.reviewDelay(Collections.nCopies(5, 7)).state()).isEqualTo(State.LOOK);
    assertThat(MirrorMath.reviewDelay(Collections.nCopies(5, 8)).state()).isEqualTo(State.CHANGE);
    assertThat(MirrorMath.blanks(0, 19).state()).isEqualTo(State.NONE);
    assertThat(MirrorMath.blanks(0, 40).state()).isEqualTo(State.GOOD);
    assertThat(MirrorMath.blanks(2, 40).state()).isEqualTo(State.LOOK);
    assertThat(MirrorMath.blanks(4, 40)).returns(State.CHANGE, MirrorMath.Habit::state).returns("최근 40문항 중 4문항은 답을 못 썼어.", MirrorMath.Habit::line);
  }

  @Test
  void 과목은_분야와_자료_이름에서_찾는다() {
    // given / when / then
    assertThat(StudentMirror.subject("디지털 모의고사", "TOEFL 연습 세트")).isEqualTo("영어");
    assertThat(StudentMirror.subject("수학", null)).isEqualTo("수학");
    assertThat(StudentMirror.subject("공통국어1", "1회")).isEqualTo("국어");
    assertThat(StudentMirror.subject("한국사1", "")).isEqualTo("한국사");
    assertThat(StudentMirror.subject(null, "통합과학 2단원")).isEqualTo("과학");
  }
}
