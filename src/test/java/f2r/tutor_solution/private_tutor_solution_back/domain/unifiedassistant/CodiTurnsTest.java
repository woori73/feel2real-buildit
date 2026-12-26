package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 자리(LIGHT·WORK)×공급자(OpenAI·Claude) 섞어 쓰기. 가벼운 첫 단계(CHAT)는 없다. 두 공급자는 흉내(mock)다. */
class CodiTurnsTest {
  final CodiChatGpt gpt = mock(CodiChatGpt.class);
  final CodiMessages claude = mock(CodiMessages.class);
  final CodiToolActivity activity = new CodiToolActivity(ignored -> {}, ignored -> {});
  static final CodiBrain.Route OWNER = CodiBrain.route(true, false, false);
  static final CodiBrain.Route FREE = CodiBrain.route(false, false, false);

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
  void givenWorkOnClaude_whenOwnerTurnWithAcademyTools_thenClaudeWorkModelAnswersInOneCallWithoutOpenAi() {
    // given
    var brain = brain("chatgpt", "openai", "", "claude");
    when(claude.answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), eq("claude-work")))
        .thenReturn(reply("출결 초안을 만들었어요.", "claude-work", 40));
    // when
    var done = answer(brain, OWNER);
    // then
    assertThat(done.text()).isEqualTo("출결 초안을 만들었어요.");
    assertThat(done.usage()).isEqualTo(new CodiMessages.Usage(40, 1, 0, 0));
    verifyNoInteractions(gpt);
  }

  @Test
  void givenDefaultBrainClaude_whenFreeTurn_thenClaudeLightModelAnswersWithFullToolsAndNoOpenAiCall() {
    // given
    var brain = new CodiBrain("claude");
    when(claude.answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), eq("claude-sonnet-5-5")))
        .thenReturn(reply("보고서를 썼어요.", "claude-sonnet-5-5", 20));
    // when
    var done = answer(brain, FREE);
    // then
    assertThat(done.text()).isEqualTo("보고서를 썼어요.");
    verifyNoInteractions(gpt);
  }

  @Test
  void givenDefaultBrainChatGpt_whenFreeTurn_thenOpenAiAnswersOnTheLightTierAndClaudeIsNotCalled() {
    // given
    when(gpt.answer(anyList(), anyString(), any(), any(), any(), eq(CodiBrain.Tier.LIGHT), anyBoolean()))
        .thenReturn(reply("네.", "terra", 5));
    // when
    var done = answer(new CodiBrain("chatgpt"), FREE);
    // then
    assertThat(done.model()).isEqualTo("terra");
    verifyNoInteractions(claude);
  }

  @Test
  void givenOpenAiOutOfCredit_whenFreeTurn_thenClaudeAnswersTheSameTurn() {
    // given
    when(gpt.answer(anyList(), anyString(), any(), any(), any(), any(), anyBoolean()))
        .thenThrow(CodiQuota.exhausted("OpenAI", "credit_balance_exhausted"));
    when(claude.answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), eq("claude-light")))
        .thenReturn(reply("네.", "claude-light", 5));
    // when
    var done = answer(brain("chatgpt", "", "", ""), FREE);
    // then
    assertThat(done.model()).isEqualTo("claude-light");
  }

  @Test
  void givenToolAlreadyUsed_whenOpenAiRunsOut_thenNoticeInsteadOfDoingTheWorkTwice() {
    // given
    activity.start("f2r", "call-1", "f2r_student_search");
    when(gpt.answer(anyList(), anyString(), any(), any(), any(), any(), anyBoolean()))
        .thenThrow(CodiQuota.exhausted("OpenAI", "credit_balance_exhausted"));
    // when / then
    assertThatThrownBy(() -> answer(new CodiBrain("chatgpt"), FREE)).hasMessageContaining(CodiQuota.MESSAGE);
    verifyNoInteractions(claude);
  }

  @Test
  void givenClaudeQuotaExhausted_whenFreeTurn_thenNoticeOnce() {
    // given
    when(claude.answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), anyString()))
        .thenThrow(CodiQuota.exhausted("Claude", "provider_http_400_billing"));
    // when / then
    assertThatThrownBy(() -> answer(new CodiBrain("claude"), FREE)).hasMessageContaining(CodiQuota.MESSAGE);
    verify(claude, times(1)).answer(anyList(), anyString(), any(), any(), any(), anyString(), anyBoolean(), anyString());
    verifyNoInteractions(gpt);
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
    verifyNoInteractions(gpt);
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
