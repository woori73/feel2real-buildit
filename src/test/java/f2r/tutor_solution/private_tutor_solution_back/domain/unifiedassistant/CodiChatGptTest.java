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
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CodiChatGptTest {
  @TempDir Path directory;
  final JsonMapper json = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(Instant.parse("2026-12-10T09:25:00Z"), ZoneOffset.UTC);

  @Test
  void givenAnAuthorizedRoom_whenChatGptStreams_thenBothConnectorsAndFirstDeltaArriveBeforeCompletion() throws Exception {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.test/mcp");
    when(turn.bearer()).thenReturn("fixture-turn");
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
      var result = provider.answer(List.of(), "장부와 범위를 확인해 줘", null, turn, activity,
          CodiBrain.Tier.WORK);
      assertThat(streamObserved.get()).isTrue();
      assertThat(deltas).containsExactly("자료를", " 확인했습니다.");
      assertThat(result.text()).isEqualTo("자료를 확인했습니다.");
      assertThat(result.usage()).isEqualTo(new CodiMessages.Usage(25, 8, 75, 0));

      assertThat(request.get().path("instructions").asText()).contains("2026-12-10 목요일 18:25");
      // 학원 도구가 붙은 턴은 Claude 앱이 커넥터에서 받는 것과 같은 F2R·Wiki 안내문을 받는다
      assertThat(request.get().path("instructions").asText())
          .contains(f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpServerGuide.forCodi());
      assertThat(request.get().path("store").asBoolean()).isFalse();
      var tools = request.get().path("tools");
      assertThat(tools.get(0).path("server_url").asText()).isEqualTo("https://example.test/mcp");
      assertThat(tools.get(1).path("server_url").asText()).isEqualTo("https://example.test/mcp/wiki");
      assertThat(tools.get(0).path("allowed_tools").isMissingNode()).isTrue();
      assertThat(tools.get(1).path("authorization").asText()).isEqualTo("fixture-turn");
      assertThat(tools.get(2).path("type").asText()).isEqualTo("web_search");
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
}
