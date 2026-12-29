package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.pchand.PcShare;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class McpPcToolTest {
  final JsonMapper json = JsonMapper.builder().build();
  final PcShare share = mock(PcShare.class);

  @Test
  void givenStepsWhenCalledThenThePcGetsThemAndThePictureComesBack() {
    // given
    when(share.ask(anyLong(), anyInt(), any(), eq(true), any(), any())).thenReturn(new PcShare.Seen(Map.of("status", "DONE"), new byte[] {7}));
    // when
    var reply = McpPcTool.call(share, 5, "Claude", json.readTree("""
        {"steps":[{"op":"open_app","target":"한글"},{"op":"hotkey","keys":["ctrl","o"]}]}"""));
    // then
    verify(share).ask(5, 0, List.of(Map.of("op", "open_app", "target", "한글"), Map.of("op", "hotkey", "keys", List.of("ctrl", "o"))), true, "claude", McpPcTool.WAIT);
    assertThat(reply).isInstanceOf(McpGateway.ImageBlocks.class);
    assertThat(((McpGateway.ImageBlocks) reply).image()).containsExactly(7);
  }

  @Test
  void givenAPcThatIsOffWhenCalledThenItSaysWhatToAskThePerson() {
    // given
    when(share.ask(anyLong(), anyInt(), any(), eq(false), any(), any())).thenReturn(new PcShare.Seen(Map.of("status", "NOT_CONNECTED"), null));
    // when
    var reply = (Map<?, ?>) McpPcTool.call(share, 5, "Claude", json.readTree("{\"includeScreenshot\":false}"));
    // then
    assertThat(reply.get("summary").toString()).contains("PC에서 코디를 켜");
  }

  @ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource({"Claude,claude", "Claude Code,claude", "ChatGPT,chatgpt", "Google,gemini", "Gemini,gemini", "Muse,''", ",''"})
  void givenTheConnectionNameWhenCalledThenThePcLearnsWhoAsks(String clientName, String from) {
    // given / when / then
    assertThat(McpPcTool.from(clientName)).isEqualTo(from);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{\"steps\":[{\"op\":\"shell\",\"text\":\"dir\"}]}",
      "{\"steps\":[{\"op\":\"key\",\"key\":\"enter\",\"script\":\"x\"}]}",
      "{\"steps\":{\"op\":\"key\"}}",
      "{\"steps\":[{\"op\":\"wait_ms\"},{\"op\":\"wait_ms\"},{\"op\":\"wait_ms\"},{\"op\":\"wait_ms\"},{\"op\":\"wait_ms\"},{\"op\":\"wait_ms\"},{\"op\":\"wait_ms\"},{\"op\":\"wait_ms\"},{\"op\":\"wait_ms\"}]}"})
  void givenAStepThatIsNotAHandWhenCalledThenNothingReachesThePc(String args) {
    // given / when / then
    assertThatThrownBy(() -> McpPcTool.call(share, 5, "Claude", json.readTree(args))).hasMessageContaining("invalid_pc_steps");
  }
}
