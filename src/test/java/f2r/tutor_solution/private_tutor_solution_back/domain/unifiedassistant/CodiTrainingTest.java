package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CodiTrainingTest {

  @Test
  void replyMarksWhichCardsTrainingMayPress() {
    // given: 코디 답에 비서들에게 묻기 카드와 화면 누르기(보내기) 카드가 함께 있다
    var answer = new CodiWorkAgent.Answer(UUID.randomUUID(), "물어볼게요", List.of(
        new CodiWorkAgent.Card("a", "ASK_ASSISTANTS", "비서들에게 묻기", List.of(), "review_required", false),
        new CodiWorkAgent.Card("b", "PHONE_TAP", "보내기 누르기", List.of(), "review_required", false)),
        null, "m", null, List.of(), List.of(), List.of());

    // when
    var reply = CodiTraining.reply(answer);

    // then: 묻기 카드만 훈련에서 누를 수 있고, 보내기는 원장 몫이다
    @SuppressWarnings("unchecked")
    var cards = (List<Map<String, Object>>) reply.get("cards");
    assertThat(reply.get("message")).isEqualTo("물어볼게요");
    assertThat(cards).extracting(c -> c.get("trainingCanPress")).containsExactly(true, false);
  }

  @Test
  void trainingConversationIsHiddenAndStablePerRoom() {
    // given
    var room = UUID.randomUUID();

    // when
    var first = CodiAgentConversation.trainingConversation(room);
    var again = CodiAgentConversation.trainingConversation(room);

    // then: 같은 방이면 늘 같은 훈련 대화이고, 자동 점검 대화와 다르다
    assertThat(first).isEqualTo(again).isNotEqualTo(CodiAgentConversation.selfCheckConversation(room));
  }

  @Test
  void paymentAndSendCardsStayWithOwner() {
    // given / when
    var allowed = CodiAgentConversation.TRAINING_CARDS;

    // then
    assertThat(allowed).containsExactlyInAnyOrder("ASK_ASSISTANTS", "PHONE_START", "PHONE_CANCEL")
        .doesNotContain("PHONE_TAP", "MCP", "NOTICE", "DEMO_PAYMENT", "UNDO", "PERSON_MEMORY");
  }
}
