package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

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
import java.util.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.env.MockEnvironment;

class CodiStagingOpenAiTest {
  @ParameterizedTest
  @CsvSource({
      "준호 3시에 왔어, gpt-6.1-sol",
      "장부 한 화면 보여 줘, gpt-6.1-sol",
      "대전 당일치기 다른 비서에게 맡겨 줘, gpt-6.1-sol",
      "홈페이지 수정해 줘, gpt-6.1-sol",
      "알람 맞춰 줘, gpt-6.1-terra",
      "설명회 안내 메일 써 줘, gpt-6.1-terra",
      "장마철 볼거리 조사해 줘, gpt-6.1-terra"
  })
  void givenWork_whenSelectingModel_thenUseTheStagingProjectModels(String request, String model) {
    assertThat(CodiStagingOpenAi.model(request, false, false)).isEqualTo(model);
  }

  @Test
  void givenEnvironmentAndOneLineToggle_whenSelectingBrain_thenOnlyStagingMayUseOpenAi() {
    var env = new MockEnvironment();
    env.setActiveProfiles("codi-staging");
    assertThat(new CodiStagingOpenAi(env, null, null, null).enabled()).isFalse();
    env.setProperty("codi.brain", "openai");
    assertThat(new CodiStagingOpenAi(env, null, null, null).enabled()).isTrue();
    env.setActiveProfiles("prd", "codi-staging");
    assertThat(new CodiStagingOpenAi(env, null, null, null).enabled()).isFalse();
    env.setActiveProfiles("codi-staging");
    env.setProperty("codi.brain", "claude");
    assertThat(new CodiStagingOpenAi(env, null, null, null).enabled()).isFalse();
  }
  @TempDir Path directory;

  @Test
  void givenOversizeInput_whenCountingTokens_thenDoNotGenerate() throws Exception {
    var paths = new ArrayList<String>();
    var server = server(paths, "{\"input_tokens\":272001}", "{}");
    try {
      var model = model(server, null);
      assertThatThrownBy(() -> model.answer(List.of(), "장부 봐줘", null, null, activity(), "장부 봐줘", false))
          .isInstanceOfSatisfying(ResponseStatusException.class, error -> assertThat(error.getStatusCode().value()).isEqualTo(413));
      assertThat(paths).containsExactly("/v1/responses/input_tokens");
    } finally { server.stop(0); }
  }

  @Test
  void givenOpenAiFunctionCall_whenCompletingTurn_thenUseF2rApprovalBridgeAndReportCachedTokens() throws Exception {
    var mcp = mock(CodiAgentMcp.class);
    var turn = mock(CodiAgentMcp.Turn.class);
    var json = JsonMapper.builder().build();
    var args = json.readTree("{\"concept\":\"시험 범위 확인 필요\"}");
    when(mcp.modelTools(turn)).thenReturn(List.of(Map.of("name", "f2r_lecture_request", "description", "인강 승인 초안",
        "inputSchema", Map.of("type", "object", "properties", Map.of()))));
    when(mcp.modelCall(turn, "f2r_lecture_request", args)).thenReturn(json.readTree("{\"status\":\"AWAITING_OWNER_BUTTON\"}"));
    var bodies = new ArrayList<String>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses/input_tokens", x -> respond(x, "{\"input_tokens\":2000}"));
    server.createContext("/v1/responses", x -> {
      bodies.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      String item = bodies.size() == 1
          ? "{\"type\":\"function_call\",\"call_id\":\"f1\",\"name\":\"f2r_lecture_request\",\"arguments\":"
              + json.writeValueAsString(args.toString()) + "}"
          : "{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"승인 카드를 확인해 주세요.\"}]}";
      respond(x, "{\"status\":\"completed\",\"usage\":{\"input_tokens\":2000,\"output_tokens\":25,"
          + "\"input_tokens_details\":{\"cached_tokens\":1024}},\"output\":[" + item + "]}");
    });
    server.start();
    try {
      var answer = model(server, mcp).answer(List.of(), "인강 만들어 줘", null, turn, activity(), "인강 만들어 줘", false);
      verify(mcp).modelCall(turn, "f2r_lecture_request", args);
      assertThat(answer.text()).isEqualTo("승인 카드를 확인해 주세요.");
      assertThat(answer.usage().cacheRead()).isEqualTo(2048);
      assertThat(answer.usage().input()).isEqualTo(1952);
      assertThat(bodies.getLast()).contains("AWAITING_OWNER_BUTTON", "\"store\":false");
    } finally { server.stop(0); }
  }

  private CodiStagingOpenAi model(HttpServer server, CodiAgentMcp mcp) throws Exception {
    Path key = directory.resolve("openai-test-key");
    Files.writeString(key, "sk-synthetic");
    var env = new MockEnvironment().withProperty("codi.brain", "openai").withProperty("codi.openai.key-file", key.toString());
    env.setActiveProfiles("codi-staging");
    return new CodiStagingOpenAi(env, mcp, Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"), ZoneOffset.UTC),
        JsonMapper.builder().build(), HttpClient.newHttpClient(), URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
  }

  private static CodiToolActivity activity() {
    return new CodiToolActivity(ignored -> {}, ignored -> {});
  }

  private static HttpServer server(List<String> paths, String count, String response) throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      String path = exchange.getRequestURI().getPath();
      paths.add(path);
      respond(exchange, path.endsWith("input_tokens") ? count : response);
    });
    server.start();
    return server;
  }

  private static void respond(com.sun.net.httpserver.HttpExchange exchange, String response) throws java.io.IOException {
    byte[] data = response.getBytes(StandardCharsets.UTF_8);
    exchange.sendResponseHeaders(200, data.length);
    try (var output = exchange.getResponseBody()) { output.write(data); }
  }

}
