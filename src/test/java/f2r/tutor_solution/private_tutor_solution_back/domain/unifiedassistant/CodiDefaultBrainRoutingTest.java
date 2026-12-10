package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** 기본이 ChatGPT일 때 코디의 자동·업무 호출이 Claude 대신 OpenAI(작업/가벼운 모델)로 가는지. */
class CodiDefaultBrainRoutingTest {
  private final CodiBrain chatgpt = new CodiBrain("chatgpt");
  private final CodiBrain claude = new CodiBrain("claude");
  private final List<CodiChiefCompare.Answer> answers = List.of(
      new CodiChiefCompare.Answer("비서 A", "금요일 010-1234-5678", true),
      new CodiChiefCompare.Answer("비서 B", "토요일", true));

  @Test
  void givenChatGptDefault_whenComparingDelegates_thenWorkModelAnswersAndClaudeIsNotCalled() {
    // given
    var engine = mock(ClaudeCodiChatEngine.class);
    var gpt = mock(CodiChatGpt.class);
    when(gpt.text(eq(true), anyString(), anyString(), eq(1200)))
        .thenReturn(new CodiChatGpt.Completion(" 일치: 없음 010-1234-5678 ", "work", 30, 4, 0));
    var chief = new CodiChiefCompare(engine, gpt, chatgpt);
    // when
    var compared = chief.compare(answers);
    var reviewed = chief.review("주말 전시 조사", answers);
    // then
    assertThat(compared).isEqualTo(new CodiChiefCompare.Report("일치: 없음 가림", 30, 4));
    assertThat(reviewed.text()).isEqualTo("일치: 없음 가림");
    verify(gpt).text(eq(true), eq(CodiChiefCompare.rules(null)), contains("[비서 A]"), eq(1200));
    verify(gpt).text(eq(true), eq(CodiChiefCompare.REVIEW_RULES), contains("[원래 계획]\n주말 전시 조사"), eq(1200));
    verifyNoInteractions(engine);
  }

  @Test
  void givenClaudeDefault_whenComparingDelegates_thenClaudeStillAnswers() {
    // given
    var engine = mock(ClaudeCodiChatEngine.class);
    var gpt = mock(CodiChatGpt.class);
    var message = mock(com.anthropic.models.messages.Message.class);
    var usage = mock(com.anthropic.models.messages.Usage.class);
    when(message.content()).thenReturn(List.of(com.anthropic.models.messages.ContentBlock.ofText(
        com.anthropic.models.messages.TextBlock.builder().text("보고").citations(List.of()).build())));
    when(message.usage()).thenReturn(usage);
    when(engine.chiefCompare(answers)).thenReturn(message);
    // when
    var report = new CodiChiefCompare(engine, gpt, claude).compare(answers);
    // then
    assertThat(report.text()).isEqualTo("보고");
    verifyNoInteractions(gpt);
  }

  @Test
  void givenChatGptDefault_whenMeetingNotesRunInBackground_thenLightModelReadsTheSource() {
    // given
    var engine = mock(ClaudeCodiChatEngine.class);
    var gpt = mock(CodiChatGpt.class);
    when(gpt.text(eq(false), eq("규칙"), contains("발화"), eq(12000)))
        .thenReturn(new CodiChatGpt.Completion("```json\n{\"ok\":true}\n```", "light", 1, 1, 0));
    var notes = new MeetingNotes(JsonMapper.builder().build(), engine, gpt, chatgpt);
    // when
    var node = org.springframework.test.util.ReflectionTestUtils.<tools.jackson.databind.JsonNode>invokeMethod(
        notes, "ask", "규칙", Map.of("lines", List.of("발화")));
    // then
    assertThat(node.path("ok").asBoolean()).isTrue();
    verifyNoInteractions(engine);
  }

  @Test
  void givenSwitchBackToClaude_whenAutoTurnAndBackgroundCallsRun_thenClaudeHandlesThemAndOpenAiIsUntouched() {
    // given
    var back = new CodiBrain("claude");
    var engine = mock(ClaudeCodiChatEngine.class);
    var gpt = mock(CodiChatGpt.class);
    when(engine.meetingSummary(eq("규칙"), contains("발화"))).thenReturn("{\"ok\":true}");
    var notes = new MeetingNotes(JsonMapper.builder().build(), engine, gpt, back);
    // when
    String auto = back.provider("auto");
    String missing = back.provider((String) null);
    var node = org.springframework.test.util.ReflectionTestUtils.<tools.jackson.databind.JsonNode>invokeMethod(
        notes, "ask", "규칙", Map.of("lines", List.of("발화")));
    // then
    assertThat(auto).isEqualTo("Claude");
    assertThat(missing).isEqualTo("Claude");
    assertThat(node.path("ok").asBoolean()).isTrue();
    verify(engine).meetingSummary(eq("규칙"), contains("발화"));
    verifyNoInteractions(gpt);
  }

  @Test
  void givenChatGptDefault_whenPhoneScreenIsDriven_thenWorkModelMustPickOneKnownFunction() {
    // given
    var engine = mock(ClaudeCodiChatEngine.class);
    var gpt = mock(CodiChatGpt.class);
    when(gpt.call(eq(true), anyString(), anyList(), anyList()))
        .thenReturn(new CodiChatGpt.Call("phone_tap", Map.of("node", 3), 50, 4, 20));
    var planner = new CodiPhonePlanner(engine, gpt, chatgpt);
    // when
    var move = planner.next("지도 열기", "{\"nodes\":[]}", "anBn");
    // then
    assertThat(move).isEqualTo(new CodiPhonePlanner.Move("phone_tap", Map.of("node", 3),
        new CodiPhonePlanner.Usage(30, 4, 20, 0)));
    verifyNoInteractions(engine);
  }

