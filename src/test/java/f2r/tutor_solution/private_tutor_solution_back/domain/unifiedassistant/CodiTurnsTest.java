package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 자리(CHAT·LIGHT·WORK)×공급자(OpenAI·Claude) 섞어 쓰기와 넘기기. 두 공급자는 흉내(mock)다. */
class CodiTurnsTest {
  final CodiChatGpt gpt = mock(CodiChatGpt.class);
  final CodiMessages claude = mock(CodiMessages.class);
  final CodiToolActivity activity = new CodiToolActivity(ignored -> {}, ignored -> {});
  static final CodiBrain.Route OWNER_CHAT = CodiBrain.route(true, false, false);
  static final CodiBrain.Route FREE_CHAT = CodiBrain.route(false, false, false);

  {
    when(gpt.model(CodiBrain.Tier.CHAT)).thenReturn("luna");
    when(gpt.model(CodiBrain.Tier.LIGHT)).thenReturn("terra");
    when(gpt.model(CodiBrain.Tier.WORK)).thenReturn("sol");
  }

  private static CodiBrain brain(String defaultBrain, String chat, String light, String work) {
    return new CodiBrain(defaultBrain, chat, light, work, "claude-chat", "claude-light", "claude-work");
  }

  private CodiMessages.Reply answer(CodiBrain brain, CodiBrain.Route route) {
    return new CodiTurns(brain, gpt, claude).answer("auto", route, List.of(), "질문", "질문", null, null, activity, false);
  }

  private static CodiMessages.Reply reply(String text, String model, long input) {
    return new CodiMessages.Reply(text, model, new CodiMessages.Usage(input, 1, 0, 0));
  }

  @Test
  void givenChatOnOpenAiAndWorkOnClaude_whenLunaEscalatesForAnOwner_thenClaudeWorkModelAnswersWithSummedUsage() {
    // given
    var brain = brain("chatgpt", "openai", "", "claude");
    when(gpt.chat(anyList(), anyString(), any(), anyBoolean())).thenReturn(reply(CodiEscalation.MARKER, "luna", 5));
    when(claude.answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), eq("claude-work")))
        .thenReturn(reply("출결 초안을 만들었어요.", "claude-work", 40));
    // when
    var done = answer(brain, OWNER_CHAT);
    // then
    assertThat(done.text()).isEqualTo("출결 초안을 만들었어요.");
    assertThat(done.model()).isEqualTo("claude-work");
    assertThat(done.usage()).isEqualTo(new CodiMessages.Usage(45, 2, 0, 0));
    verify(gpt, never()).answer(anyList(), anyString(), any(), any(), any(), any(), anyBoolean());
  }

  @Test
  void givenClaudeDefaultButChatProviderOpenAi_whenFreeChat_thenLunaAnswersAndClaudeIsNotCalled() {
    // given
    var brain = brain("claude", "openai", "", "");
    when(gpt.chat(anyList(), anyString(), any(), anyBoolean())).thenReturn(reply("안녕하세요!", "luna", 5));
    // when
    var done = answer(brain, FREE_CHAT);
    // then
    assertThat(done.model()).isEqualTo("luna");
    verifyNoInteractions(claude);
  }

  @Test
  void givenClaudeDefaultButChatProviderOpenAi_whenLunaEscalates_thenClaudeLightModelAnswers() {
    // given
    var brain = brain("claude", "openai", "", "");
    when(gpt.chat(anyList(), anyString(), any(), anyBoolean())).thenReturn(reply("", "luna", 5));
    when(claude.answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), eq("claude-light")))
        .thenReturn(reply("조사했어요.", "claude-light", 30));
    // when
    var done = answer(brain, FREE_CHAT);
    // then
    assertThat(done.model()).isEqualTo("claude-light");
  }

  @Test
  void givenDefaultBrainClaude_whenFreeChatAndEscalation_thenClaudeChatThenClaudeLightAndNoOpenAiCall() {
    // given
    var brain = new CodiBrain("claude");
    when(claude.chat(anyList(), anyString(), any(), anyString(), eq("claude-haiku-5-5")))
        .thenReturn(reply(" " + CodiEscalation.MARKER, "claude-haiku-5-5", 3));
    when(claude.answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), eq("claude-sonnet-5-5")))
        .thenReturn(reply("보관함에서 찾았어요.", "claude-sonnet-5-5", 20));
    // when
    var done = answer(brain, FREE_CHAT);
    // then
    assertThat(done.text()).isEqualTo("보관함에서 찾았어요.");
    assertThat(done.usage().input()).isEqualTo(23);
    verifyNoInteractions(gpt);
  }

  @Test
  void givenClaudeChatModelUnavailable_whenFreeChat_thenNextTierAnswers() {
    // given
    var brain = new CodiBrain("claude");
    when(claude.chat(anyList(), anyString(), any(), anyString(), anyString())).thenReturn(null);
    when(claude.answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), anyString()))
        .thenReturn(reply("네.", "claude-sonnet-5-5", 20));
    // when
    var done = answer(brain, FREE_CHAT);
    // then
    assertThat(done.usage().input()).isEqualTo(20);
  }

  @Test
  void givenQuotaExhaustedOnTheChatTier_whenFreeChat_thenNoticeWithoutFallbackOnEitherProvider() {
    // given
    when(gpt.chat(anyList(), anyString(), any(), anyBoolean())).thenThrow(CodiQuota.exhausted("OpenAI", "insufficient_quota"));
    when(claude.chat(anyList(), anyString(), any(), anyString(), anyString()))
        .thenThrow(CodiQuota.exhausted("Claude", "provider_http_400_billing"));
    // when / then
    assertThatThrownBy(() -> answer(new CodiBrain("chatgpt"), FREE_CHAT)).hasMessageContaining(CodiQuota.MESSAGE);
    assertThatThrownBy(() -> answer(new CodiBrain("claude"), FREE_CHAT)).hasMessageContaining(CodiQuota.MESSAGE);
    verify(gpt, never()).answer(anyList(), anyString(), any(), any(), any(), any(), anyBoolean());
    verify(claude, never()).answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), anyString());
  }

  @Test
  void givenAttachmentsWithWorkOnClaude_whenAnswering_thenClaudeWorkModelAnswersDirectly() {
    // given
    var brain = brain("chatgpt", "", "", "claude");
    when(claude.answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), eq("claude-work")))
        .thenReturn(reply("채점했어요.", "claude-work", 50));
    // when
    var done = answer(brain, CodiBrain.route(false, true, false));
    // then
    assertThat(done.model()).isEqualTo("claude-work");
    verify(gpt, never()).chat(anyList(), anyString(), any());
  }

  @Test
  void givenQuotaCodes_whenClassifying_thenOnlyExhaustionCountsAndPlainRateLimitDoesNot() {
    // given / when / then
    assertThat(CodiQuota.openAiCode(429, "{\"error\":{\"code\":\"insufficient_quota\"}}")).isEqualTo("insufficient_quota");
    assertThat(CodiQuota.openAiCode(429, "{\"error\":{\"code\":\"billing_hard_limit_reached\"}}"))
        .isEqualTo("billing_hard_limit_reached");
    assertThat(CodiQuota.openAiCode(429, "{\"error\":{\"code\":\"rate_limit_exceeded\"}}")).isNull();
    assertThat(CodiQuota.claudeExhausted("provider_http_400_billing")).isTrue();
    assertThat(CodiQuota.claudeExhausted("provider_http_429")).isFalse();
  }
}
