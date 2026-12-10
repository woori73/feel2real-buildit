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

/** ChatGPT 세 자리(자유대화 luna·일반 업무 terra·학원 핵심 업무 sol)와 넘기기·대체·한도 소진. 모델 응답은 로컬 서버로 흉내 낸다. */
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

  static final CodiBrain.Route FREE_CHAT = CodiBrain.route(false, false, false);
  static final CodiBrain.Route ACADEMY_CHAT = CodiBrain.route(true, false, false);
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
    return turn;
  }

  @Test
  void givenFreeChat_whenLunaAnswers_thenOnlyLunaIsCalledWithWebSearchAndTheEscalationRule() throws Exception {
    // given
    texts.put("luna", "안녕하세요!");
    var provider = provider();
    // when
    var reply = turns(provider).answer("auto", ACADEMY_CHAT, List.of(), "안녕", "안녕", null, academyTools(), quiet(), false);
    // then
    assertThat(models()).containsExactly("luna");
    assertThat(reply.text()).isEqualTo("안녕하세요!");
    assertThat(reply.model()).isEqualTo("luna");
    var tools = requests.getFirst().path("tools");
    assertThat(tools).hasSize(2);
    assertThat(tools.get(0).path("type").asText()).isEqualTo("web_search");
    assertThat(tools.get(1).path("name").asText()).isEqualTo(CodiPhoneAction.TOOL);
    assertThat(requests.getFirst().path("instructions").asText()).endsWith(CodiEscalation.PHONE_RULE);
  }

  @Test
  void givenNonAcademyTurn_whenLunaEscalates_thenTerraAnswersWithoutTheMarkerAndUsageIsSummed() throws Exception {
    // given
    texts.put("luna", CodiEscalation.MARKER);
    texts.put("terra", "보관함에서 찾았어요.");
    var provider = provider();
    var shown = new StringBuilder();
    // when
    var reply = turns(provider).answer("auto", FREE_CHAT, List.of(), "보관함에서 계약서 찾아줘", "보관함에서 계약서 찾아줘",
        null, null, new CodiToolActivity(shown::append, ignored -> {}), false);
    // then
    assertThat(models()).containsExactly("luna", "terra");
    assertThat(reply.text()).isEqualTo("보관함에서 찾았어요.");
    assertThat(reply.model()).isEqualTo("terra");
    assertThat(shown.toString()).isEqualTo("보관함에서 찾았어요.").doesNotContain(CodiEscalation.MARKER);
    assertThat(reply.usage()).isEqualTo(new CodiMessages.Usage(12, 4, 8, 0));
    assertThat(requests.get(1).path("instructions").asText()).doesNotContain(CodiEscalation.PHONE_RULE);
  }

  @Test
  void givenAcademyOwnerTurn_whenLunaEscalates_thenSolAnswersWithAcademyTools() throws Exception {
    // given
    texts.put("luna", "  " + CodiEscalation.MARKER);
    texts.put("sol", "출결 초안을 만들었어요.");
    var provider = provider();
    // when
    var reply = turns(provider).answer("auto", ACADEMY_CHAT, List.of(), "민수 출석", "민수 출석", null, academyTools(), quiet(), false);
    // then
    assertThat(models()).containsExactly("luna", "sol");
    assertThat(reply.text()).isEqualTo("출결 초안을 만들었어요.");
    assertThat(requests.get(1).path("tools").get(0).path("server_url").asText()).isEqualTo("https://example.test/mcp");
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
  void givenLunaNotAllowedInProject_whenFreeChat_thenTerraAnswersAndLunaIsSkippedForAWhile() throws Exception {
    // given
    errors.put("luna", Map.entry(404, "{\"error\":{\"message\":\"The model `luna` does not exist or you do not have"
        + " access to it.\",\"code\":\"model_not_found\"}}"));
    texts.put("terra", "네, 말씀하세요.");
    var provider = provider();
    // when
    var first = turns(provider).answer("auto", FREE_CHAT, List.of(), "안녕", "안녕", null, null, quiet(), false);
    var second = turns(provider).answer("auto", FREE_CHAT, List.of(), "고마워", "고마워", null, null, quiet(), false);
    // then
    assertThat(first.text()).isEqualTo("네, 말씀하세요.");
    assertThat(second.model()).isEqualTo("terra");
    assertThat(models()).containsExactly("luna", "terra", "terra");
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
  void givenQuotaExhausted_whenLunaIsCalled_thenShortNoticeWithoutRetryOrFallback() throws Exception {
    // given
    errors.put("luna", Map.entry(429, "{\"error\":{\"message\":\"You exceeded your current quota.\","
        + "\"type\":\"insufficient_quota\",\"code\":\"insufficient_quota\"}}"));
    var provider = provider();
    // when / then
    assertThatThrownBy(() -> turns(provider).answer("auto", FREE_CHAT, List.of(), "안녕", "안녕", null, null, quiet(), false))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
          assertThat(e.getStatusCode().value()).isEqualTo(503);
          assertThat(e.getReason()).isEqualTo(CodiQuota.MESSAGE);
        });
    assertThat(models()).containsExactly("luna");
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
  void givenPlainRateLimit_whenLunaIsCalled_thenNormalModelFailureAndNoFallback() throws Exception {
    // given
    errors.put("luna", Map.entry(429, "{\"error\":{\"message\":\"Rate limit reached for requests\","
        + "\"code\":\"rate_limit_exceeded\"}}"));
    var provider = provider();
    // when / then
    assertThatThrownBy(() -> turns(provider).answer("auto", FREE_CHAT, List.of(), "안녕", "안녕", null, null, quiet(), false))
        .isInstanceOfSatisfying(CodiMessages.ModelFailure.class,
            failure -> assertThat(failure.code).startsWith("openai_provider_http_429"));
    assertThat(models()).containsExactly("luna");
  }

  @Test
  void givenLegacySingleModel_whenFreeChat_thenNoLunaAttemptAndNoEscalationRule() throws Exception {
    // given
    var provider = provider("legacy", "legacy", "legacy");
    // when
    turns(provider).answer("auto", FREE_CHAT, List.of(), "안녕", "안녕", null, null, quiet(), false);
    // then
    assertThat(models()).containsExactly("legacy");
    assertThat(requests.getFirst().path("instructions").asText()).doesNotContain(CodiEscalation.MARKER);
  }

  @Test
  void givenStreamedChatText_whenItMightBeTheMarker_thenGuardHoldsItAndReleasesNormalText() {
    // given
    var marker = new StringBuilder();
    var normal = new StringBuilder();
    var holding = new CodiEscalation.Guard(marker::append);
    var passing = new CodiEscalation.Guard(normal::append);
    // when
    holding.accept(" <<ESC");
    holding.accept("ALATE>>");
    passing.accept("<");
    passing.accept("b>안녕");
    passing.accept("하세요");
    // then
    assertThat(marker.toString()).isEmpty();
    assertThat(normal.toString()).isEqualTo("<b>안녕하세요");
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
