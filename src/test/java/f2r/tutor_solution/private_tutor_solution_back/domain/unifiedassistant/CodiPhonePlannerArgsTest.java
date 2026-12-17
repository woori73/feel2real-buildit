package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.core.JsonValue;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CodiPhonePlannerArgsTest {

  @Test
  void givenNoArgumentToolWithEmptyText_whenArgs_thenEmptyMap() {
    // given
    JsonValue input = JsonValue.from("");

    // when
    Map<String, Object> args = CodiPhonePlanner.args(input);

    // then
    assertThat(args).isEmpty();
  }

  @Test
  void givenJsonObjectAsText_whenArgs_thenParsed() {
    // given
    JsonValue input = JsonValue.from("{\"index\":3}");

    // when
    Map<String, Object> args = CodiPhonePlanner.args(input);

    // then
    assertThat(args).containsEntry("index", 3);
  }

  @Test
  void givenNormalObject_whenArgs_thenSameMap() {
    // given
    JsonValue input = JsonValue.from(Map.of("text", "안녕"));

    // when
    Map<String, Object> args = CodiPhonePlanner.args(input);

    // then
    assertThat(args).containsEntry("text", "안녕");
  }

  @Test
  void givenEmptyObject_whenArgs_thenEmptyMap() {
    // given
    JsonValue input = JsonValue.from(Map.of());

    // when
    Map<String, Object> args = CodiPhonePlanner.args(input);

    // then
    assertThat(args).isEmpty();
  }
}
