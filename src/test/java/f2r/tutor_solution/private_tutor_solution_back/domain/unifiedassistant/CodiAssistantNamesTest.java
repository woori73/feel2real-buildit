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
        .isEqualTo("\n[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함] 「ChatGPT」=ASSISTANT_A, 「제미나이」=ASSISTANT_B, 이름 없음=ASSISTANT_3");
    assertThat(body.assistantsNote()).doesNotContain("번호");
  }

  @Test
  void givenInvalidEntries_whenRequestIsBuilt_thenOnlyValidNamesRemain() {
    // given
    var names = new ArrayList<NamedAssistant>();
    names.add(null);
    names.add(new NamedAssistant(null, "예시 비서"));
    names.add(new NamedAssistant(0, "예시 비서"));
    names.add(new NamedAssistant(11, "예시 비서"));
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
    assertThat(body.assistantsNote()).isEqualTo("\n[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함] 「예시 비서」=ASSISTANT_5");
  }

  @Test
  void givenTenRegisteredAssistants_whenRequestIsBuilt_thenSlotsSixToTenMapToTheirCardTargets() {
    // given: 비서 칸 10개(원장 실사용 2026-12-11), 1~5는 예전 뜻 그대로
    var names = List.of(new NamedAssistant(1, "ChatGPT"), new NamedAssistant(10, "예시 비서"));
    // when
    var body = request(List.of(1, 6, 10, 11), names);
    // then: 11은 버린다
    assertThat(body.assistantSlots()).containsExactly(1, 6, 10);
    assertThat(body.assistantsNote()).isEqualTo(
        "\n[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함] 「ChatGPT」=ASSISTANT_A, 이름 없음=ASSISTANT_6, 「예시 비서」=ASSISTANT_10");
    assertThat(body.assistantNameMap()).containsExactly(java.util.Map.entry(1, "ChatGPT"), java.util.Map.entry(10, "예시 비서"));
  }

  @Test
  void givenSlotEleven_whenRequestIsBuilt_thenItIsRejected() {
    // given
    var names = List.of(new NamedAssistant(11, "예시 비서"));
    // when
    var body = request(List.of(11), names);
    // then
    assertThat(body.assistants()).isEmpty();
    assertThat(body.assistantSlots()).isEmpty();
    assertThat(body.assistantsNote()).isEmpty();
  }

  @Test
  void givenNamedAssistant_whenDelegationCardIsWritten_thenItUsesTheNameAndFallsBackToNumber() {
    // given: 맡김 카드가 「비서 4」처럼 번호로만 보이던 일(2026-12-11)
    var plan = CodiPhoneAction.parse(java.util.Map.of("app", "ASSISTANT_4", "action", "DELEGATE",
        "message", "이번 주 공개 설명회 일정 찾아 줘"), true);
    var names = java.util.Map.of(4, "예시 비서");
    // when
    String named = plan.summary(names);
    String unnamed = plan.summary(java.util.Map.of());
    // then
    assertThat(named).startsWith("예시 비서에게 맡길 지시:").doesNotContain("비서 4");
    assertThat(unnamed).startsWith("비서 4에게 맡길 지시:");
    assertThat(CodiPhoneAction.named("먼저 정리했어요.\n\n" + unnamed, plan, names))
        .isEqualTo("먼저 정리했어요.\n\n" + named);
    assertThat(CodiPhoneAction.named("다른 답", plan, names)).isEqualTo("다른 답");
    assertThat(CodiAgentConversation.withPhoneCard(List.of(), plan, names).getFirst().summary()).isEqualTo(named);
  }

  @Test
  void givenSlotTenTarget_whenParsed_thenItIsAnAssistantCardForSlotTen() {
    // given
    var args = java.util.Map.<String, Object>of("app", "ASSISTANT_10", "action", "DELEGATE", "message", "공개 자료 찾아 줘");
    // when
    var plan = CodiPhoneAction.parse(args, true);
    // then
    assertThat(plan.app().slot()).isEqualTo(10);
    assertThat(CodiPhoneAction.App.ASSISTANT_A.slot()).isEqualTo(1);
    assertThat(CodiPhoneAction.App.ASSISTANT_B.slot()).isEqualTo(2);
    assertThat(CodiPhoneAction.App.ASSISTANTS.slot()).isZero();
    assertThat(NamedAssistant.target(10)).isEqualTo("ASSISTANT_10");
    assertThat(plan.summary(java.util.Map.of(10, "예시 비서"))).startsWith("예시 비서에게 맡길 지시:");
  }

  @Test
  void givenBothEngines_whenSystemPromptsAreRead_thenOnlyTheOldEngineCarriesTheHandoffRule() {
    // given: 지시문에 기기 상태·등록 비서 목록이 들어간 일(2026-12-11)
    String rule = CodiPhoneAction.ASSISTANT_NAME_RULE;
    // when / then
    assertThat(rule).contains("카드 대상 값과 기기 상태는 코디 안쪽 값입니다");
    assertThat(CodiAgentPrompt.SYSTEM).contains(rule);
    // 새 코디 입구(2026-12-14)는 규칙 없이 사실 머리말만 둔다. 등록 비서 이름은 이번 턴 맥락의 데이터 줄로 간다.
    assertThat(CodiMessages.system(CodiMessages.CLAUDE, false)).doesNotContain(rule);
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
    assertThat(body.assistantsNote()).isEqualTo("\n[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함] 「ChatGPT」=ASSISTANT_A, 이름 없음=ASSISTANT_B");
  }

  @Test
  void givenBothEngines_whenSystemPromptsAreRead_thenOnlyTheOldEngineCarriesTheNameRule() {
    // given
    String rule = CodiPhoneAction.ASSISTANT_NAME_RULE;
    // when
    String work = CodiAgentPrompt.SYSTEM;
    String agent = CodiMessages.system(CodiMessages.CLAUDE, false);
    // then
    assertThat(rule).contains("사용자가 붙인 앱 이름").contains("그 이름으로 말합니다");
    assertThat(work).contains(rule);
    assertThat(agent).doesNotContain(rule);
  }
}
