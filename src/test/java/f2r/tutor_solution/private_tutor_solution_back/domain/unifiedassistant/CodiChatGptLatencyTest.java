package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.sun.net.httpserver.HttpServer;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 코디 응답 빠르게(2026-12-14): 생각 중 표시·캐시 열쇠·지난 도구 목록 재사용. */
class CodiChatGptLatencyTest {
  @TempDir Path directory;
  final JsonMapper json = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(Instant.parse("2026-12-14T09:25:00Z"), ZoneOffset.UTC);

  record Reply(int status, String body) {}

  static Reply events(String... events) {
    var body = new StringBuilder();
    for (String event : events) body.append("data: ").append(event).append("\n\n");
    return new Reply(200, body.toString());
  }

  static final String COMPLETED = "{\"type\":\"response.completed\",\"response\":{\"model\":\"fixture-model\","
      + "\"usage\":{\"input_tokens\":10,\"output_tokens\":2,\"input_tokens_details\":{\"cached_tokens\":0}},"
      + "\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"확인했습니다.\"}]}]}}";

  static final String LISTED = "{\"type\":\"mcp_list_tools\",\"id\":\"mcpl_1\",\"server_label\":\"f2r\","
      + "\"tools\":[{\"name\":\"f2r_student_search\",\"input_schema\":{\"type\":\"object\"}}]}";

  static final String COMPLETED_WITH_LIST = "{\"type\":\"response.completed\",\"response\":{\"model\":\"fixture-model\","
      + "\"usage\":{\"input_tokens\":10,\"output_tokens\":2,\"input_tokens_details\":{\"cached_tokens\":0}},"
      + "\"output\":[" + LISTED + ",{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"확인했습니다.\"}]}]}}";

