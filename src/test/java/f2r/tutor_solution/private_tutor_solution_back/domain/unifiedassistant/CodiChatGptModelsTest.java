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
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** ChatGPT 자리(일반 업무 terra·학원 핵심 업무 sol, 가벼운 첫 단계 없음)와 한도 소진. 모델 응답은 로컬 서버로 흉내 낸다. */
class CodiChatGptModelsTest {
  @TempDir Path directory;
  final JsonMapper json = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(Instant.parse("2026-12-10T09:25:00Z"), ZoneOffset.UTC);
  final List<JsonNode> requests = new CopyOnWriteArrayList<>();
  /** 모델별 스트림 답 글. */
  final Map<String, String> texts = new ConcurrentHashMap<>();
  /** 모델별 오류(상태, 본문). */
  final Map<String, Map.Entry<Integer, String>> errors = new ConcurrentHashMap<>();
  HttpServer server;
  volatile String reply = "{}";

  static final CodiBrain.Route FREE = CodiBrain.route(false, false, false);
  static final CodiBrain.Route ACADEMY = CodiBrain.route(true, false, false);
  static final CodiBrain.Route ATTACHMENTS = CodiBrain.route(false, true, false);

  @BeforeEach
  void start() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      var body = json.readTree(exchange.getRequestBody());
      requests.add(body);
      String model = body.path("model").asText();
      byte[] out;
      int status = 200;
      if (errors.containsKey(model)) {
        status = errors.get(model).getKey();
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        out = errors.get(model).getValue().getBytes(StandardCharsets.UTF_8);
      } else if (body.path("stream").asBoolean()) {
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
        String text = texts.getOrDefault(model, "네");
        out = ("data: {\"type\":\"response.output_text.delta\",\"delta\":" + json.writeValueAsString(text) + "}\n\n"
            + "data: {\"type\":\"response.completed\",\"response\":{\"model\":\"" + model
            + "\",\"usage\":{\"input_tokens\":10,\"output_tokens\":2,\"input_tokens_details\":{\"cached_tokens\":4}},"
            + "\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":"
            + json.writeValueAsString(text) + "}]}]}}\n\n").getBytes(StandardCharsets.UTF_8);
      } else {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        out = reply.getBytes(StandardCharsets.UTF_8);
      }
      exchange.sendResponseHeaders(status, out.length);
      try (var stream = exchange.getResponseBody()) { stream.write(out); }
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private CodiChatGpt provider(String chat, String light, String work) throws Exception {
    var key = Files.writeString(directory.resolve("key"), "sk-fixture");
    return new CodiChatGpt(chat, light, work, key.toString(), clock, json, HttpClient.newHttpClient(),
        URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses"));
  }

  private CodiChatGpt provider() throws Exception {
    return provider("luna", "terra", "sol");
  }

  private static CodiTurns turns(CodiChatGpt provider) {
    return new CodiTurns(new CodiBrain("chatgpt"), provider, mock(CodiMessages.class));
  }

  private static CodiToolActivity quiet() {
    return new CodiToolActivity(ignored -> {}, ignored -> {});
  }

  private List<String> models() {
    return requests.stream().map(r -> r.path("model").asText()).toList();
  }

  private static CodiAgentMcp.Turn academyTools() {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.test/mcp");
    when(turn.bearer()).thenReturn("fixture-turn");
    when(turn.visibleTools()).thenReturn(java.util.Map.of(CodiAgentMcp.F2R_SERVER, java.util.List.of("assistant_room_read"),
        CodiAgentMcp.WIKI_SERVER, java.util.List.of("get_final_context"), CodiAgentMcp.LOCAL_TOOLS, java.util.List.<String>of()));
    return turn;
  }

  @Test
  void givenFreeTurn_whenAnswering_thenTerraAnswersInOneCallWithNoLunaFirst() throws Exception {
    // given: 가벼운 첫 단계(CHAT)는 없다(원장 결정 2026-12-11)
    texts.put("terra", "안녕하세요!");
    var provider = provider();
    // when
    var reply = turns(provider).answer("auto", FREE, List.of(), "안녕", "안녕", null, null, quiet(), false);
    // then
    assertThat(models()).containsExactly("terra");
    assertThat(reply.text()).isEqualTo("안녕하세요!");
    assertThat(reply.usage()).isEqualTo(new CodiMessages.Usage(6, 2, 4, 0));
  }

  @Test
  void givenAcademyOwnerTurn_whenAnswering_thenSolAnswersFirstWithAcademyTools() throws Exception {
    // given
    texts.put("sol", "출결 초안을 만들었어요.");
    var provider = provider();
    // when
    var reply = turns(provider).answer("auto", ACADEMY, List.of(), "민수 출석", "민수 출석", null, academyTools(), quiet(), false);
    // then
    assertThat(models()).containsExactly("sol");
    assertThat(reply.text()).isEqualTo("출결 초안을 만들었어요.");
    assertThat(requests.getFirst().path("tools").get(0).path("server_url").asText()).isEqualTo("https://example.test/mcp");
  }

  @Test
  void givenAttachments_whenAnswering_thenSolAnswersDirectlyWithoutLuna() throws Exception {
    // given
    var provider = provider();
    // when
    var reply = turns(provider).answer("auto", ATTACHMENTS, List.of(), "채점해 줘", "채점해 줘", null, null, quiet(), false);
    // then
    assertThat(models()).containsExactly("sol");
    assertThat(reply.model()).isEqualTo("sol");
  }

  @Test
  void givenProjectAccessDenied_whenClassifying_thenOnlyModelAccess4xxFallsBack() {
    // given / when / then
    assertThat(CodiQuota.modelUnavailable("openai_provider_http_403_model_access")).isTrue();
    assertThat(CodiQuota.modelUnavailable("openai_provider_http_404")).isTrue();
    assertThat(CodiQuota.modelUnavailable("openai_provider_http_429_tokens")).isFalse();
    assertThat(CodiQuota.modelUnavailable("openai_provider_http_500")).isFalse();
  }

  @Test
  void givenQuotaExhausted_whenTerraIsCalled_thenNoRetryAndClaudeAnswers() throws Exception {
    // given
    errors.put("terra", Map.entry(429, "{\"error\":{\"message\":\"You exceeded your current quota.\","
        + "\"type\":\"insufficient_quota\",\"code\":\"insufficient_quota\"}}"));
    var provider = provider();
    var claude = mock(CodiMessages.class);
    var continued = new CodiMessages.Reply("안녕하세요.", "claude-light", new CodiMessages.Usage(1, 1, 0, 0));
    org.mockito.Mockito.when(claude.answer(org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.anyString(),
        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
        org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyBoolean(),
        org.mockito.ArgumentMatchers.anyString())).thenReturn(continued);
    // when
    var done = new CodiTurns(new CodiBrain("chatgpt"), provider, claude)
        .answer("auto", FREE, List.of(), "안녕", "안녕", null, null, quiet(), false);
    // then
    assertThat(done).isEqualTo(continued);
    assertThat(models()).containsExactly("terra");
  }

  @Test
  void givenBillingHardLimit_whenBackgroundSummaryRuns_thenSameShortNotice() throws Exception {
    // given
    errors.put("terra", Map.entry(429, "{\"error\":{\"code\":\"billing_hard_limit_reached\"}}"));
    var provider = provider();
    // when / then
    assertThatThrownBy(() -> provider.summarize("지시", "대화"))
        .isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getReason()).isEqualTo(CodiQuota.MESSAGE));
    assertThat(models()).containsExactly("terra");
  }

  @Test
  void givenPlainRateLimit_whenTerraIsCalled_thenRetriesTwiceThenNormalModelFailureAndNoFallback() throws Exception {
    // given: 분당 한도는 같은 모델로 두 번까지 기다렸다 다시 묻고, 다른 모델로 넘기지 않는다
    errors.put("terra", Map.entry(429, "{\"error\":{\"message\":\"Rate limit reached for requests\","
        + "\"code\":\"rate_limit_exceeded\"}}"));
    var provider = provider();
    var sleeps = new java.util.ArrayList<Long>();
    provider.sleeper = sleeps::add;
    // when / then
    assertThatThrownBy(() -> turns(provider).answer("auto", FREE, List.of(), "안녕", "안녕", null, null, quiet(), false))
        .isInstanceOfSatisfying(CodiMessages.ModelFailure.class,
            failure -> assertThat(failure.code).startsWith("openai_provider_http_429"));
    assertThat(models()).containsExactly("terra", "terra", "terra");
    assertThat(sleeps).containsExactly(10_000L, 10_000L);
  }

  @Test
  void givenLegacySingleModel_whenFreeTurn_thenOnlyTheLegacyModelIsCalled() throws Exception {
    // given
    var provider = provider("legacy", "legacy", "legacy");
    // when
    turns(provider).answer("auto", FREE, List.of(), "안녕", "안녕", null, null, quiet(), false);
    // then
    assertThat(models()).containsExactly("legacy");
  }

  @Test
  void givenThreeModels_whenCompactionSummarizesAndDelegatesCompare_thenTerraAndSolAreUsedWithoutStoring()
      throws Exception {
    // given
    reply = """
        {"model":"terra","usage":{"input_tokens":40,"output_tokens":5,"input_tokens_details":{"cached_tokens":30}},
         "output":[{"type":"message","content":[{"type":"output_text","text":"요약"}]}]}
        """;
    var provider = provider();
    // when
    String summary = provider.summarize("지시", "대화");
    var compare = provider.text(true, "비교 지시", "두 답", 1200);
    // then
    assertThat(summary).isEqualTo("요약");
    assertThat(models()).containsExactly("terra", "sol");
    assertThat(requests.get(0).path("store").asBoolean(true)).isFalse();
    assertThat(requests.get(0).path("instructions").asText()).isEqualTo("지시");
    assertThat(requests.get(1).path("max_output_tokens").asInt()).isEqualTo(1200);
    assertThat(compare).isEqualTo(new CodiChatGpt.Completion("요약", "terra", 40, 5, 30));
  }

  @Test
  void givenFunctions_whenModelPicksOne_thenNameAndArgumentsReturnWithRequiredChoice() throws Exception {
    // given
    reply = """
        {"usage":{"input_tokens":20,"output_tokens":3},
         "output":[{"type":"function_call","name":"phone_tap","call_id":"c1","arguments":"{\\"node\\":4}"}]}
        """;
    var provider = provider();
    // when
    var call = provider.call(true, "규칙", List.of(Map.of("type", "input_text", "text", "목표")),
        List.of(Map.of("type", "function", "name", "phone_tap", "parameters", Map.of("type", "object"))));
    // then
    assertThat(call.name()).isEqualTo("phone_tap");
    assertThat(call.arguments()).containsEntry("node", 4);
    assertThat(requests.getFirst().path("tool_choice").asText()).isEqualTo("required");
    assertThat(requests.getFirst().path("parallel_tool_calls").asBoolean(true)).isFalse();
    assertThat(requests.getFirst().path("model").asText()).isEqualTo("sol");
  }

  @Test
  void givenNoFunctionCall_whenCalling_thenFailsWithFixedCode() throws Exception {
    // given
    reply = "{\"output\":[{\"type\":\"message\",\"content\":[]}]}";
    var provider = provider();
    // when / then
    assertThatThrownBy(() -> provider.call(true, "규칙", List.of(), List.of()))
        .isInstanceOfSatisfying(CodiMessages.ModelFailure.class,
            failure -> assertThat(failure.code).isEqualTo("openai_function_call"));
  }

  @Test
  void givenLegacySingleModelSetting_whenResolving_thenItOverridesEverySlot() {
    // given / when / then
    assertThat(CodiChatGpt.model("legacy", "gpt-6.1-sol")).isEqualTo("legacy");
    assertThat(CodiChatGpt.model("", "gpt-6-luna")).isEqualTo("gpt-6-luna");
    assertThat(CodiChatGpt.model(null, " gpt-6.1-terra ")).isEqualTo("gpt-6.1-terra");
  }

  @Test
  void givenSpringSettings_whenConstructed_thenThreeSlotsComeFromEnvWithoutWhitelist() {
    // given
    var provider = new CodiChatGpt("", "gpt-6-luna", "gpt-6.1-terra", "gpt-6.1-sol", "", clock, json);
    var legacy = new CodiChatGpt("one", "gpt-6-luna", "gpt-6.1-terra", "gpt-6.1-sol", "", clock, json);
    // when / then
    assertThat(provider.model(CodiBrain.Tier.CHAT)).isEqualTo("gpt-6-luna");
    assertThat(provider.model(false)).isEqualTo("gpt-6.1-terra");
    assertThat(provider.model(true)).isEqualTo("gpt-6.1-sol");
    assertThat(legacy.model(CodiBrain.Tier.CHAT)).isEqualTo("one");
    assertThat(legacy.model(true)).isEqualTo("one");
  }
}
