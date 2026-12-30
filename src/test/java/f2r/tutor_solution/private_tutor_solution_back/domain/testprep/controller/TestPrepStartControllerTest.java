package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TestPrepStartControllerTest {

  @Test
  @DisplayName("given 보낸 기록 when 확인하면 then 크기 안의 JSON 객체만 받는다")
  void acceptsOnlySmallJsonObjects() {
    // given
    String tooLong = "{\"a\":\"" + "x".repeat(TestPrepStartController.MAX_CHARS) + "\"}";
    // when / then
    assertThat(TestPrepStartController.acceptable("{\"level\":2}")).isTrue();
    assertThat(TestPrepStartController.acceptable("[1]")).isFalse();
    assertThat(TestPrepStartController.acceptable("{잘못")).isFalse();
    assertThat(TestPrepStartController.acceptable("")).isFalse();
    assertThat(TestPrepStartController.acceptable(tooLong)).isFalse();
  }
}