  private HttpServer serve(List<Reply> replies, List<JsonNode> requests) throws Exception {
    var queue = new ConcurrentLinkedDeque<>(replies);
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      requests.add(json.readTree(exchange.getRequestBody()));
      var reply = queue.size() > 1 ? queue.pollFirst() : queue.peekFirst();
      exchange.getResponseHeaders().set("Content-Type",
          reply.status() == 200 ? "text/event-stream" : "application/json");
      var out = reply.body().getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(reply.status(), out.length);
      try (var stream = exchange.getResponseBody()) { stream.write(out); }
    });
    server.start();
    return server;
  }

  private CodiChatGpt provider(HttpServer server) throws Exception {
    var keyFile = Files.writeString(directory.resolve("fixture"), "sk-fixture");
    return new CodiChatGpt("fixture-model", keyFile.toString(), clock, json, HttpClient.newHttpClient(),
        URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses"));
  }

  private static CodiAgentMcp.Turn turn(List<String> allowed) {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.test/mcp");
    when(turn.bearer()).thenReturn("fixture-turn");
    when(turn.visibleTools()).thenReturn(Map.of(CodiAgentMcp.F2R_SERVER, allowed));
    return turn;
  }

  @Test
  void givenReasoningSummaryStream_whenAnswer_thenThinkingHeadlineIsProgressNotAnswerText() throws Exception {
    // given: 답 전에 생각 요약 조각이 오고, 그 뒤 답 글이 온다
    var requests = new CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(events(
        "{\"type\":\"response.output_item.added\",\"item\":{\"type\":\"reasoning\",\"id\":\"rs_1\"}}",
        "{\"type\":\"response.reasoning_summary_part.added\"}",
        "{\"type\":\"response.reasoning_summary_text.delta\",\"delta\":\"**출결 기록 \"}",
        "{\"type\":\"response.reasoning_summary_text.delta\",\"delta\":\"확인**\\n\\n학생을 찾는다.\"}",
        "{\"type\":\"response.output_item.done\",\"item\":{\"type\":\"reasoning\",\"id\":\"rs_1\"}}",
        "{\"type\":\"response.output_item.added\",\"item\":{\"type\":\"message\",\"id\":\"msg_1\"}}",
        "{\"type\":\"response.output_text.delta\",\"delta\":\"확인했습니다.\"}",
        COMPLETED)), requests);
    var text = new StringBuilder();
    var shown = new ArrayList<CodiToolActivity.Step>();
    var activity = new CodiToolActivity(text::append, shown::add);
    try {
      // when
      var reply = provider(server).answer(List.of(), "민수 출석", null, null, activity, CodiBrain.Tier.WORK);
      // then: 생각 요약은 「생각 중」 진행 줄로만 보이고 답 글에는 섞이지 않는다
      assertThat(reply.text()).isEqualTo("확인했습니다.");
      assertThat(text.toString()).isEqualTo("확인했습니다.");
      assertThat(shown).extracting(CodiToolActivity.Step::label).containsOnly(CodiToolActivity.THINKING_LABEL);
      assertThat(shown).extracting(CodiToolActivity.Step::summary).contains("", "출결 기록 확인");
      assertThat(shown.getLast().status()).isEqualTo("done");
      assertThat(shown.getLast().summary()).isEqualTo(CodiToolActivity.THINKING_DONE);
      // 생각 요약 글은 대화 기록(steps)에 남지 않는다
      assertThat(activity.steps()).isEmpty();
      // 생각 정도(effort)는 보내지 않고 요약만 켠다
      var reasoning = requests.getFirst().path("reasoning");
      assertThat(reasoning.path("summary").asText()).isEqualTo("auto");
      assertThat(reasoning.has("effort")).isFalse();
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenToolImportAndWebSearch_whenStreamed_thenEachShowsProgressLine() throws Exception {
    // given
    var server = serve(List.of(events(
        "{\"type\":\"response.output_item.added\",\"item\":{\"type\":\"mcp_list_tools\",\"id\":\"mcpl_1\",\"server_label\":\"f2r\"}}",
        "{\"type\":\"response.output_item.done\",\"item\":" + LISTED + "}",
        "{\"type\":\"response.output_item.added\",\"item\":{\"type\":\"web_search_call\",\"id\":\"ws_1\"}}",
        "{\"type\":\"response.output_item.done\",\"item\":{\"type\":\"web_search_call\",\"id\":\"ws_1\"}}",
        COMPLETED)), new CopyOnWriteArrayList<>());
    var shown = new ArrayList<CodiToolActivity.Step>();
    var activity = new CodiToolActivity(ignored -> {}, shown::add);
    try {
      // when
      provider(server).answer(List.of(), "오늘 날씨", null, turn(List.of("f2r_student_search")), activity,
          CodiBrain.Tier.WORK);
      // then
      assertThat(shown).extracting(CodiToolActivity.Step::label)
          .containsExactly(CodiToolActivity.TOOLS_LABEL, CodiToolActivity.TOOLS_LABEL,
              CodiToolActivity.WEB_LABEL, CodiToolActivity.WEB_LABEL);
      assertThat(shown.get(1).status()).isEqualTo("done");
      assertThat(shown.get(3).summary()).isEqualTo(CodiToolActivity.WEB_DONE);
      // 도구 준비 줄은 화면에만, 웹 검색은 했던 일 기록에 남는다
      assertThat(activity.steps()).extracting(CodiToolActivity.Step::label).containsExactly(CodiToolActivity.WEB_LABEL);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenRoom_whenAnswer_thenRequestCarriesStablePromptCacheKeyWithoutRawRoomId() throws Exception {
    // given
    var requests = new CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(events(COMPLETED)), requests);
    try {
      var provider = provider(server);
      // when: 같은 방에서 두 번, 다른 방에서 한 번
      CodiChatGpt.inRoom("room-a", () -> provider.answer(List.of(), "안녕", null, null,
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.LIGHT));
      CodiChatGpt.inRoom("room-a", () -> provider.answer(List.of(), "또 안녕", null, null,
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.LIGHT));
      CodiChatGpt.inRoom("room-b", () -> provider.answer(List.of(), "안녕", null, null,
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.LIGHT));
      // then
      String first = requests.get(0).path("prompt_cache_key").asText();
      assertThat(first).isNotBlank().isEqualTo(CodiChatGpt.cacheKey("room-a")).doesNotContain("room-a");
      assertThat(requests.get(1).path("prompt_cache_key").asText()).isEqualTo(first);
      assertThat(requests.get(2).path("prompt_cache_key").asText()).isNotEqualTo(first);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenToolsListedLastTurn_whenNextTurnInSameRoom_thenListIsPrependedAndDroppedWhenAllowedToolsChange()
      throws Exception {
    // given: 첫 턴 응답에 도구 목록(mcp_list_tools)이 온다
    var requests = new CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(events(COMPLETED_WITH_LIST)), requests);
    var allowed = List.of("f2r_student_search");
    try {
      var provider = provider(server);
      CodiChatGpt.inRoom("room-a", () -> provider.answer(List.of(), "민수 찾아 줘", null, turn(allowed),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK));
      // when: 같은 방의 다음 턴(허용 도구 같음), 다른 방의 턴, 허용 도구가 바뀐 턴
      CodiChatGpt.inRoom("room-a", () -> provider.answer(List.of(), "다음", null, turn(allowed),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK));
      CodiChatGpt.inRoom("room-b", () -> provider.answer(List.of(), "다음", null, turn(allowed),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK));
      CodiChatGpt.inRoom("room-a", () -> provider.answer(List.of(), "또", null,
          turn(List.of("f2r_student_search", "f2r_attendance_mark")),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK));
      // then: 첫 턴은 목록 없이, 같은 방 다음 턴은 맨 앞에 지난 목록
      assertThat(requests.get(0).path("input").get(0).path("type").asText()).isNotEqualTo("mcp_list_tools");
      var reused = requests.get(1).path("input").get(0);
      assertThat(reused.path("type").asText()).isEqualTo("mcp_list_tools");
      assertThat(reused.path("server_label").asText()).isEqualTo("f2r");
      assertThat(reused.path("id").asText()).isEqualTo("mcpl_1");
      // 다른 방은 쓰지 않고, 허용 도구가 바뀌면 지난 목록을 버린다
      assertThat(requests.get(2).path("input").get(0).path("type").asText()).isNotEqualTo("mcp_list_tools");
      assertThat(requests.get(3).path("input").get(0).path("type").asText()).isNotEqualTo("mcp_list_tools");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenListCacheIsFull_whenMoreRoomsArrive_thenOldestRoomsAreForgotten() {
    // given
    var cache = new CodiChatGpt.ListedTools();
    var tools = List.<Map<String, Object>>of(Map.of("type", "mcp", "server_label", "f2r", "allowed_tools", List.of("a")));
    // when
    for (int i = 0; i <= CodiChatGpt.ListedTools.ROOMS; i++) cache.keep("room-" + i, Map.of("id", i), "f2r", false, tools);
    cache.keep("failed-room", Map.of("id", "x"), "f2r", true, tools);
    // then
    assertThat(cache.rooms()).isEqualTo(CodiChatGpt.ListedTools.ROOMS);
    assertThat(cache.reuse("room-0", tools)).isEmpty();
    assertThat(cache.reuse("room-" + CodiChatGpt.ListedTools.ROOMS, tools)).hasSize(1);
    assertThat(cache.reuse("failed-room", tools)).isEmpty();
  }

  @Test
  void givenKeyCannotUseReasoningSummary_whenAnswer_thenResendsWithoutSummaryAndKeepsAnswering() throws Exception {
    // given: 생각 요약 칸을 거절하는 400, 다시 보내면 답
    var requests = new CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(
        new Reply(400, "{\"error\":{\"type\":\"invalid_request_error\",\"param\":\"reasoning.summary\","
            + "\"code\":\"unsupported_value\",\"message\":\"not available\"}}"),
        events(COMPLETED)), requests);
    try {
      var provider = provider(server);
      // when
      var reply = provider.answer(List.of(), "안녕", null, null, new CodiToolActivity(ignored -> {}, ignored -> {}),
          CodiBrain.Tier.LIGHT);
      // then
      assertThat(reply.text()).isEqualTo("확인했습니다.");
      assertThat(requests).hasSize(2);
      assertThat(requests.get(0).has("reasoning")).isTrue();
      assertThat(requests.get(1).has("reasoning")).isFalse();
      assertThat(provider.reasoningSummary).isFalse();
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenReusedToolListRejectedWith4xx_whenAnswer_thenResendsOnceWithoutItAndForgetsRoomCache() throws Exception {
    // given: 첫 턴이 도구 목록을 남기고, 다음 턴에 그 목록을 넣은 요청이 400을 받는다
    var requests = new CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(events(COMPLETED_WITH_LIST),
        new Reply(400, "{\"error\":{\"type\":\"invalid_request_error\",\"param\":\"input\",\"message\":\"bad item\"}}"),
        events(COMPLETED)), requests);
    var allowed = List.of("f2r_student_search");
    try {
      var provider = provider(server);
      CodiChatGpt.inRoom("room-a", () -> provider.answer(List.of(), "민수 찾아 줘", null, turn(allowed),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK));
      // when
      var reply = CodiChatGpt.inRoom("room-a", () -> provider.answer(List.of(), "다음", null, turn(allowed),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK));
      // then: 목록을 넣은 요청 → 4xx → 목록 없이 한 번 다시 보내 답한다. 그 방의 지난 목록은 버렸다
      assertThat(reply.text()).isEqualTo("확인했습니다.");
      assertThat(requests).hasSize(3);
      assertThat(requests.get(1).path("input").get(0).path("type").asText()).isEqualTo("mcp_list_tools");
      assertThat(requests.get(2).path("input").get(0).path("type").asText()).isNotEqualTo("mcp_list_tools");
      assertThat(requests.get(2).path("input").size()).isEqualTo(requests.get(1).path("input").size() - 1);
      assertThat(provider.listedTools.reuse("room-a", CodiChatGpt.tools(turn(allowed)))).isEmpty();
    } finally {
      server.stop(0);
    }
  }
}
