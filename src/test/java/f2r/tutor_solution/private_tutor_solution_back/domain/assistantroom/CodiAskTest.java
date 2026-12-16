package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class CodiAskTest {
  final AssistantCatalog catalog = new AssistantCatalog();
  static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 13, 5, 0);

  AssistantCatalog.Entry entry(String id) {
    return catalog.find(id).orElseThrow();
  }

  static AssistantRoomPost post(long id, String kind, String label, String client, String body, Long replyTo) {
    var post = AssistantRoomPost.of(1L, label, AssistantRoomPost.AuthorKind.valueOf(kind), client, body, replyTo,
        "00000000-0000-0000-0000-00000000000" + (id % 10), null, T0.plusSeconds(id));
    ReflectionTestUtils.setField(post, "id", id);
    return post;
  }

  static CodiAskAnswer answer(String id, String name, CodiAskAnswer.Route route) {
    var answer = CodiAskAnswer.of(1L, id, name, route, null);
    ReflectionTestUtils.setField(answer, "id", (long) id.hashCode());
    return answer;
  }

  @Test
  void givenOwnersOneLineRequest_whenMakingRoomPost_thenWordsKeptAndNoLengthAdded() {
    // given: 원장 말 「한 줄」(2026-12-15 실사용: 방 글이 「3~5문장으로」로 바뀌었던 것)
    String question = "학원 겨울방학 특강 홍보 문구 한 줄";

    // when
    String post = CodiAsk.questionPost("ab12cd", question);

    // then
    assertThat(post).contains("\n" + question + "\n").contains("#질문-ab12cd").doesNotContain("문장으로");
  }

  @Test
  void givenShortQuestion_whenMakingMcpInstruction_thenOneLineWithQuestionMarkAndPostTool() {
    // given
    var claude = entry("claude");

    // when
    String text = CodiAsk.instruction(claude, 12, "ab12cd", "환율 오르면\n학원비 영향?", null);

    // then
    assertThat(text).doesNotContain("\n").contains("#질문-ab12cd").contains("환율 오르면 학원비 영향?")
        .doesNotContain("3~5문장").contains("assistant_room_post").contains("roomId 12");
    assertThat(text.length()).isLessThanOrEqualTo(CodiAsk.INSTRUCTION_LIMIT);
  }

  @Test
  void givenLongQuestion_whenMakingInstruction_thenOnlyQuestionNumberAndReadTool() {
    // given
    String question = "가".repeat(900);

    // when
    String text = CodiAsk.instruction(entry("chatgpt"), 12, "ab12cd", question, null);

    // then
    assertThat(text).doesNotContain("가가가").contains("assistant_room_read").contains("#질문-ab12cd");
  }

  @Test
  void givenLinkAssistant_whenPreviewing_thenLinkPlaceholderAndRoomLabel() {
    // given / when
    String text = CodiAsk.preview(entry("gemini"), 12, "ab12cd", "질문");

    // then
    assertThat(text).startsWith("(비서방 링크)").contains("「제미나이」").doesNotContain("assistant_room_post");
  }

  @Test
  void givenSelfDeclaredLabel_whenMatching_thenOnlyServerClientNameDecides() {
    // given: 글쓴이가 「Claude」라고 밝혔지만 서버가 읽은 연결 이름은 ChatGPT
    var post = post(5, "AI_CONNECTOR", "Claude", "ChatGPT", "답", null);

    // when / then
    assertThat(CodiAsk.from(entry("claude"), post)).isFalse();
    assertThat(CodiAsk.from(entry("chatgpt"), post)).isTrue();
    assertThat(CodiAsk.from(entry("claude"), post(6, "AI_CONNECTOR", "Claude", null, "답", null))).isFalse();
    assertThat(CodiAsk.from(entry("gemini"), post(7, "AI_LINK", "제미나이", null, "답", null))).isTrue();
    assertThat(CodiAsk.from(entry("perplexity"), post(8, "RELAYED", "퍼플렉시티 · 코디 전달", null, "답", null))).isTrue();
    assertThat(CodiAsk.from(entry("claude"), post(9, "CODI", "코디", null, "답", null))).isFalse();
  }

  @Test
  void givenSeveralPosts_whenPickingAnswer_thenMarkedReplyBeatsEarlierChatter() {
    // given
    var posts = List.of(post(3, "AI_CONNECTOR", "Claude", "claude-ai", "질문 전 글", null),
        post(11, "AI_CONNECTOR", "Claude", "claude-ai", "안녕하세요", null),
        post(12, "AI_CONNECTOR", "Claude", "claude-ai", "#질문-ab12cd 답입니다", null));

    // when
    var picked = CodiAsk.answerOf(entry("claude"), posts, 10, "ab12cd");

    // then
    assertThat(picked).map(AssistantRoomPost::getId).contains(12L);
    assertThat(CodiAsk.answerOf(entry("claude"), posts.subList(0, 2), 10, "zzzzzz")).map(AssistantRoomPost::getId).contains(11L);
  }

  @Test
  void givenAnswersArrivingOutOfCatalogOrder_whenOrdering_thenFirstArrivalOnTop() {
    // given: 목록 순서는 Claude → ChatGPT → Perplexity, 도착은 Perplexity → Claude, ChatGPT는 아직
    var claude = answer("claude", "Claude", CodiAskAnswer.Route.HELPER);
    var chatgpt = answer("chatgpt", "ChatGPT", CodiAskAnswer.Route.HELPER);
    var perplexity = answer("perplexity", "Perplexity", CodiAskAnswer.Route.HELPER);
    perplexity.arrived(20, T0.plusSeconds(9), 100, T0);
    claude.arrived(21, T0.plusSeconds(14), 300, T0);

    // when
    var order = CodiAsk.arrivalOrder(List.of(claude, chatgpt, perplexity));

    // then
    assertThat(order).extracting(CodiAskAnswer::getAssistantId).containsExactly("perplexity", "claude");
    assertThat(order).extracting(CodiAskAnswer::getAnswerSeconds).containsExactly(9, 14);
    assertThat(CodiAsk.statusLine(List.of(claude, chatgpt, perplexity))).isEqualTo("2곳 답 도착, ChatGPT 기다리는 중");
  }

  @Test
  void givenUnsentHandoff_whenCheckingAllAnswered_thenNotCountedAsWaiting() {
    // given
    var claude = answer("claude", "Claude", CodiAskAnswer.Route.HELPER);
    var gemini = answer("gemini", "Gemini", CodiAskAnswer.Route.HANDOFF);
    claude.arrived(20, T0.plusSeconds(5), 10, T0);

    // when / then
    assertThat(CodiAsk.allAnswered(List.of(claude, gemini))).isTrue();
    assertThat(CodiAsk.waiting(List.of(claude, gemini))).isEmpty();
  }

  @Test
  void givenStreamingText_whenShowing_thenDataLineAndPartialMarkerHidden() {
    // given / when / then
    assertThat(CodiAsk.visible("결론: 좋아요.\n<<<DA")).isEqualTo("결론: 좋아요.\n");
    assertThat(CodiAsk.visible("결론: 좋아요.\n<<<DATA>>>\n{}")).isEqualTo("결론: 좋아요.");
    assertThat(CodiAsk.visible("결론")).isEqualTo("결론");
  }

  @Test
  void givenModelOutputWithData_whenParsing_thenTextCategoryAndAdoption() {
    // given
    String raw = "결론: A가 낫다.\n근거: Claude: …\n<<<DATA>>>\n"
        + "{\"category\":\"research\",\"assistants\":[{\"id\":\"claude\",\"use\":\"채택\",\"why\":\"근거가 분명\"},"
        + "{\"id\":\"chatgpt\",\"use\":\"일부\",\"why\":\"숫자만\"},{\"id\":\"x\",\"use\":\"모름\"}]}";

    // when
    var parsed = CodiAsk.parse(raw);

    // then
    assertThat(parsed.text()).isEqualTo("결론: A가 낫다.\n근거: Claude: …");
    assertThat(parsed.category()).isEqualTo(CodiAsk.Category.RESEARCH);
    assertThat(parsed.adoption()).containsOnlyKeys("claude", "chatgpt");
    assertThat(parsed.adoption().get("chatgpt").use()).isEqualTo(CodiAskAnswer.Adoption.PARTIAL);
  }

  @Test
  void givenBrokenData_whenParsing_thenTextKeptAndOtherCategory() {
    // given / when
    var parsed = CodiAsk.parse("결론: 좋아요.\n<<<DATA>>>\n{깨짐");

    // then
    assertThat(parsed.text()).isEqualTo("결론: 좋아요.");
    assertThat(parsed.category()).isEqualTo(CodiAsk.Category.OTHER);
    assertThat(parsed.adoption()).isEmpty();
    assertThat(CodiAsk.Category.of("TECH")).isEqualTo(CodiAsk.Category.TECH);
  }

  record Row(String getAssistantId, String getAssistantName, String getCategory, String getState, Integer getAnswerSeconds,
      String getAdoption, String getRating, Integer getAsked) implements CodiAskAnswerRepository.StatRow {}

  @Test
  void givenStatRows_whenAggregating_thenRatesMedianAndCategoryFilter() {
    // given
    var rows = List.of(new Row("claude", "Claude", "research", "ANSWERED", 10, "ADOPTED", "UP", 1),
        new Row("claude", "Claude", "research", "ANSWERED", 30, "PARTIAL", null, 1),
        new Row("claude", "Claude", "writing", "TIMEOUT", null, null, null, 1),
        new Row("claude", "Claude", "research", "ANSWERED", 20, "NOT_USED", "DOWN", 1));

    // when
    var all = CodiAsk.stats(rows, null).getFirst();
    var research = CodiAsk.stats(rows, "research").getFirst();

    // then
    assertThat(all.asked()).isEqualTo(4);
    assertThat(all.answered()).isEqualTo(3);
    assertThat(all.answerRate()).isEqualTo(0.75);
    assertThat(all.medianSeconds()).isEqualTo(20);
    assertThat(all.adoptedRate()).isEqualTo(0.667);
    assertThat(all.upRate()).isEqualTo(0.5);
    assertThat(research.asked()).isEqualTo(3);
    assertThat(research.answerRate()).isEqualTo(1.0);
  }

  @Test
  void givenAdoptionsPerCategory_whenBestFor_thenHighestAdoptedRateWinsAndThinSamplesSkipped() {
    // given: 정보 찾기는 퍼플렉시티 2/2 채택 · Claude 1/2, 글쓰기는 Claude 1번 판정뿐(표본 적음)
    var rows = List.of(new Row("perplexity", "Perplexity", "research", "ANSWERED", 15, "ADOPTED", null, 1),
        new Row("perplexity", "Perplexity", "research", "ANSWERED", 25, "PARTIAL", null, 1),
        new Row("claude", "Claude", "research", "ANSWERED", 40, "ADOPTED", null, 1),
        new Row("claude", "Claude", "research", "ANSWERED", 50, "NOT_USED", null, 1),
        new Row("claude", "Claude", "writing", "ANSWERED", 30, "ADOPTED", null, 1));

    // when
    var best = CodiAsk.bestFor(rows);

    // then
    assertThat(best).containsEntry("정보 찾기", "perplexity").doesNotContainKey("글쓰기·번역");
  }

  @Test
  void givenNoAdoptionInCategory_whenBestFor_thenCategoryLeftEmpty() {
    // given: 판정은 충분하지만 채택이 한 번도 없음
    var rows = List.of(new Row("grok", "Grok", "life", "ANSWERED", 10, "NOT_USED", null, 1),
        new Row("grok", "Grok", "life", "ANSWERED", 12, "NOT_USED", null, 1));

    // when / then
    assertThat(CodiAsk.bestFor(rows)).isEmpty();
  }

  @Test
  void givenStatRows_whenTrackRecords_thenRatesBestForAndThinSampleNote() {
    // given
    var rows = List.of(new Row("pickle", "피클", "life", "ANSWERED", 60, "ADOPTED", null, 1),
        new Row("pickle", "피클", "life", "ANSWERED", 80, "ADOPTED", null, 1),
        new Row("muse", "Meta Muse", "research", "ANSWERED", 20, "PARTIAL", null, 1),
        new Row("muse", "Meta Muse", "research", "TIMEOUT", null, null, null, 1));

    // when
    var records = CodiAsk.trackRecords(rows);

    // then
    var pickle = records.get("pickle");
    assertThat(pickle).containsEntry("asked", 2).containsEntry("answerRate", 1.0).containsEntry("medianSeconds", 70)
        .containsEntry("adoptedRate", 1.0).containsEntry("bestFor", List.of("생활·건강"));
    var muse = records.get("muse");
    assertThat(muse).containsEntry("asked", 2).containsEntry("answerRate", 0.5).containsEntry("note", "표본 적음")
        .doesNotContainKeys("adoptedRate", "bestFor");
  }

  @Test
  void givenNoRows_whenTrackRecords_thenEmpty() {
    // given / when / then
    assertThat(CodiAsk.trackRecords(List.of())).isEmpty();
  }
}
