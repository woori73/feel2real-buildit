package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class CodiChatGptTest {
  @TempDir Path directory;
  final JsonMapper json = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(Instant.parse("2026-12-10T09:25:00Z"), ZoneOffset.UTC);

  @Test
  void givenAnAuthorizedRoom_whenChatGptStreams_thenBothConnectorsAndFirstDeltaArriveBeforeCompletion() throws Exception {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.test/mcp");
    when(turn.bearer()).thenReturn("fixture-turn");
    when(turn.visibleTools()).thenReturn(Map.of(CodiAgentMcp.F2R_SERVER, List.of("assistant_room_read"),
        CodiAgentMcp.WIKI_SERVER, List.of("get_final_context"), CodiAgentMcp.LOCAL_TOOLS, List.of()));
    var request = new AtomicReference<JsonNode>();
    var firstDelta = new CountDownLatch(1);
    var streamObserved = new AtomicReference<Boolean>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      request.set(json.readTree(exchange.getRequestBody()));
      exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
      exchange.sendResponseHeaders(200, 0);
      try (var out = exchange.getResponseBody()) {
        out.write(("data: {\"type\":\"response.output_text.delta\",\"delta\":\"자료를\"}\n\n")
            .getBytes(StandardCharsets.UTF_8));
        out.flush();
        try {
          streamObserved.set(firstDelta.await(3, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
        out.write("""
            data: {"type":"response.output_text.delta","delta":" 확인했습니다."}

            data: {"type":"response.completed","response":{"model":"fixture-model","usage":{"input_tokens":100,"input_tokens_details":{"cached_tokens":75},"output_tokens":8},"output":[{"type":"message","content":[{"type":"output_text","text":"자료를 확인했습니다."}]}]}}

            """.getBytes(StandardCharsets.UTF_8));
      }
    });
    server.start();
    try {
      var keyFile = Files.writeString(directory.resolve("fixture"), "sk-fixture");
      var provider = new CodiChatGpt("fixture-model", keyFile.toString(), clock, json, HttpClient.newHttpClient(),
          URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses"));
      var deltas = new ArrayList<String>();
      var activity = new CodiToolActivity(text -> {
        deltas.add(text);
        firstDelta.countDown();
      }, ignored -> {});
      var timing = new CodiTurnTiming();
      CodiTurnTiming.begin(timing);
      CodiMessages.Reply result;
      try {
        result = provider.answer(List.of(), "장부와 범위를 확인해 줘", null, turn, activity, CodiBrain.Tier.WORK);
      } finally {
        CodiTurnTiming.end();
      }
      // 턴 시간 한 줄: 공급자 요청 1번, 첫 응답·토큰 수(글은 없음)
      assertThat(timing.line("done")).contains("requests=1", "input_tokens=100", "cached_tokens=75", "output_tokens=8")
          .doesNotContain("first_byte_ms=-", "자료");
      assertThat(streamObserved.get()).isTrue();
      assertThat(deltas).containsExactly("자료를", " 확인했습니다.");
      assertThat(result.text()).isEqualTo("자료를 확인했습니다.");
      assertThat(result.usage()).isEqualTo(new CodiMessages.Usage(25, 8, 75, 0));

      // 매 분 바뀌는 시각은 고정 지시(캐시 앞부분)가 아니라 사용자 차례 바로 앞 developer 메시지에 있다
      assertThat(request.get().path("instructions").asText()).doesNotContain("18:25", "현재 한국 시간");
      var input = request.get().path("input");
      assertThat(input.get(input.size() - 2).path("role").asText()).isEqualTo("developer");
      assertThat(input.get(input.size() - 2).path("content").asText()).contains("2026-12-10 목요일 18:25");
      assertThat(input.get(input.size() - 1).path("role").asText()).isEqualTo("user");
      // 학원 도구가 붙은 턴은 사실 머리말(원장·승인 카드)만 받는다(2026-12-14 대본 삭제)
      assertThat(request.get().path("instructions").asText()).isEqualTo(CodiMessages.system(CodiMessages.OPENAI, true));
      assertThat(request.get().path("store").asBoolean()).isFalse();
      var tools = request.get().path("tools");
      assertThat(tools.get(0).path("server_url").asText()).isEqualTo("https://example.test/mcp");
      assertThat(tools.get(1).path("server_url").asText()).isEqualTo("https://example.test/mcp/wiki");
      // 두 연결 모두 이번 턴에 보이는 도구(이 연결의 도구 전부)를 허용하고, 그다음 웹 검색·phone_action(찾기 도구 없음)
      assertThat(tools.get(0).path("allowed_tools").toString()).isEqualTo("[\"assistant_room_read\"]");
      assertThat(tools.get(1).path("allowed_tools").toString()).isEqualTo("[\"get_final_context\"]");
      assertThat(tools.get(1).path("authorization").asText()).isEqualTo("fixture-turn");
      assertThat(tools.get(2).path("type").asText()).isEqualTo("web_search");
      assertThat(tools.get(3).path("name").asText()).isEqualTo(CodiPhoneAction.TOOL);
      assertThat(tools.toString()).doesNotContain("f2r_find_tools");
      assertThat(tools).hasSize(4);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenMissingChatGptConfiguration_whenChosen_thenReportMissingConnectionWithoutSwitchingModels() {
    var provider = new CodiChatGpt("", "", clock, json);
    assertThatThrownBy(() -> provider.answer(List.of(), "안녕", null, null,
        new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.LIGHT))
        .isInstanceOfSatisfying(ResponseStatusException.class, e ->
            assertThat(e.getStatusCode().value()).isEqualTo(503));
    assertThat(new CodiWorkAgent.Request(UUID.randomUUID(), null, "안녕", null).brain()).isEqualTo("auto");
  }

  // ---- 분당 한도(rate_limit_exceeded): 기다렸다 다시 묻기 ----

  static final String RATE_LIMIT_MESSAGE = "Rate limit reached for gpt in organization on tokens per min (TPM). "
      + "Please try again in 1.234s. 비밀질문-김하늘";

  /** status·headers·body 한 번의 응답. 다 쓰면 마지막 응답을 되풀이한다. */
  record Reply(int status, java.util.Map<String, String> headers, String body) {}

  static Reply events(String... events) {
    var body = new StringBuilder();
    for (String event : events) body.append("data: ").append(event).append("\n\n");
    return new Reply(200, java.util.Map.of("Content-Type", "text/event-stream"), body.toString());
  }

  static final String TOOL_STARTED = "{\"type\":\"response.output_item.added\",\"item\":{\"type\":\"mcp_call\","
      + "\"server_label\":\"f2r\",\"id\":\"mcp_1\",\"name\":\"f2r_student_search\"}}";
  static final String RATE_LIMITED = "{\"type\":\"response.failed\",\"response\":{\"error\":{\"code\":\"rate_limit_exceeded\","
      + "\"message\":\"" + RATE_LIMIT_MESSAGE + "\"}}}";
  static final String COMPLETED = "{\"type\":\"response.completed\",\"response\":{\"model\":\"fixture-model\","
      + "\"usage\":{\"input_tokens\":10,\"output_tokens\":2,\"input_tokens_details\":{\"cached_tokens\":0}},"
      + "\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"확인했습니다.\"}]}]}}";

  private HttpServer serve(List<Reply> replies, List<JsonNode> requests) throws Exception {
    var queue = new java.util.concurrent.ConcurrentLinkedDeque<>(replies);
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      requests.add(json.readTree(exchange.getRequestBody()));
      var reply = queue.size() > 1 ? queue.pollFirst() : queue.peekFirst();
      reply.headers().forEach((name, value) -> exchange.getResponseHeaders().set(name, value));
      var out = reply.body().getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(reply.status(), out.length);
      try (var stream = exchange.getResponseBody()) { stream.write(out); }
    });
    server.start();
    return server;
  }

  @Test
  void givenTurnRunsDetachedFromScreen_whenProviderIsCreated_thenLongWorkIsNotCutAtOldScreenTimeout() throws Exception {
    // given: 턴은 화면 연결과 떨어져 서버 작업으로 돈다(CodiTurnJobs) — 예전 화면 대기 240초에 맞춘 225초 한계는 긴 일을 자른다
    var server = serve(List.of(events(COMPLETED)), new java.util.concurrent.CopyOnWriteArrayList<>());
    try {
      // when
      var provider = provider(server, new ArrayList<>());
      // then: Claude·ChatGPT가 같은 턴 시간을 쓰고, 4분을 넘는 일도 끝까지 한다
      assertThat(provider.turnBudget).isEqualTo(CodiLimits.TURN_BUDGET);
      assertThat(CodiLimits.TURN_BUDGET).isGreaterThan(java.time.Duration.ofMinutes(4));
    } finally {
      server.stop(0);
    }
  }

  private CodiChatGpt provider(HttpServer server, List<Long> sleeps) throws Exception {
    var keyFile = Files.writeString(directory.resolve("fixture"), "sk-fixture");
    var provider = new CodiChatGpt("fixture-model", keyFile.toString(), clock, json, HttpClient.newHttpClient(),
        URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses"));
    provider.sleeper = sleeps::add;
    return provider;
  }

  private static CodiAgentMcp.Turn academyTurn() {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.test/mcp");
    when(turn.bearer()).thenReturn("fixture-turn");
    return turn;
  }

  @Test
  void givenStreamFailsWithRateLimitOnce_whenAnswer_thenWaitsHintedTimeAndResendsSameInput(CapturedOutput output)
      throws Exception {
    // given: 도구를 부르던 응답이 분당 한도로 실패하고, 다시 물으면 끝난다
    var requests = new java.util.concurrent.CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(events(TOOL_STARTED, RATE_LIMITED), events(COMPLETED)), requests);
    var sleeps = new ArrayList<Long>();
    var steps = new ArrayList<CodiToolActivity.Step>();
    try {
      var provider = provider(server, sleeps);
      // when
      var result = provider.answer(List.of(), "학생 찾아 줘", null, academyTurn(),
          new CodiToolActivity(ignored -> {}, steps::add), CodiBrain.Tier.WORK);
      // then
      assertThat(result.text()).isEqualTo("확인했습니다.");
      assertThat(sleeps).containsExactly(1234L);
      assertThat(requests).hasSize(2);
      assertThat(requests.get(1).path("input")).isEqualTo(requests.get(0).path("input"));
      assertThat(steps).extracting(CodiToolActivity.Step::summary).contains(CodiChatGpt.RATE_LIMIT_NOTE);
      assertThat(steps.getLast().status()).isEqualTo("done");
      assertThat(output.getOut()).contains("retry=rate_limit wait_ms=1234 attempt=1")
          .contains("error_type=rate_limit_exceeded")
          .doesNotContain("Rate limit reached").doesNotContain("김하늘")
          .doesNotContain("code=openai_incomplete_response");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenHttpRateLimitThreeTimes_whenAnswer_thenFailsWithOriginalFailureAfterTwoRetries() throws Exception {
    // given: 요청 시작에서 429 rate_limit_exceeded 가 계속 온다(retry-after-ms 안내 있음)
    var requests = new java.util.concurrent.CopyOnWriteArrayList<JsonNode>();
    var limited = new Reply(429, java.util.Map.of("Content-Type", "application/json", "retry-after-ms", "1500"),
        "{\"error\":{\"message\":\"" + RATE_LIMIT_MESSAGE + "\",\"code\":\"rate_limit_exceeded\"}}");
    var server = serve(List.of(limited), requests);
    var sleeps = new ArrayList<Long>();
    try {
      var provider = provider(server, sleeps);
      // when / then
      assertThatThrownBy(() -> provider.answer(List.of(), "학생 찾아 줘", null, academyTurn(),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK))
          .isInstanceOfSatisfying(CodiMessages.ModelFailure.class,
              failure -> assertThat(failure.code).startsWith("openai_provider_http_429"));
      assertThat(sleeps).containsExactly(1500L, 1500L);
      assertThat(requests).hasSize(3);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenInsufficientQuota_whenAnswer_thenShortQuotaNoticeWithoutRetry() throws Exception {
    // given: 사용 한도 소진은 기다려도 풀리지 않는다
    var requests = new java.util.concurrent.CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(new Reply(429, java.util.Map.of("Content-Type", "application/json"),
        "{\"error\":{\"message\":\"You exceeded your current quota\",\"code\":\"insufficient_quota\"}}")), requests);
    var sleeps = new ArrayList<Long>();
    try {
      var provider = provider(server, sleeps);
      // when / then
      assertThatThrownBy(() -> provider.answer(List.of(), "학생 찾아 줘", null, academyTurn(),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK))
          .isInstanceOfSatisfying(ResponseStatusException.class,
              e -> assertThat(e.getReason()).isEqualTo(CodiQuota.MESSAGE));
      assertThat(sleeps).isEmpty();
      assertThat(requests).hasSize(1);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenNotEnoughTimeLeft_whenRateLimited_thenFailsWithoutRetry() throws Exception {
    // given: 기다린 뒤 60초가 남지 않는다(턴 65초, 기본 대기 10초)
    var requests = new java.util.concurrent.CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(events("{\"type\":\"response.failed\",\"response\":{\"error\":"
        + "{\"code\":\"rate_limit_exceeded\"}}}"), events(COMPLETED)), requests);
    var sleeps = new ArrayList<Long>();
    try {
      var provider = provider(server, sleeps);
      provider.turnBudget = java.time.Duration.ofSeconds(65);
      // when / then
      assertThatThrownBy(() -> provider.answer(List.of(), "학생 찾아 줘", null, academyTurn(),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK))
          .isInstanceOfSatisfying(CodiMessages.ModelFailure.class,
              failure -> assertThat(failure.code).isEqualTo("openai_incomplete_response"));
      assertThat(sleeps).isEmpty();
      assertThat(requests).hasSize(1);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenPrepaidCreditGone_whenStreamFails_thenReportsExhaustionOnce() throws Exception {
    // given: 선불 잔액이 떨어지면 200으로 시작한 스트림 안에 실패 이벤트가 온다(2026-12-26 실사용)
    var requests = new java.util.concurrent.CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(events("{\"type\":\"response.failed\",\"response\":{\"error\":"
        + "{\"code\":\"credit_balance_exhausted\"}}}")), requests);
    try {
      var provider = provider(server, new ArrayList<Long>());
      // when / then
      assertThatThrownBy(() -> provider.answer(List.of(), "안녕", null, academyTurn(),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK))
          .hasMessageContaining(CodiQuota.MESSAGE);
      assertThat(requests).hasSize(1);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenAnswerTextAlreadyStreamed_whenRateLimited_thenFailsWithoutRetry() throws Exception {
    // given: 답 글 일부가 이미 화면에 나갔다(되돌릴 수 없다)
    var requests = new java.util.concurrent.CopyOnWriteArrayList<JsonNode>();
    var server = serve(List.of(events("{\"type\":\"response.output_text.delta\",\"delta\":\"찾아보니\"}", RATE_LIMITED),
        events(COMPLETED)), requests);
    var sleeps = new ArrayList<Long>();
    try {
      var provider = provider(server, sleeps);
      // when / then
      assertThatThrownBy(() -> provider.answer(List.of(), "학생 찾아 줘", null, academyTurn(),
          new CodiToolActivity(ignored -> {}, ignored -> {}), CodiBrain.Tier.WORK))
          .isInstanceOf(CodiMessages.ModelFailure.class);
      assertThat(sleeps).isEmpty();
      assertThat(requests).hasSize(1);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenWaitHints_whenRateLimitWaitIsComputed_thenHeaderThenMessageThenDefaultWithinCap() {
    // given / when / then
    assertThat(CodiChatGpt.rateLimitWaitMs("1500", "9", RATE_LIMIT_MESSAGE)).isEqualTo(1500);
    assertThat(CodiChatGpt.rateLimitWaitMs(null, "2", RATE_LIMIT_MESSAGE)).isEqualTo(2000);
    assertThat(CodiChatGpt.rateLimitWaitMs(null, "Wed, 21 Oct 2026 07:28:00 GMT", RATE_LIMIT_MESSAGE)).isEqualTo(1234);
    assertThat(CodiChatGpt.rateLimitWaitMs(null, null, "Please try again in 20ms.")).isEqualTo(20);
    assertThat(CodiChatGpt.rateLimitWaitMs(null, null, "Rate limit reached.")).isEqualTo(10_000);
    assertThat(CodiChatGpt.rateLimitWaitMs(null, null, null)).isEqualTo(10_000);
    assertThat(CodiChatGpt.rateLimitWaitMs(null, "120", null)).isEqualTo(30_000);
  }

  @Test
  void givenRetryState_whenRetryAllowedIsAsked_thenOnlyFirstTwoUnstreamedWithEnoughTime() {
    // given / when / then
    assertThat(CodiChatGpt.retryAllowed(0, false, 200_000, 10_000)).isTrue();
    assertThat(CodiChatGpt.retryAllowed(1, false, 70_000, 10_000)).isTrue();
    assertThat(CodiChatGpt.retryAllowed(2, false, 200_000, 10_000)).isFalse();
    assertThat(CodiChatGpt.retryAllowed(0, true, 200_000, 10_000)).isFalse();
    assertThat(CodiChatGpt.retryAllowed(0, false, 69_999, 10_000)).isFalse();
  }

  @Test
  void givenStreamItemTypes_whenCheckingWebRead_thenOnlyWebSearchCounts() {
    // given / when / then
    org.assertj.core.api.Assertions.assertThat(CodiChatGpt.readsWeb("web_search_call")).isTrue();
    org.assertj.core.api.Assertions.assertThat(CodiChatGpt.readsWeb("mcp_call")).isFalse();
    org.assertj.core.api.Assertions.assertThat(CodiChatGpt.readsWeb(null)).isFalse();
  }
}
