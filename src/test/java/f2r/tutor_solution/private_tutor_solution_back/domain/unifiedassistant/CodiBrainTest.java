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
    assertThat(brain.provider(null)).isEqualTo("ChatGPT");
    assertThat(brain.chatGptByDefault()).isTrue();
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
    assertThat(brain.chatGptByDefault()).isFalse();
  }

  @Test
  void givenTypoInSetting_whenStarting_thenFailsInsteadOfGuessing() {
    // given / when / then
    assertThatThrownBy(() -> new CodiBrain("openai")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CodiBrain("")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenTurnSignals_whenDecidingWork_thenAnyAcademySignalMeansWorkModel() {
    // given / when / then
    assertThat(CodiBrain.work(true, false, false)).isTrue();
    assertThat(CodiBrain.work(false, true, false)).isTrue();
    assertThat(CodiBrain.work(false, false, true)).isTrue();
    assertThat(CodiBrain.work(false, false, false)).isFalse();
  }
}
