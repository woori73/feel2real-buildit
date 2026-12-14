package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class McpControllerDeniedCodeTest {
  @Test
  void keepsFixedReasonCode() {
    // given
    String reason = "tool_not_granted";
    // when
    String code = McpController.deniedCode(reason);
    // then
    assertThat(code).isEqualTo("tool_not_granted");
  }

  @Test
  void hidesSentenceReason() {
    // given
    String reason = "학생 한○을 찾지 못했습니다";
    // when
    String code = McpController.deniedCode(reason);
    // then
    assertThat(code).isEqualTo("message");
  }
}
