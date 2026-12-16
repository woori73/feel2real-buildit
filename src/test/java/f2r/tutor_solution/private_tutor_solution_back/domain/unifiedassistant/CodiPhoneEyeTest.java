package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class CodiPhoneEyeTest {

  @Test
  void givenEyeNames_whenMapped_thenClaudeModelsOrTerraAreChosen() {
    // given / when / then: 눈 이름이 모델로 바뀐다(모르는 이름·빈 값은 서버 기본)
    assertThat(CodiPhonePlanner.claudeEye("haiku")).isEqualTo("claude-haiku-5-5");
    assertThat(CodiPhonePlanner.claudeEye(" Sonnet ")).isEqualTo("claude-sonnet-5-5");
    assertThat(CodiPhonePlanner.claudeEye("terra")).isNull();
    assertThat(CodiPhonePlanner.claudeEye(null)).isNull();
    assertThat(CodiPhonePlanner.terraEye("TERRA")).isTrue();
    assertThat(CodiPhonePlanner.terraEye("haiku")).isFalse();
  }

  @Test
  void givenPlannerMove_whenConvertedToSpend_thenModelAndTokensCarryOver() {
    // given: 한 걸음의 모델·토큰
    var move = new CodiPhonePlanner.Move("phone_tap", Map.of(), new CodiPhonePlanner.Usage(10, 2, 3, 4), null,
        "claude-haiku-5-5");

    // when
    var spend = CodiPhoneBrain.spend(move);

    // then
    assertThat(spend.model()).isEqualTo("claude-haiku-5-5");
    assertThat(spend.input()).isEqualTo(10);
    assertThat(spend.cacheWrite()).isEqualTo(4);
  }
}
