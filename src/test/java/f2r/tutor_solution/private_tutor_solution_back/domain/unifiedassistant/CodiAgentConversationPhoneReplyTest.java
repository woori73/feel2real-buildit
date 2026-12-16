package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodiAgentConversationPhoneReplyTest {
  @Test
  void givenApprovalQuestion_whenOwnerSaysYes_thenSaysItWillPressThatButton() {
    // given
    String question = "「결제하기」 누를까요?";
    // when
    String said = CodiAgentConversation.phoneReply(question, "네");
    // then
    assertThat(said).contains("「결제하기」").contains("누르고 이어서");
  }

  @Test
  void givenApprovalQuestion_whenOwnerSaysNo_thenSaysItWillStop() {
    // given / when / then
    assertThat(CodiAgentConversation.phoneReply("「보내기」 누를까요?", "아니요")).contains("누르지 않고 멈출게요");
  }

  @Test
  void givenOpenQuestion_whenOwnerAnswers_thenSaysItContinues() {
    // given / when / then
    assertThat(CodiAgentConversation.phoneReply("어느 방에 보낼까요?", "엄마 방")).contains("이어서 할게요");
  }
}
