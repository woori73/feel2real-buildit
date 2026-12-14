package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class CodiMcpErrorCodeTest {
  private final ObjectMapper json = new ObjectMapper();

  @Test
  void keepsOnlyFixedCode() throws Exception {
    // given
    var error = json.readTree("{\"type\":\"http_error\",\"code\":424,\"message\":\"학생 한○ 조회 실패\"}");
    // when
    String code = CodiChatGpt.mcpErrorCode(error);
    // then
    assertThat(code).isEqualTo("424");
  }

  @Test
  void dropsFreeTextError() throws Exception {
    // given
    var error = json.readTree("\"Error calling tool: 학생 이름\"");
    // when
    String code = CodiChatGpt.mcpErrorCode(error);
    // then
    assertThat(code).isEqualTo("string_error");
  }
}
