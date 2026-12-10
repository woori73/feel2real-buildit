package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentCodiDemandTest {
  @Test
  @DisplayName("given 요청·불편 신호가 있는 말 when 분류하면 then 정해진 분류 이름 하나")
  void detects() {
    // given / when / then
    assertThat(StudentCodiDemand.detect("너무 느려")).get().extracting(StudentCodiDemand.Category::key).isEqualTo("SPEED");
    assertThat(StudentCodiDemand.detect("시험 일정 계획표 만들어 줘")).get().extracting(StudentCodiDemand.Category::key).isEqualTo("PLANNER");
    assertThat(StudentCodiDemand.detect("과학도 해 줬으면")).get().extracting(StudentCodiDemand.Category::key).isEqualTo("SUBJECT_MORE");
  }

  @Test
  @DisplayName("given 그냥 공부 질문 when 분류하면 then 요구 후보가 아니다")
  void ignoresPlainQuestions() {
    // given / when / then
    assertThat(StudentCodiDemand.detect("관계대명사 what 설명해 줘")).isEmpty();
    assertThat(StudentCodiDemand.detect(null)).isEmpty();
  }
}
