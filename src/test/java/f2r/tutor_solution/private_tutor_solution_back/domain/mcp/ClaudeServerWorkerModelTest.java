package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class ClaudeServerWorkerModelTest {

  @Test
  void givenWorkerSwitchOff_whenCreated_thenUnavailableAndStepRefused() {
    // given
    var model = new ClaudeServerWorkerModel(false, "claude-sonnet-5-5");

    // when
    boolean available = model.available();

    // then
    assertThat(available).isFalse();
    assertThatThrownBy(() -> model.step("s", List.of(), List.of())).hasMessageContaining("model_unavailable");
  }
}
