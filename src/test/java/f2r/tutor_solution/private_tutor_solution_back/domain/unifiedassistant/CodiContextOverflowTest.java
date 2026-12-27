package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * 「한 번에 읽을 수 있는 분량을 넘었습니다」 실사용 실패(시험지 사진 6장 + Wiki 도구 결과) 회복.
 * 실제 공급자·키 없이 로컬 HTTP 서버가 Claude 응답(스트림·413·400)을 흉내 낸다.
 */
class CodiContextOverflowTest {
  private static final ObjectMapper JSON = new ObjectMapper();
  private final Clock clock = Clock.fixed(Instant.parse("2026-12-11T01:00:00Z"), ZoneOffset.UTC);

  /** 응답 종류: 끝난 답, 이어 가야 하는 답(pause_turn), 요청이 너무 큼(413). */
  enum Kind { END, PAUSE, PAUSE_AFTER_TOOL, TOO_LARGE }

  record Reply(Kind kind, String text) {
    static Reply end(String text) { return new Reply(Kind.END, text); }
    static Reply pause() { return new Reply(Kind.PAUSE, "자료를 읽는 중입니다."); }
    static Reply pauseAfterTool() { return new Reply(Kind.PAUSE_AFTER_TOOL, "화면을 읽었습니다."); }
    static Reply tooLarge() { return new Reply(Kind.TOO_LARGE, ""); }
  }

  /** 받은 요청(JSON)마다 어떤 응답을 줄지 정하는 가짜 Claude 서버. */
  static final class FakeClaude implements AutoCloseable {
    final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    final HttpServer server;

    FakeClaude(Function<JsonNode, Reply> answer) throws IOException {
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext("/v1/messages", exchange -> {
        var body = JSON.readTree(exchange.getRequestBody());
        requests.add(body);
        send(exchange, answer.apply(body));
      });
      server.start();
    }

    CodiMessages messages(Clock clock) {
      return new CodiMessages(AnthropicOkHttpClient.builder().apiKey("synthetic")
          .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build(), "quick", "deep", clock);
    }

    List<JsonNode> readings() {
      return requests.stream().filter(CodiContextOverflowTest::reading).toList();
    }

    List<JsonNode> answers() {
      return requests.stream().filter(r -> !reading(r)).toList();
    }

    @Override public void close() { server.stop(0); }
  }

  static boolean reading(JsonNode request) {
    return request.path("system").toString().contains("사진 읽기 단계");
  }

  static int images(JsonNode request) {
    int count = 0;
    for (var message : request.path("messages"))
      for (var block : message.path("content")) if ("image".equals(block.path("type").asText())) count++;
    return count;
  }

  static String lastUserText(JsonNode request) {
    var messages = request.path("messages");
    for (int i = messages.size() - 1; i >= 0; i--) {
      var message = messages.get(i);
      if (!"user".equals(message.path("role").asText())) continue;
      var content = message.path("content");
      if (content.isTextual()) return content.asText();
      var text = new StringBuilder();
      for (var block : content) text.append(block.path("text").asText());
      return text.toString();
    }
    return "";
  }

