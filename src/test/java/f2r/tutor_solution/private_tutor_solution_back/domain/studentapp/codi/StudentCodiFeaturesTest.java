package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentCodiFeaturesTest {

  @Test
  @DisplayName("given 저장값 없음 when 기능 여부를 보면 then 기본값(켜짐)이다")
  void defaultsWhenEmpty() {
    // given
    String flags = null;
    // when
    var out = StudentCodiFeatures.switches(flags);
    // then
    assertThat(out).containsEntry("STUDY", true).containsEntry("ADMISSIONS", true);
  }

  @Test
  @DisplayName("given 기능 하나를 끄고 다시 켜면 when 저장값을 보면 then 기본값과 같아져 비워진다")
  void offThenOnClears() {
    // given
    String off = StudentCodiFeatures.withSwitch(null, "ADMISSIONS", false);
    // when
    String back = StudentCodiFeatures.withSwitch(off, "ADMISSIONS", true);
    // then
    assertThat(off).isEqualTo("-ADMISSIONS");
    assertThat(StudentCodiFeatures.on(off, "ADMISSIONS")).isFalse();
    assertThat(StudentCodiFeatures.on(off, "STUDY")).isTrue();
    assertThat(back).isNull();
  }

  @Test
  @DisplayName("given 모르는 기능 이름 when 켜고 끄면 then 거절한다")
  void unknownKeyRejected() {
    // given
    String key = "SOMETHING";
    // when / then
    assertThatThrownBy(() -> StudentCodiFeatures.withSwitch(null, key, true)).isInstanceOf(IllegalArgumentException.class);
  }
}
