package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiScreens.Screen;
import java.util.List;
import org.junit.jupiter.api.Test;

class CodiScreensTest {

  @Test
  void givenScreenLineAtEnd_whenSplitting_thenLineIsRemovedAndKeyBecomesScreen() {
    // given
    String reply = "비서방을 열어 드릴게요.\n[[화면: room]]";

    // when
    var split = CodiScreens.split(reply, false);

    // then
    assertThat(split.text()).isEqualTo("비서방을 열어 드릴게요.");
    assertThat(split.screens()).containsExactly(Screen.ROOM);
  }

  @Test
  void givenUnknownOrRepeatedKeys_whenSplitting_thenOnlyAllowedKeysUpToMaxRemain() {
    // given
    String reply = "열어 드릴게요. [[화면: hack]] [[화면：inbox]] [[화면: inbox]] [[화면: meeting]] [[화면: voice]]";

    // when
    var split = CodiScreens.split(reply, false);

    // then
    assertThat(split.text()).isEqualTo("열어 드릴게요.");
    assertThat(split.screens()).containsExactly(Screen.INBOX, Screen.MEETING);
  }

  @Test
  void givenPersonalAssistant_whenAcademyScreenRequested_thenItIsDroppedButLineStillHidden() {
    // given
    String reply = "자료함은 학원 업무 공간에서 쓸 수 있어요.\n[[화면: inbox]]\n[[화면: voice]]";

    // when
    var split = CodiScreens.split(reply, true);

    // then
    assertThat(split.text()).isEqualTo("자료함은 학원 업무 공간에서 쓸 수 있어요.");
    assertThat(split.screens()).containsExactly(Screen.VOICE);
  }

  @Test
  void givenNoScreenLine_whenSplitting_thenReplyIsUnchanged() {
    // given / when
    var split = CodiScreens.split("안녕하세요.", false);

    // then
    assertThat(split.text()).isEqualTo("안녕하세요.");
    assertThat(split.screens()).isEmpty();
  }

  @Test
  void givenScreens_whenMakingCards_thenEachIsAScreenCardWithKeyAndLabelOnly() {
    // given / when
    var cards = CodiScreens.withScreenCards(List.of(), List.of(Screen.MEETING, Screen.NEW_CHAT));

    // then
    assertThat(cards).extracting(CodiWorkAgent.Card::type).containsOnly("SCREEN");
    assertThat(cards).extracting(CodiWorkAgent.Card::summary).containsExactly("회의 기록 시작", "새 대화 시작");
    assertThat(cards.getFirst().choices()).containsExactly(new CodiWorkAgent.Choice("meeting", "회의 기록 시작"));
    assertThat(cards).allSatisfy(card -> assertThat(card.summary()).doesNotContain("/", "http"));
  }

  @Test
  void givenNoScreens_whenMakingCards_thenCardsAreUnchanged() {
    // given
    List<CodiWorkAgent.Card> before = List.of();

    // when / then
    assertThat(CodiScreens.withScreenCards(before, List.of())).isSameAs(before);
  }

  @Test
  void givenSharedSystemPrompt_whenReading_thenScreenRuleIsInTheCachedBlock() {
    // given / when / then
    assertThat(CodiMessages.system(CodiMessages.CLAUDE, false)).contains(CodiScreens.INSTRUCTION);
    for (var screen : Screen.values()) assertThat(CodiScreens.INSTRUCTION).contains(screen.key + "(");
  }
}