  @Test
  void givenUnknownFunction_whenPhonePlannerUsesChatGpt_thenRejectsTheMove() {
    // given
    var gpt = mock(CodiChatGpt.class);
    when(gpt.call(eq(true), anyString(), anyList(), anyList()))
        .thenReturn(new CodiChatGpt.Call("phone_pay", Map.of(), 1, 1, 0));
    var planner = new CodiPhonePlanner(mock(ClaudeCodiChatEngine.class), gpt, chatgpt);
    // when / then
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> planner.next("결제", "{}", null))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void givenPhoneTools_whenConvertedForOpenAi_thenEveryToolBecomesAStrictObjectFunction() {
    // given / when
    var functions = CodiPhonePlanner.functions();
    var evidence = CodiPhonePlanner.evidence("목표", "{}", "anBn");
    // then
    assertThat(functions).hasSize(CodiPhonePlanner.SCHEMAS.size());
    assertThat(functions.stream().map(f -> f.get("name"))).contains("phone_tap", "phone_done");
    @SuppressWarnings("unchecked")
    var tap = (Map<String, Object>) functions.stream().filter(f -> "phone_type".equals(f.get("name")))
        .findFirst().orElseThrow().get("parameters");
    assertThat(tap.get("required")).isEqualTo(List.of("node", "text"));
    assertThat(tap.get("additionalProperties")).isEqualTo(false);
    assertThat(evidence).hasSize(2);
    assertThat(evidence.get(1).get("image_url")).isEqualTo("data:image/jpeg;base64,anBn");
    assertThat(CodiPhonePlanner.evidence("목표", "{}", null)).hasSize(1);
  }

  @Test
  void givenTurns_whenRouting_thenFreeChatStartsOnChatAndAttachmentsOrCardRepliesUseWorkModel() {
    // given
    var tools = mock(CodiAgentMcp.Turn.class);
    when(tools.hasCoordinatorAccess()).thenReturn(true);
    var plain = new CodiWorkAgent.Request(UUID.randomUUID(), null, "안녕", null);
    var cardReply = new CodiWorkAgent.Request(UUID.randomUUID(), null, "네", null, "card-1");
    var attached = new CodiWorkAgent.Request(UUID.randomUUID(), null, "", null, null, false, List.of(UUID.randomUUID()));
    long academy = 12L;
    var chatThenWork = new CodiBrain.Route(CodiBrain.Tier.CHAT, CodiBrain.Tier.WORK);
    var chatThenLight = new CodiBrain.Route(CodiBrain.Tier.CHAT, CodiBrain.Tier.LIGHT);
    var work = new CodiBrain.Route(CodiBrain.Tier.WORK, CodiBrain.Tier.WORK);
    // when / then
    assertThat(CodiAgentConversation.route(academy, tools, null, plain)).isEqualTo(chatThenWork);
    assertThat(CodiAgentConversation.route(CodiAppAccess.PERSONAL, tools, null, plain)).isEqualTo(chatThenLight);
    assertThat(CodiAgentConversation.route(academy, null, null, plain)).isEqualTo(chatThenLight);
    assertThat(CodiAgentConversation.route(CodiAppAccess.PERSONAL, null, null, cardReply)).isEqualTo(work);
    assertThat(CodiAgentConversation.route(CodiAppAccess.PERSONAL, null, null, attached)).isEqualTo(work);
    assertThat(CodiAgentConversation.route(CodiAppAccess.PERSONAL, null, mock(CodiGradingPhotos.class), plain))
        .isEqualTo(work);
  }

  @Test
  void givenClaudeDefault_whenAutoTurnAndDelegateCompareAndPhoneStepRun_thenOpenAiIsNeverCalled() {
    // given
    var engine = mock(ClaudeCodiChatEngine.class);
    var gpt = mock(CodiChatGpt.class);
    var message = mock(com.anthropic.models.messages.Message.class);
    when(message.content()).thenReturn(List.of(com.anthropic.models.messages.ContentBlock.ofText(
        com.anthropic.models.messages.TextBlock.builder().text("보고").citations(List.of()).build())));
    when(message.usage()).thenReturn(mock(com.anthropic.models.messages.Usage.class));
    when(engine.chiefCompare(answers)).thenReturn(message);
    when(engine.phoneStep(anyString(), anyString(), org.mockito.ArgumentMatchers.isNull())).thenThrow(new IllegalStateException("claude"));
    // when
    String provider = claude.provider("auto");
    new CodiChiefCompare(engine, gpt, claude).compare(answers);
    var planner = new CodiPhonePlanner(engine, gpt, claude);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> planner.next("지도", "{}", null))
        .hasMessage("claude");
    // then
    assertThat(provider).isEqualTo("Claude");
    assertThat(claude.openAi(CodiBrain.Tier.LIGHT)).isFalse();
    verifyNoInteractions(gpt);
  }

  @Test
  void givenServerDefault_whenRenderingTheModelSelect_thenAutoNamesChatGptOnlyWhenItIsTheDefault() {
    // given / when / then
    assertThat(CodiAppPageController.autoBrainLabel("chatgpt")).isEqualTo("자동 (ChatGPT)");
    assertThat(CodiAppPageController.autoBrainLabel("claude")).isEqualTo("자동");
    assertThat(CodiAppPageController.autoBrainLabel(null)).isEqualTo("자동");
  }
}
