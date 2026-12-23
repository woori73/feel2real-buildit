package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class CodiMemberFeedbackControllerTest {
  private static final String HERE = "https://feel2real.co.kr";
  private final AssistantRoomService rooms = mock(AssistantRoomService.class);
  private final CodiMemberFeedbackController api = new CodiMemberFeedbackController(rooms, 7, List.of(HERE));

  @Test void givenMemberIdea_whenSent_thenPostedToRoomWithoutName() {
    // given
    var idea = new CodiMemberFeedbackController.Feedback(" 글씨가 작아요 ", "r1");
    // when
    var answer = api.send(HERE, idea);
    // then
    assertThat(answer).containsEntry("sent", true);
    verify(rooms).postFeedback(7, "r1", "카페 회원 의견", "[회원 앱 의견]\n글씨가 작아요");
  }

  @Test void givenBlankTooLongOrOtherSite_whenSent_thenRefused() {
    // given
    var blank = new CodiMemberFeedbackController.Feedback("  ", "r1");
    var tooLong = new CodiMemberFeedbackController.Feedback("가".repeat(1001), "r1");
    // when / then
    assertThatThrownBy(() -> api.send(HERE, blank)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> api.send(HERE, tooLong)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> api.send("https://other.example", blank)).isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(rooms);
  }
}
