package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/**
 * 2026-12-11 운영(안드로이드 코디 앱): 새 대화에서 「오늘 수업 정리해 줘」를 보냈는데 코디가 일을 하지 않고
 * 「Claude에게 맡길 지시: [코디 위임] NO」 카드를 띄웠다. 위임 도구가 비어 있지만 않으면 어떤 값이든(한 낱말 「NO」, 학교 이름)
 * 카드·기기 글로 받아 준 것이 직접 원인이다. 규칙(낱말 분기)을 더하지 않고, 지시 글이 아닌 값은 모델에 도구 오류로 돌려
 * 지시 전문을 다시 쓰거나 직접 하게 한다. 시험 값은 모두 가명이다.
 */
class CodiDelegationInstructionTest {
  static final String REQUEST = "오늘 수업 정리해 줘";
  static final String FULL_INSTRUCTION = "예시중 2학년 영어 기말 범위를 공개 자료에서 찾아 단원·쪽수 표로 정리해 주세요.";

  private static Map<String, Object> delegate(Object message) {
    var args = new LinkedHashMap<String, Object>();
    args.put("app", "ASSISTANT_A");
    args.put("action", "DELEGATE");
    args.put("message", message);
    return args;
  }

  @Test
  void givenOneWordNo_whenParsingDelegation_thenRejectedWithGuidanceForTheModel() {
    // given: 운영에서 카드가 된 값
    var args = delegate("NO");
    // when / then: 카드가 되지 않고, 모델에 지시 전문을 쓰거나 직접 하라는 값 오류가 간다
    assertThatThrownBy(() -> CodiPhoneAction.parse(args, true))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("지시 전문")
        .hasMessageContaining("「NO」, 낱말 1개")
        .hasMessageContaining("message 글만 받습니다")
        .hasMessageContaining("직접 하세요");
  }

  @Test
  void givenPrefixedNoOrSchoolNameOnly_whenParsingDelegation_thenRejectedTheSameWay() {
    // given: 모델이 카드 문구를 흉내 내 접두어를 붙인 값, 앞서 운영에서 넘어간 「학교 이름 한 줄」
    var prefixed = delegate("[코디 위임] NO");
    var school = delegate("예시중학교 2학년");
    // when / then
    assertThatThrownBy(() -> CodiPhoneAction.parse(prefixed, false))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("「NO」, 낱말 1개");
    assertThatThrownBy(() -> CodiPhoneAction.parse(school, false))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("낱말 2개");
  }

  @Test
  void givenInstructionWrittenInTargetAndNoInMessage_whenParsing_thenToldTargetIsNotSent_notALengthError() {
    // given: 지시를 target에 적고 message에는 한 낱말(target 80자 한도에 걸려 엉뚱한 길이 오류가 나던 길)
    var args = delegate("NO");
    args.put("target", FULL_INSTRUCTION + " " + "가".repeat(80));
    // when / then
    assertThatThrownBy(() -> CodiPhoneAction.parse(args, true))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("target 값은 받는 비서에게 가지 않습니다")
        .hasMessageNotContaining("80자");
  }

  @Test
  void givenUnspacedSentence_whenParsing_thenAcceptedByLengthNotWordCount() {
    // given: 띄어 쓰지 않는 언어의 지시 한 문장
    var args = delegate("東京の明日の天気を調べてまとめてください");
    // when
    var plan = CodiPhoneAction.parse(args, true);
    // then
    assertThat(plan.message()).isEqualTo("東京の明日の天気を調べてまとめてください");
  }

  @Test
  void givenBooleanOrListMessage_whenParsing_thenRejectedInsteadOfBecomingTheWordFalse() {
    // given
    var bool = delegate(Boolean.FALSE);
    var list = delegate(List.of("NO"));
    // when / then
    assertThatThrownBy(() -> CodiPhoneAction.parse(bool, true)).hasMessage("message는 글(문자열)로 넣어 주세요.");
    assertThatThrownBy(() -> CodiPhoneAction.parse(list, true)).hasMessage("message는 글(문자열)로 넣어 주세요.");
  }

  @Test
  void givenFullInstruction_whenParsing_thenCardAndDeviceCarryItWhole() {
    // given
    var args = delegate(FULL_INSTRUCTION);
    // when
    var plan = CodiPhoneAction.parse(args, true);
    // then
    assertThat(CodiPhoneAction.notInstruction(FULL_INSTRUCTION, "")).isNull();
    assertThat(plan.summary()).endsWith("[코디 위임] " + FULL_INSTRUCTION);
    assertThat(plan.device().get("message")).startsWith(FULL_INSTRUCTION + "\n\n");
  }

