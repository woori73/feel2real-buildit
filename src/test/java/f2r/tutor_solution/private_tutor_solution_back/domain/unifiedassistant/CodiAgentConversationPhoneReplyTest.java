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

  @Test
  void givenSavedScraps_whenOwnerAsksForSavedPost_thenScrapSummaryAttachedAfterMemory() {
    // given
    var scraps = org.mockito.Mockito.mock(CodiScraps.class);
    org.mockito.Mockito.when(scraps.recall(7L, 3L, "저장해 둔 글 보여 줘")).thenReturn("\n[코디 스크랩] 요약");
    var recall = new CodiMemories.Recall("저장해 둔 글 보여 줘", java.util.List.of());
    // when
    var joined = CodiAgentConversation.withScraps(scraps, recall, 7L, 3L, "저장해 둔 글 보여 줘");
    // then
    assertThat(joined.prompt()).isEqualTo("저장해 둔 글 보여 줘\n[코디 스크랩] 요약");
    assertThat(joined.memory("저장해 둔 글 보여 줘")).contains("[코디 스크랩]");
  }

  @Test
  void givenNoScrapStoreOrNothingMatched_whenWithScraps_thenRecallUnchanged() {
    // given
    var recall = new CodiMemories.Recall("오늘 일정", java.util.List.of());
    var scraps = org.mockito.Mockito.mock(CodiScraps.class);
    org.mockito.Mockito.when(scraps.recall(7L, 3L, "오늘 일정")).thenReturn("");
    // when / then
    assertThat(CodiAgentConversation.withScraps(null, recall, 7L, 3L, "오늘 일정")).isSameAs(recall);
    assertThat(CodiAgentConversation.withScraps(scraps, recall, 7L, 3L, "오늘 일정")).isSameAs(recall);
  }
}
