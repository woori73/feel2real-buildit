package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MuseSparkCodiToolsTest {
  static final String NOTICE = "save_parent_notice_draft";
  static final String CALL = """
      {"choices":[{"finish_reason":"tool_calls","message":{"role":"assistant","tool_calls":[
      {"id":"call_1","type":"function","function":{"name":"save_parent_notice_draft",
      "arguments":"{\\"title\\":\\"보강 안내\\",\\"body\\":\\"보강 수업을 안내합니다.\\"}"}}]}}]}
      """;
  private final MuseSparkCodiTools tools = new MuseSparkCodiTools(Set.of(NOTICE));

  @Test void givenNoticeOnly_whenAdvertising_thenOnlyExistingDraftSchemaIsExposed() {
    assertThat(tools.definitions()).singleElement().asString()
        .contains(NOTICE, "additionalProperties=false", "title", "body")
        .doesNotContain("studentId", "query", "f2r_confirm");
  }

  @ParameterizedTest
  @ValueSource(strings = {"f2r_student_search", "f2r_attendance_mark", "f2r_confirm", "request_bank_statement_download"})
  void givenPrivateOrUnrelatedTool_whenOffering_thenRejectBeforeRequest(String name) {
    assertThatThrownBy(() -> new MuseSparkCodiTools(Set.of(name))).isInstanceOf(IllegalArgumentException.class);
  }

  @Test void givenOneMatchingCall_whenReading_thenReturnDraftWithStructuredArguments() {
    var part = tools.readReply(CALL.getBytes(StandardCharsets.UTF_8), NOTICE);
    assertThat(part.name()).isEqualTo(NOTICE);
    assertThat(part.input()).containsEntry("title", "보강 안내").containsEntry("body", "보강 수업을 안내합니다.");
  }

  @Test void givenReadOnlyMonth_whenReading_thenRejectWrongTypesAndUnofferedCalls() {
    var reads = new MuseSparkCodiTools(Set.of("f2r_tuition_status"));
    String call = """
        {"choices":[{"finish_reason":"tool_calls","message":{"role":"assistant","tool_calls":[
        {"id":"call_2","type":"function","function":{"name":"f2r_tuition_status",
        "arguments":"{\\"includeProfit\\":true}"}}]}}]}
        """;
    assertThat(reads.readReply(call.getBytes(StandardCharsets.UTF_8), null).input()).containsEntry("includeProfit", true);
    assertThatThrownBy(() -> reads.readReply(call.replace(":true", ":123").getBytes(StandardCharsets.UTF_8), null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> reads.readReply(CALL.getBytes(StandardCharsets.UTF_8), null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test void givenStoppedText_whenToolForced_thenRejectInsteadOfClaimingCompletion() {
    byte[] text = """
        {"choices":[{"finish_reason":"stop","message":{"role":"assistant","content":"안내문입니다."}}]}
        """.getBytes(StandardCharsets.UTF_8);
    assertThat(tools.readReply(text, null).text()).isEqualTo("안내문입니다.");
    assertThatThrownBy(() -> tools.readReply(text, NOTICE)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test void givenMalformedOrUnrequestedCall_whenParsing_thenRejectWithoutEchoingProviderBody() {
    for (String broken : new String[]{CALL.replace("title", "privateField"), CALL.replace("tool_calls", "length"),
        CALL.replace(NOTICE, "f2r_confirm"), CALL.replace("call_1", "invalid id"), "", "privateField"}) {
      assertThatThrownBy(() -> tools.readReply(broken.getBytes(StandardCharsets.UTF_8), NOTICE))
          .isInstanceOf(IllegalArgumentException.class).hasMessage("코디 업무 응답을 확인할 수 없습니다.").hasNoCause();
    }
  }
}
