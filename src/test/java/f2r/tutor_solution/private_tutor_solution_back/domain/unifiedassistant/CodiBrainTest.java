package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CodiBrainTest {

  @Test
  void givenChatGptDefault_whenClientSendsAutoOrNothing_thenChatGptAnswers() {
    // given
    var brain = new CodiBrain("chatgpt");
    // when / then
    assertThat(brain.provider("auto")).isEqualTo("ChatGPT");
    assertThat(brain.provider((String) null)).isEqualTo("ChatGPT");
    assertThat(brain.provider(CodiBrain.Tier.CHAT)).isEqualTo(CodiBrain.OPENAI);
  }

  @Test
  void givenChatGptDefault_whenClientChoosesClaudeExplicitly_thenClaudeIsHonored() {
    // given
    var brain = new CodiBrain("chatgpt");
    // when
    String provider = brain.provider("claude");
    // then
    assertThat(provider).isEqualTo("Claude");
  }

  @Test
  void givenClaudeDefault_whenAutoOrChatGpt_thenAutoStaysClaudeAndExplicitChatGptIsHonored() {
    // given
    var brain = new CodiBrain(" Claude ");
    // when / then
    assertThat(brain.defaultBrain()).isEqualTo("claude");
    assertThat(brain.provider("auto")).isEqualTo("Claude");
    assertThat(brain.provider("chatgpt")).isEqualTo("ChatGPT");
    assertThat(brain.provider(CodiBrain.Tier.WORK)).isEqualTo(CodiBrain.CLAUDE);
  }

  @Test
  void givenTypoInSetting_whenStarting_thenFailsInsteadOfGuessing() {
    // given / when / then
    assertThatThrownBy(() -> new CodiBrain("openai")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CodiBrain("")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenTurnSignals_whenRouting_thenAttachmentsAndCardRepliesGoToWorkAndPlainTextStartsOnChat() {
    // given
    var work = new CodiBrain.Route(CodiBrain.Tier.WORK, CodiBrain.Tier.WORK);
    // when / then
    assertThat(CodiBrain.route(false, true, false)).isEqualTo(work);
    assertThat(CodiBrain.route(true, false, true)).isEqualTo(work);
    assertThat(CodiBrain.route(false, false, false))
        .isEqualTo(new CodiBrain.Route(CodiBrain.Tier.CHAT, CodiBrain.Tier.LIGHT));
    assertThat(CodiBrain.route(true, false, false))
        .isEqualTo(new CodiBrain.Route(CodiBrain.Tier.CHAT, CodiBrain.Tier.WORK));
  }

  private static CodiBrain brain(String defaultBrain, String chat, String light, String work) {
    return new CodiBrain(defaultBrain, chat, light, work, "claude-chat", "claude-light", "claude-work");
  }

  @Test
  void givenClaudeDefaultAndChatProviderOpenAi_whenResolving_thenPerTierSettingWins() {
    // given
    var brain = brain("claude", "openai", "", "");
    // when / then
    assertThat(brain.provider(CodiBrain.Tier.CHAT)).isEqualTo(CodiBrain.OPENAI);
    assertThat(brain.provider(CodiBrain.Tier.LIGHT)).isEqualTo(CodiBrain.CLAUDE);
    assertThat(brain.provider(CodiBrain.Tier.WORK)).isEqualTo(CodiBrain.CLAUDE);
    assertThat(brain.claudeModel(CodiBrain.Tier.WORK)).isEqualTo("claude-work");
  }

  @Test
  void givenMixedTiers_whenScreenChoosesAProvider_thenThatTurnUsesItForEveryTier() {
    // given
    var brain = brain("chatgpt", "", "", "claude");
    // when / then
    assertThat(brain.provider(CodiBrain.Tier.WORK, "auto")).isEqualTo(CodiBrain.CLAUDE);
    assertThat(brain.provider(CodiBrain.Tier.CHAT, "auto")).isEqualTo(CodiBrain.OPENAI);
    assertThat(brain.provider(CodiBrain.Tier.WORK, "chatgpt")).isEqualTo(CodiBrain.OPENAI);
    assertThat(brain.provider(CodiBrain.Tier.CHAT, "claude")).isEqualTo(CodiBrain.CLAUDE);
  }

  @Test
  void givenTypoInTierProvider_whenStarting_thenFails() {
    // given / when / then
    assertThatThrownBy(() -> brain("chatgpt", "gemini", "", "")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenStudentSignals_whenRouting_thenStudentsMirrorOwnersWithoutAcademyTools() {
    // given / when / then: 글 턴은 자유대화 → 넘기면 일반 업무(학원 도구 없는 턴), 사진은 원장처럼 학원 핵심 업무 자리
    assertThat(CodiBrain.studentRoute(false, false))
        .isEqualTo(new CodiBrain.Route(CodiBrain.Tier.CHAT, CodiBrain.Tier.LIGHT))
        .isEqualTo(CodiBrain.route(false, false, false));
    assertThat(CodiBrain.studentRoute(true, false))
        .isEqualTo(new CodiBrain.Route(CodiBrain.Tier.WORK, CodiBrain.Tier.WORK));
    assertThat(CodiBrain.studentRoute(false, true))
        .isEqualTo(new CodiBrain.Route(CodiBrain.Tier.LIGHT, CodiBrain.Tier.LIGHT));
  }
}
