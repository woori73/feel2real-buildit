package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class McpTrainingToolsTest {

  @Test
  void refusalIsReturnedAsReadableResult() {
    // given: 코디가 원장 몫 카드라 거절했다
    var refused = new ResponseStatusException(HttpStatus.FORBIDDEN, "이 카드(PHONE_TAP)는 원장님이 직접 누르셔야 합니다.");

    // when
    var result = McpGateway.trainingRefusal(refused);

    // then: 훈련하는 Claude가 읽을 수 있게 이유를 그대로 준다
    assertThat(result).containsEntry("refused", true).containsEntry("status", 403)
        .containsEntry("reason", "이 카드(PHONE_TAP)는 원장님이 직접 누르셔야 합니다.");
  }

  @Test
  void externalOnlyToolsCoverTrainingAndConductor() {
    // given / when / then
    assertThat(McpGateway.TRAINING_TOOLS)
        .containsExactlyInAnyOrder("codi_training_say", "codi_training_card");
    assertThat(McpGateway.EXTERNAL_ONLY).containsAll(McpGateway.TRAINING_TOOLS)
        .contains("codi_phone_task", "codi_phone_screen", "codi_ask_assistants");
  }
}
