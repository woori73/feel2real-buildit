package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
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
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 작업(work)·가벼운(light) 두 모델 선택과 도구 없는 글 답·함수 호출. 모델 응답은 로컬 서버로 흉내 낸다. */
class CodiChatGptModelsTest {
  @TempDir Path directory;
  final JsonMapper json = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(Instant.parse("2026-12-10T09:25:00Z"), ZoneOffset.UTC);
  final List<JsonNode> requests = new CopyOnWriteArrayList<>();
  HttpServer server;
  volatile String reply = "{}";

  @BeforeEach
  void start() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      var body = json.readTree(exchange.getRequestBody());
      requests.add(body);
      byte[] out;
      if (body.path("stream").asBoolean()) {
        exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
        out = ("data: {\"type\":\"response.completed\",\"response\":{\"model\":\"" + body.path("model").asText()
            + "\",\"usage\":{\"input_tokens\":10,\"output_tokens\":2},\"output\":[{\"type\":\"message\",\"content\":"
            + "[{\"type\":\"output_text\",\"text\":\"네\"}]}]}}\n\n").getBytes(StandardCharsets.UTF_8);
      } else {
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        out = reply.getBytes(StandardCharsets.UTF_8);
      }
      exchange.sendResponseHeaders(200, out.length);
      try (var stream = exchange.getResponseBody()) { stream.write(out); }
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private CodiChatGpt provider(String work, String light) throws Exception {
    var key = Files.writeString(directory.resolve("key"), "sk-fixture");
    return new CodiChatGpt(work, light, key.toString(), clock, json, HttpClient.newHttpClient(),
        URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses"));
  }

  private static CodiToolActivity quiet() {
    return new CodiToolActivity(ignored -> {}, ignored -> {});
  }

  @Test
  void givenTwoModels_whenAcademyWorkAndLightTurnsAnswer_thenEachUsesItsOwnModel() throws Exception {
    // given
    var provider = provider("work-fixture", "light-fixture");
    // when
    var work = provider.answer(List.of(), "출결 기록해 줘", null, null, quiet(), true);
    var light = provider.answer(List.of(), "안녕", null, null, quiet(), false);
    // then
    assertThat(requests.get(0).path("model").asText()).isEqualTo("work-fixture");
    assertThat(requests.get(1).path("model").asText()).isEqualTo("light-fixture");
    assertThat(work.model()).isEqualTo("work-fixture");
    assertThat(light.model()).isEqualTo("light-fixture");
  }

  @Test
  void givenTwoModels_whenCompactionSummarizes_thenLightModelIsUsedWithoutStoring() throws Exception {
    // given
    reply = """
        {"model":"light-fixture","usage":{"input_tokens":40,"output_tokens":5,"input_tokens_details":{"cached_tokens":30}},
         "output":[{"type":"message","content":[{"type":"output_text","text":"요약"}]}]}
        """;
    var provider = provider("work-fixture", "light-fixture");
    // when
    String summary = provider.summarize("지시", "대화");
    var compare = provider.text(true, "비교 지시", "두 답", 1200);
    // then
    assertThat(summary).isEqualTo("요약");
    assertThat(requests.get(0).path("model").asText()).isEqualTo("light-fixture");
    assertThat(requests.get(0).path("store").asBoolean(true)).isFalse();
    assertThat(requests.get(0).path("instructions").asText()).isEqualTo("지시");
    assertThat(requests.get(1).path("model").asText()).isEqualTo("work-fixture");
    assertThat(requests.get(1).path("max_output_tokens").asInt()).isEqualTo(1200);
    assertThat(compare).isEqualTo(new CodiChatGpt.Completion("요약", "light-fixture", 40, 5, 30));
  }

  @Test
  void givenFunctions_whenModelPicksOne_thenNameAndArgumentsReturnWithRequiredChoice() throws Exception {
    // given
    reply = """
        {"usage":{"input_tokens":20,"output_tokens":3},
         "output":[{"type":"function_call","name":"phone_tap","call_id":"c1","arguments":"{\\"node\\":4}"}]}
        """;
    var provider = provider("work-fixture", "light-fixture");
    // when
    var call = provider.call(true, "규칙", List.of(Map.of("type", "input_text", "text", "목표")),
        List.of(Map.of("type", "function", "name", "phone_tap", "parameters", Map.of("type", "object"))));
    // then
    assertThat(call.name()).isEqualTo("phone_tap");
    assertThat(call.arguments()).containsEntry("node", 4);
    assertThat(requests.getFirst().path("tool_choice").asText()).isEqualTo("required");
    assertThat(requests.getFirst().path("parallel_tool_calls").asBoolean(true)).isFalse();
    assertThat(requests.getFirst().path("model").asText()).isEqualTo("work-fixture");
  }

  @Test
  void givenNoFunctionCall_whenCalling_thenFailsWithFixedCode() throws Exception {
    // given
    reply = "{\"output\":[{\"type\":\"message\",\"content\":[]}]}";
    var provider = provider("work-fixture", "light-fixture");
    // when / then
    assertThatThrownBy(() -> provider.call(true, "규칙", List.of(), List.of()))
        .isInstanceOfSatisfying(CodiMessages.ModelFailure.class,
            failure -> assertThat(failure.code).isEqualTo("openai_function_call"));
  }

  @Test
  void givenLegacySingleModelSetting_whenResolving_thenItOverridesBothSlots() {
    // given / when / then
    assertThat(CodiChatGpt.model("legacy", "gpt-6.1-sol")).isEqualTo("legacy");
    assertThat(CodiChatGpt.model("", "gpt-6-luna")).isEqualTo("gpt-6-luna");
    assertThat(CodiChatGpt.model(null, " gpt-6.1-terra ")).isEqualTo("gpt-6.1-terra");
  }

  @Test
  void givenSpringSettings_whenConstructed_thenWorkAndLightComeFromEnvWithoutWhitelist() {
    // given
    var provider = new CodiChatGpt("", "gpt-6.1-sol", "gpt-6-luna", "", clock, json);
    // when / then
    assertThat(provider.model(true)).isEqualTo("gpt-6.1-sol");
    assertThat(provider.model(false)).isEqualTo("gpt-6-luna");
  }
}
