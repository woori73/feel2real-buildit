package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class McpNumberArgumentTest {
  private final JsonMapper json = JsonMapper.builder().build();
  private final Map<String, Object> properties = Map.of("roomId", Map.of("type", "integer"),
      "afterPostId", Map.of("type", List.of("integer", "null")), "body", Map.of("type", "string"));

  @Test
  void givenNumbersSentAsText_whenRead_thenOnlyIntegerArgumentsBecomeNumbers() {
    // given
    var args = json.createObjectNode().put("roomId", "1").put("afterPostId", "2820").put("body", "2026");
    // when
    var read = McpGateway.numbersFromText(args, properties);
    // then
    assertThat(read.path("roomId").isIntegralNumber()).isTrue();
    assertThat(read.path("roomId").asLong()).isEqualTo(1);
    assertThat(read.path("afterPostId").asLong()).isEqualTo(2820);
    assertThat(read.path("body").isTextual()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " 1", "01", "+1", "1.5", "1e3", "일", "1;2", "9999999999999999999"})
  void givenTextThatIsNotAPlainInteger_whenRead_thenLeftAsTextToBeRefused(String text) {
    // given
    var args = json.createObjectNode().put("roomId", text);
    // when
    var read = McpGateway.numbersFromText(args, properties);
    // then
    assertThat(read.path("roomId").isTextual()).isTrue();
  }

  @Test
  void givenRealNumberAndUnknownArgument_whenRead_thenUnchanged() {
    // given
    var args = json.createObjectNode().put("roomId", 1).put("other", "3");
    // when
    var read = McpGateway.numbersFromText(args, properties);
    // then
    assertThat(read).isEqualTo(args);
  }
}
