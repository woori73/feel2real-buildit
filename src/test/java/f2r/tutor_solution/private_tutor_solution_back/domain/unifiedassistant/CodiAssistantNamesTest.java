package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiWorkAgent.NamedAssistant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CodiAssistantNamesTest {
  private CodiWorkAgent.Request request(List<Integer> slots, List<NamedAssistant> names) {
    return new CodiWorkAgent.Request(UUID.randomUUID(), null, "비서에게 맡겨 줘", null, null, false, List.of(), true, null,
        slots, null, names);
  }

  @Test
  void givenOwnerNamedAssistants_whenRequestIsBuilt_thenContextMapsEachNameToItsCardTarget() {
    // given
    var names = List.of(new NamedAssistant(2, "제미나이"), new NamedAssistant(1, " ChatGPT "));
    // when
    var body = request(List.of(1, 2, 3), names);
    // then
    assertThat(body.assistantsNote())
        .isEqualTo("\n[기기에 등록한 비서] 「ChatGPT」=ASSISTANT_A, 「제미나이」=ASSISTANT_B, 이름 없음=ASSISTANT_3");
    assertThat(body.assistantsNote()).doesNotContain("번호");
  }

  @Test
  void givenInvalidEntries_whenRequestIsBuilt_thenOnlyValidNamesRemain() {
    // given
    var names = new ArrayList<NamedAssistant>();
    names.add(null);
    names.add(new NamedAssistant(null, "예시 비서"));
    names.add(new NamedAssistant(0, "예시 비서"));
    names.add(new NamedAssistant(6, "예시 비서"));
    names.add(new NamedAssistant(3, "   "));
    names.add(new NamedAssistant(3, "예시\u0007비서"));
    names.add(new NamedAssistant(4, "가".repeat(21)));
    names.add(new NamedAssistant(5, null));
    names.add(new NamedAssistant(5, "예시 비서"));
    names.add(new NamedAssistant(5, "다른 이름"));
    // when
    var body = request(null, names);
    // then
    assertThat(body.assistants()).containsExactly(new NamedAssistant(5, "예시 비서"));
    assertThat(body.assistantsNote()).isEqualTo("\n[기기에 등록한 비서] 「예시 비서」=ASSISTANT_5");
  }

  @Test
  void givenNoAssistants_whenRequestIsBuilt_thenNoContextLine() {
    // given
    var oldClient = new CodiWorkAgent.Request(UUID.randomUUID(), null, "안녕", null);
    // when
    String note = oldClient.assistantsNote();
    // then
    assertThat(oldClient.assistants()).isEmpty();
    assertThat(note).isEmpty();
  }

  @Test
  void givenJsonFromTheApp_whenParsed_thenNamesAreReadWithSlots() throws Exception {
    // given
    String json = """
        {"requestId":"%s","message":"맡겨 줘","assistantSlots":[1,2],"assistants":[{"slot":1,"name":"ChatGPT"}]}
        """.formatted(UUID.randomUUID());
    // when
    var body = JsonMapper.builder().build().readValue(json, CodiWorkAgent.Request.class);
    // then
    assertThat(body.assistants()).containsExactly(new NamedAssistant(1, "ChatGPT"));
    assertThat(body.assistantsNote()).isEqualTo("\n[기기에 등록한 비서] 「ChatGPT」=ASSISTANT_A, 이름 없음=ASSISTANT_B");
  }

  @Test
  void givenBothEngines_whenSystemPromptsAreRead_thenTheyCarryTheNameOnlyRule() {
    // given
    String rule = CodiPhoneAction.ASSISTANT_NAME_RULE;
    // when
    String work = CodiAgentPrompt.SYSTEM;
    String agent = CodiMessages.SYSTEM;
    // then
    assertThat(rule).contains("이름으로만").contains("비서 설정").contains("번호로 말하지 마세요");
    assertThat(work).contains(rule);
    assertThat(agent).contains(rule);
  }
}