  @Test
  void givenClaudeEngineCallsDelegationWithNo_whenTheModelThenDoesTheWork_thenNoCardAndTheAnswerIsTheWork() throws Exception {
    // given: 첫 호출은 「NO」 위임, 도구 오류를 받은 모델은 직접 답한다(로컬 스트림 서버로 흉내)
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    // when
    var reply = CodiMessagesPhoneTest.withServer(bodies,
        (exchange, call) -> {
          if (call == 1) CodiMessagesPhoneTest.sendToolUse(exchange, delegate("NO"));
          else CodiAgentTransportTest.sendStream(exchange, false, "오늘 수업 정리입니다.");
        },
        transport -> transport.answer(List.of(), REQUEST, null, null, ignored -> {}, REQUEST, true));
    // then: 모델은 도구 오류(지시 전문·직접 하기)를 들었고, 카드 없이 일한 답이 나온다
    assertThat(bodies).hasSize(2);
    assertThat(bodies.get(1).toString()).contains("tool_result", "is_error", "지시 전문", "직접 하세요");
    assertThat(reply.phone()).isNull();
    assertThat(reply.text()).isEqualTo("오늘 수업 정리입니다.").doesNotContain("[코디 위임]");
  }

  @Test
  void givenClaudeEngineCallsDelegationWithNo_whenTheModelRewritesTheInstruction_thenCardCarriesTheFullInstruction() throws Exception {
    // given: 첫 호출 「NO」, 두 번째 호출은 지시 전문
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    // when
    var reply = CodiMessagesPhoneTest.withServer(bodies,
        (exchange, call) -> CodiMessagesPhoneTest.sendToolUse(exchange, delegate(call == 1 ? "NO" : FULL_INSTRUCTION)),
        transport -> transport.answer(List.of(), "이거 Claude에 맡겨", null, null, ignored -> {}, "이거 Claude에 맡겨", true));
    // then
    assertThat(bodies).hasSize(2);
    assertThat(reply.phone().message()).isEqualTo(FULL_INSTRUCTION);
    assertThat(reply.text()).endsWith("[코디 위임] " + FULL_INSTRUCTION);
  }

  @Test
  void givenNewChatFlag_whenBuildingTheUserTurnNote_thenOneFactLineOnlyForTheFirstRequestAfterNewChat() {
    // given
    var fresh = new CodiWorkAgent.Request(UUID.randomUUID(), null, REQUEST, null, null, false, List.of(), true, null,
        List.of(1), "auto", List.of(), null, true);
    var continued = new CodiWorkAgent.Request(UUID.randomUUID(), null, REQUEST, null, null, false, List.of(), true, null,
        List.of(1), "auto", List.of(), null);
    // when / then: 새 대화 뒤 첫 요청에만 사실 한 줄이 붙고, 모델이 그 줄을 지시문에 옮겨 적어도 넘기는 글에서는 떨어진다
    assertThat(fresh.newChatNote()).isEqualTo(CodiWorkAgent.NEW_CHAT_NOTE).contains("[새 대화]", "새로 시작한 일");
    assertThat(continued.newChat()).isFalse();
    assertThat(continued.newChatNote()).isEmpty();
    assertThat(CodiPhoneAction.handoffText(FULL_INSTRUCTION + CodiWorkAgent.NEW_CHAT_NOTE)).isEqualTo(FULL_INSTRUCTION);
  }

  @Test
  void givenNewChatJson_whenDeserializingRequest_thenFlagIsRead() throws Exception {
    // given: 앱이 보내는 요청 본문
    String body = "{\"requestId\":\"" + UUID.randomUUID() + "\",\"message\":\"" + REQUEST + "\",\"newChat\":true}";
    // when
    var request = tools.jackson.databind.json.JsonMapper.builder().build().readValue(body, CodiWorkAgent.Request.class);
    // then
    assertThat(request.newChat()).isTrue();
    assertThat(request.newChatNote()).isEqualTo(CodiWorkAgent.NEW_CHAT_NOTE);
  }

  @Test
  void givenToolDescription_whenRead_thenStatesTheSameF2rToolsAndThatTargetIsNotSent() {
    // given / when
    String description = CodiPhoneAction.DESCRIPTION;
    // then: 사용자의 Claude에 F2R 일을 넘길 까닭이 없다는 사실, target은 가지 않는다는 사실
    assertThat(description).contains("사용자의 Claude에 연결된 것과 같은 F2R 도구입니다", "target은 외부 비서에게 가지 않습니다");
  }
}
