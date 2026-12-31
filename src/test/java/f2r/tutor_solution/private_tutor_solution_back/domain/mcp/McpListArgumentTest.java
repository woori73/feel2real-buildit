package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class McpListArgumentTest {
  private final JsonMapper json = JsonMapper.builder().build();
  private final Map<String, Object> properties = Map.of("steps", Map.of("type", "array"), "value", Map.of("type", "string"));

  @Test
  void givenListSentAsText_whenRead_thenOnlyListArgumentsAreParsed() throws Exception {
    // given
    var args = json.createObjectNode().put("steps", "[{\"action\":\"home\"}]").put("value", "[글]");
    // when
    var read = McpGateway.listsFromText(args, properties, json);
    // then
    assertThat(read.path("steps").isArray()).isTrue();
    assertThat(read.path("steps").get(0).path("action").asText()).isEqualTo("home");
    assertThat(read.path("value").asText()).isEqualTo("[글]");
  }

  @Test
  void givenBrokenList_whenRead_thenLeftAsTextToBeRefused() {
    // given
    var args = json.createObjectNode().put("steps", "[{");
    // when
    var read = McpGateway.listsFromText(args, properties, json);
    // then
    assertThat(read.path("steps").isTextual()).isTrue();
  }
}