  static void send(HttpExchange exchange, Reply reply) throws IOException {
    if (reply.kind() == Kind.TOO_LARGE) {
      byte[] error = """
          {"type":"error","error":{"type":"request_too_large","message":"Request exceeds the maximum allowed number of bytes."}}
          """.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json");
      exchange.sendResponseHeaders(413, error.length);
      try (var out = exchange.getResponseBody()) { out.write(error); }
      return;
    }
    var events = new StringBuilder();
    java.util.function.BiConsumer<String, Object> emit = (name, data) -> {
      try {
        events.append("event: ").append(name).append("\ndata: ")
            .append(data instanceof String s ? s : JSON.writeValueAsString(data)).append("\n\n");
      } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
        throw new IllegalStateException(e);
      }
    };
    emit.accept("message_start", """
        {"type":"message_start","message":{"id":"test","type":"message","role":"assistant","model":"claude-sonnet-5-5","content":[],"stop_reason":null,"usage":{"input_tokens":12,"output_tokens":1}}}""");
    int at = 0;
    if (reply.kind() == Kind.PAUSE_AFTER_TOOL) {  // 넣을 값이 없는 도구: 시작 블록의 빈 값 뒤에 빈 글만 온다.
      emit.accept("content_block_start", Map.of("type", "content_block_start", "index", 0, "content_block",
          Map.of("type", "mcp_tool_use", "id", "mcptoolu_1", "name", "read_page", "server_name", "f2r", "input", Map.of())));
      emit.accept("content_block_delta", Map.of("type", "content_block_delta", "index", 0,
          "delta", Map.of("type", "input_json_delta", "partial_json", "")));
      emit.accept("content_block_stop", Map.of("type", "content_block_stop", "index", 0));
      emit.accept("content_block_start", Map.of("type", "content_block_start", "index", 1, "content_block",
          Map.of("type", "mcp_tool_result", "tool_use_id", "mcptoolu_1", "is_error", false,
              "content", List.of(Map.of("type", "text", "text", "화면 글")))));
      emit.accept("content_block_stop", Map.of("type", "content_block_stop", "index", 1));
      at = 2;
    }
    emit.accept("content_block_start", Map.of("type", "content_block_start", "index", at,
        "content_block", Map.of("type", "text", "text", "")));
    emit.accept("content_block_delta", Map.of("type", "content_block_delta", "index", at,
        "delta", Map.of("type", "text_delta", "text", reply.text())));
    emit.accept("content_block_stop", Map.of("type", "content_block_stop", "index", at));
    emit.accept("message_delta", Map.of("type", "message_delta",
        "delta", Map.of("stop_reason", reply.kind() == Kind.PAUSE || reply.kind() == Kind.PAUSE_AFTER_TOOL ? "pause_turn" : "end_turn"),
        "usage", Map.of("output_tokens", 5)));
    emit.accept("message_stop", Map.of("type", "message_stop"));
    byte[] bytes = events.toString().getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
    exchange.sendResponseHeaders(200, bytes.length);
    try (var out = exchange.getResponseBody()) { out.write(bytes); }
  }

  static CodiAgentMcp.Turn turn() {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-only");
    when(turn.visibleTools()).thenReturn(java.util.Map.of(CodiAgentMcp.F2R_SERVER, java.util.List.of("assistant_room_read"),
        CodiAgentMcp.WIKI_SERVER, java.util.List.of("get_final_context"), CodiAgentMcp.LOCAL_TOOLS, java.util.List.<String>of()));
    return turn;
  }

  static CodiGradingPhotos examPages(int count) {
    var photos = new ArrayList<CodiGradingPhotos.Photo>();
    for (int n = 1; n <= count; n++) photos.add(new CodiGradingPhotos.Photo("사진 " + n, new byte[]{(byte) n, 9}));
    return new CodiGradingPhotos(List.copyOf(photos), "fixture-" + count);
  }

  static String pageIndex(JsonNode reading) {
    var matcher = java.util.regex.Pattern.compile("전체 \\d+장 중 (\\d+)번째").matcher(lastUserText(reading));
    return matcher.find() ? matcher.group(1) : "?";
  }

  @Test
  void givenToolWithoutArgumentsBeforePause_whenContinuing_thenItIsSentBackWithEmptyInput() throws Exception {
    // given: 값이 없는 도구(화면 읽기)를 쓴 뒤 답이 잠깐 멈춘다
    var calls = new AtomicInteger();
    try (var claude = new FakeClaude(request ->
        calls.incrementAndGet() == 1 ? Reply.pauseAfterTool() : Reply.end("인증 단추를 누르세요."))) {
      // when
      var reply = claude.messages(clock).answer(List.of(), "이 화면에서 막혔어요", null, turn());

      // then: input이 빠지면 공급자가 요청을 거절한다
      assertThat(reply.text()).endsWith("인증 단추를 누르세요.");
      var sent = claude.requests.get(1).path("messages").findParents("server_name");
      assertThat(sent).hasSize(1);
      assertThat(sent.getFirst().path("input").isObject()).isTrue();
      assertThat(claude.requests.get(1).toString()).contains("화면 글");
    }
  }

  @Test
  void givenToolResultsOverflowMidTurn_whenAnswering_thenRestartWithSummarizedHistoryAndFinish() throws Exception {
    // given: 첫 요청은 도구를 읽다 멈추고(pause_turn), 이어 보낸 요청은 너무 커서 413, 다시 보낸 턴은 끝까지 답한다.
    var calls = new AtomicInteger();
    try (var claude = new FakeClaude(request -> switch (calls.incrementAndGet()) {
      case 1 -> Reply.pause();
      case 2 -> Reply.tooLarge();
      default -> Reply.end("적중률 분석 결과");
    })) {
      var turn = turn();
      var history = List.of(new CodiMessages.Exchange("비서방 요약해 줘", "아주 긴 요약".repeat(3000)),
          new CodiMessages.Exchange("다른 사진 봐 줘", "사진 설명"));

      // when
      var reply = claude.messages(clock).answer(history, "모의고사와 직보 적중률 분석해 줘", null, turn);

      // then
      assertThat(reply.text()).isEqualTo("적중률 분석 결과");
      assertThat(claude.requests).hasSize(3);
      var retry = claude.requests.get(2);
      assertThat(retry.toString()).contains("이전 대화 요약").doesNotContain("아주 긴 요약".repeat(100));
      assertThat(lastUserText(retry)).contains("모의고사와 직보 적중률 분석해 줘", "필요한 범위만 나눠 읽고");
      assertThat(retry.path("mcp_servers").size()).isEqualTo(2);
      verify(turn).restart();
    }
  }

  @Test
  void givenEarlierTurnsWithPhotos_whenBuildingThisTurn_thenOnlyThisTurnsPhotosAreSent() throws Exception {
    // given: 이전 대화는 글(사진 장수 표시)만, 이번 턴 사진은 2장.
    var history = List.of(new CodiMessages.Exchange(
        CodiAgentConversation.withEarlierAttachments("이 시험지 봐 줘", 4), "네 장 모두 확인했습니다."));
    var messages = new CodiMessages(null, "quick", "deep", clock);

    // when
    var request = JSON.readTree(com.anthropic.core.ObjectMappers.jsonMapper()
        .writeValueAsString(messages.request(history, "비교해 줘", examPages(2), null)._body()));

    // then
    assertThat(images(request)).isEqualTo(2);
    assertThat(request.path("messages").get(0).toString()).contains("사진·첨부 4장 — 지난 턴에 보낸 것",
        "이번 요청에는 그 사진이 들어 있지 않습니다");
  }

  @Test
  void givenEmptyHistoryAndFewPhotosOverflow_whenAnswering_thenReadPhotosOneByOneAndAnswerFromText() throws Exception {
    // given: 이전 대화 없이 사진 3장 + 도구로도 넘친다(첫 답 요청 413). 사진 읽기는 한 장씩 된다.
    var answers = new AtomicInteger();
    try (var claude = new FakeClaude(request -> reading(request)
        ? Reply.end("문항 " + pageIndex(request) + "번 · 객관식 · 지문 출처 교과서 · 정답 ③")
        : answers.incrementAndGet() == 1 ? Reply.tooLarge() : Reply.end("최종 분석"))) {
      var steps = new CopyOnWriteArrayList<CodiToolActivity.Step>();
      var activity = new CodiToolActivity(ignored -> {}, steps::add);

      // when
      var reply = claude.messages(clock).answer(List.of(), "적중률 분석해 줘", examPages(3), null, activity);

      // then
      assertThat(reply.text()).isEqualTo("최종 분석");
      assertThat(claude.readings()).hasSize(3).allSatisfy(r -> assertThat(images(r)).isEqualTo(1));
      var last = claude.answers().getLast();
      assertThat(images(last)).isZero();
      assertThat(lastUserText(last)).contains("[사진 1]", "[사진 3]", "문항 2번 · 객관식");
      assertThat(steps.getLast().summary()).isEqualTo("3장을 모두 읽었습니다.");
    }
  }

  @Test
  void givenSixExamPagesAndOverflowMidAnalysis_whenAnswering_thenReadEachPageThenRecoverToFinalAnswer() throws Exception {
    // given: 사진 6장은 처음부터 한 장씩 읽는다. 분석 중 도구 결과로 넘쳐도(pause → 413) 다시 이어 끝낸다.
    var answers = new AtomicInteger();
    try (var claude = new FakeClaude(request -> {
      if (reading(request)) return Reply.end("문항 " + pageIndex(request) + "번 요약");
      return switch (answers.incrementAndGet()) {
        case 1 -> Reply.pause();
        case 2 -> Reply.tooLarge();
        default -> Reply.end("6장 적중률 분석");
      };
    })) {
      var turn = turn();
      var steps = new CopyOnWriteArrayList<CodiToolActivity.Step>();

      // when
      var reply = claude.messages(clock).answer(List.of(new CodiMessages.Exchange("앞 대화", "앞 답")),
          "디지털 모의고사와 직보 적중률 분석", examPages(6), turn, new CodiToolActivity(ignored -> {}, steps::add));

      // then
      assertThat(reply.text()).isEqualTo("6장 적중률 분석");
      assertThat(claude.readings()).hasSize(6);
      assertThat(claude.answers()).hasSize(3).allSatisfy(r -> assertThat(images(r)).isZero());
      assertThat(lastUserText(claude.answers().getLast())).contains("[사진 6]\n문항 6번 요약", "필요한 범위만 나눠 읽고");
      assertThat(steps).extracting(CodiToolActivity.Step::summary)
          .contains("1장까지 읽었습니다. 남은 사진을 이어서 읽겠습니다.", "6장을 모두 읽었습니다.");
      assertThat(steps.getLast().status()).isEqualTo("done");
    }
  }

  @Test
  void givenTenExamPagesAndOnePageTooLarge_whenAnswering_thenKeepReadingAndFinishWithoutError() throws Exception {
    // given: 사진 10장 중 4번째 쪽 읽기만 413이다. 그 쪽만 「확인 필요」로 두고 끝까지 읽는다.
    try (var claude = new FakeClaude(request -> {
      if (!reading(request)) return Reply.end("10장 분석 완료");
      String page = pageIndex(request);
      return page.equals("4") ? Reply.tooLarge() : Reply.end("문항 " + page + "번 요약");
    })) {
      var steps = new CopyOnWriteArrayList<CodiToolActivity.Step>();

      // when
      var reply = claude.messages(clock).answer(List.of(), "적중률 분석해 줘", examPages(10), turn(),
          new CodiToolActivity(ignored -> {}, steps::add));

      // then
      assertThat(reply.text()).isEqualTo("10장 분석 완료");
      assertThat(claude.readings()).hasSize(10);
      assertThat(lastUserText(claude.answers().getLast()))
          .contains("[사진 4]\n확인 필요", "[사진 10]\n문항 10번 요약");
      assertThat(steps).extracting(CodiToolActivity.Step::summary)
          .contains("3장까지 읽었습니다. 남은 사진을 이어서 읽겠습니다.", "10장을 모두 읽었습니다.");
    }
  }

  @Test
  void givenToolResultsStillOverflowAfterRetries_whenAnswering_thenAnswerWithoutToolsInsteadOfFailing() throws Exception {
    // given: 이전 대화 없이 도구 결과 때문에 계속 넘친다(pause → 413 두 번).
    var answers = new AtomicInteger();
    try (var claude = new FakeClaude(request -> {
      int n = answers.incrementAndGet();
      if (request.path("mcp_servers").size() == 0) return Reply.end("도구 없이 정리한 답");
      return n % 2 == 1 ? Reply.pause() : Reply.tooLarge();
    })) {
      // when
      var reply = claude.messages(clock).answer(List.of(), "직보 전체를 비교해 줘", null, turn());

      // then
      assertThat(reply.text()).isEqualTo("도구 없이 정리한 답");
      var last = claude.requests.getLast();
      assertThat(last.path("mcp_servers").size()).isZero();
      assertThat(lastUserText(last)).contains("범위를 좁혀 다시 말하면");
    }
  }

  @Test
  void givenOnlyOwnTextTooLong_whenAnswering_thenOneClearLine() throws Exception {
    // given: 도구·사진·이전 대화 없이 사용자 글만으로 넘친다.
    try (var claude = new FakeClaude(request -> Reply.tooLarge())) {
      // when / then
      assertThatThrownBy(() -> claude.messages(clock).answer(List.of(), "긴 글", null, null))
          .isInstanceOfSatisfying(CodiMessages.ContextFull.class,
              e -> assertThat(e.getReason()).isEqualTo("자료가 많아 한 번에 처리하지 못했어요. 사진을 몇 장씩 나눠 보내 주세요."));
      assertThat(claude.requests).hasSize(1);
    }
  }

  @Test
  void givenHistory_whenShrinking_thenHalfOrAllFoldIntoOneSummaryAndEmptyIsTheEnd() {
    // given
    var history = List.of(new CodiMessages.Exchange("첫 질문", "첫 답"), new CodiMessages.Exchange("둘째", "둘째 답"),
        new CodiMessages.Exchange("셋째", "셋째 답"));

    // when
    var half = CodiMessages.smaller(history, false);
    var all = CodiMessages.smaller(history, true);

    // then
    assertThat(half).hasSize(2);
    assertThat(half.getFirst().question()).isEqualTo(CodiCompaction.LABEL);
    assertThat(half.getLast().question()).isEqualTo("셋째");
    assertThat(all).singleElement().satisfies(e -> assertThat(e.answer()).contains("첫 질문", "셋째 답"));
    assertThat(CodiMessages.smaller(all, true)).isEmpty();
    assertThat(CodiMessages.smaller(List.of(), true)).isNull();
  }

  @Test
  void givenReadCounts_whenReportingProgress_thenFixedLineUntilDone() {
    // given / when / then
    assertThat(CodiMessages.readProgress(3, 10)).isEqualTo("3장까지 읽었습니다. 남은 사진을 이어서 읽겠습니다.");
    assertThat(CodiMessages.readProgress(10, 10)).isEqualTo("10장을 모두 읽었습니다.");
  }

  @Test
  void givenOnePhoto_whenBuildingReadingRequest_thenCachedInstructionAndOnlyThatPhoto() throws Exception {
    // given
    var messages = new CodiMessages(null, "quick", "deep", clock);

    // when
    var request = JSON.readTree(com.anthropic.core.ObjectMappers.jsonMapper().writeValueAsString(
        messages.photoReading("적중률", examPages(1).items().getFirst(), 1, 6, "deep")._body()));

    // then
    assertThat(images(request)).isEqualTo(1);
    assertThat(request.at("/system/0/cache_control/type").asText()).isEqualTo("ephemeral");
    assertThat(request.path("tools").isMissingNode() || request.path("tools").isEmpty()).isTrue();
    assertThat(lastUserText(request)).contains("전체 6장 중 1번째");
  }

  @Test
  void givenEarlierAttachments_whenWritingHistory_thenNoteSaysWhetherThePhotoIsInThisRequest() {
    // given / when / then: 다시 붙이지 않은 사진은 이번 요청에 없다는 사실과, 그 턴의 답은 실제로 보고 쓴 기록이며 다시 볼 길을 적는다
    assertThat(CodiAgentConversation.withEarlierAttachments("봐 줘", 0)).isEqualTo("봐 줘");
    assertThat(CodiAgentConversation.withEarlierAttachments("봐 줘", 6)).isEqualTo("봐 줘\n(사진·첨부 6장 — 지난 턴에 보낸 것."
        + " 이 턴의 답은 그 첨부를 실제로 보고 쓴 것이므로, 답에 적은 첨부 내용은 본 것에 근거한 기록입니다"
        + "(지금 그림이 없다는 이유만으로 지어낸 것이라 고치지 않습니다). 이번 요청에는 그 사진이 들어 있지 않습니다."
        + " 다시 봐야 하면 recent_attachment_view로 서버에 남은 최근 사진(최대 3장)을 다시 보고, 남은 사진이 없으면 사용자에게 다시 보내 달라고 합니다.)");
    assertThat(CodiAgentConversation.withEarlierAttachments("", 2)).startsWith("(사진·첨부 2장 — 지난 턴에 보낸 것.");
    assertThat(CodiAgentConversation.withEarlierAttachments("봐 줘", 2, 2))
        .isEqualTo("봐 줘\n(사진·첨부 2장 — 지난 턴에 보낸 것. 이 메시지에 그 사진을 다시 붙였습니다.)");
    assertThat(CodiAgentConversation.withEarlierAttachments("봐 줘", 5, 3))
        .contains("그 첨부를 실제로 보고 쓴 것", "그중 마지막 3장은 이 메시지에 다시 붙였고, 나머지 2장은 이번 요청에 들어 있지 않습니다",
            "다시 보려면 사용자가 다시 보내야 합니다");
  }

  @Test
  void givenProgressSteps_whenReported_thenSameLineIsUpdated() {
    // given
    var steps = new ArrayList<CodiToolActivity.Step>();
    var activity = new CodiToolActivity(ignored -> {}, steps::add);

    // when
    activity.progress("photo", "사진 나눠 읽기", "1장까지 읽었습니다.", false);
    activity.progress("photo", "사진 나눠 읽기", "2장을 모두 읽었습니다.", true);

    // then
    assertThat(activity.steps()).singleElement().satisfies(step -> {
      assertThat(step.index()).isEqualTo(1);
      assertThat(step.status()).isEqualTo("done");
      assertThat(step.summary()).isEqualTo("2장을 모두 읽었습니다.");
    });
    assertThat(steps).hasSize(2);
  }
}
