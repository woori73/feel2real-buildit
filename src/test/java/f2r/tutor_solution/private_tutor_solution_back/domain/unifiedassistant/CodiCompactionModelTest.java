package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaTextBlock;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.sun.net.httpserver.HttpServer;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 자동 압축의 모델 호출: Claude(mock 클라이언트)·ChatGPT(로컬 서버) 두 경로와 요약 캐시 지점. */
class CodiCompactionModelTest {
  @TempDir Path directory;
  final Clock clock = Clock.fixed(Instant.parse("2026-12-10T09:25:00Z"), ZoneOffset.UTC);

  @Test
  void givenMockClaudeClient_whenSummarizing_thenSameDeepModelCachedInstructionAndTextOnly() {
    // given
    var client = mock(AnthropicClient.class, RETURNS_DEEP_STUBS);
    var response = mock(BetaMessage.class);
    when(response.content()).thenReturn(List.of(BetaContentBlock.ofText(
        BetaTextBlock.builder().text("{\"summary\":\"요약\"}").citations(List.of()).build())));
    when(client.beta().messages().create(any(MessageCreateParams.class))).thenReturn(response);
    var messages = new CodiMessages(client, "quick", "deep", clock);
    // when
    String text = messages.summarize("지시", "대화");
    // then
    var captor = ArgumentCaptor.forClass(MessageCreateParams.class);
    verify(client.beta().messages()).create(captor.capture());
    var params = captor.getValue();
    assertThat(text).isEqualTo("{\"summary\":\"요약\"}");
    assertThat(params.model().asString()).isEqualTo("deep");
    assertThat(params.maxTokens()).isEqualTo(CodiCompaction.SUMMARY_TOKENS);
    var system = params.system().orElseThrow().asBetaTextBlockParams().getFirst();
    assertThat(system.text()).isEqualTo("지시");
    assertThat(system.cacheControl()).isPresent();
    assertThat(params.messages().getFirst().content().toString()).contains("대화");
  }

  @Test
  void givenClaudeDisabled_whenSummarizing_thenServiceUnavailable() {
    // given
    var messages = new CodiMessages(null, "quick", "deep", clock);
    // when / then
    assertThatThrownBy(() -> messages.summarize("지시", "대화")).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenSummaryFirstWithTools_whenBuildingRequest_thenSummaryAndLastReplyCachedAndAtMostFourBreakpoints() {
    // given
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-bearer");
    when(turn.visibleTools()).thenReturn(java.util.Map.of(CodiAgentMcp.F2R_SERVER, java.util.List.of("assistant_room_read"),
        CodiAgentMcp.WIKI_SERVER, java.util.List.of("get_final_context"), CodiAgentMcp.LOCAL_TOOLS, java.util.List.<String>of()));
    var messages = new CodiMessages(null, "quick", "deep", clock);
    var history = List.of(
        new CodiMessages.Exchange(CodiCompaction.LABEL, "결정된 일"),
        new CodiMessages.Exchange("질문1", "답1"),
        new CodiMessages.Exchange("질문2", "답2"));
    // when
    var request = messages.request(history, "새 질문", null, turn);
    // then
    var all = request.messages();
    String cached = "cacheControl=BetaCacheControlEphemeral";
    assertThat(all.get(1).content().toString()).contains("결정된 일", cached);
    assertThat(all.get(3).content().toString()).doesNotContain(cached);
    assertThat(all.get(5).content().toString()).contains("답2", cached);
    long toolBreakpoints = request.tools().orElseThrow().stream()
        .filter(t -> t.toString().contains("cacheControl=BetaCacheControlEphemeral")).count();
    assertThat(toolBreakpoints).isEqualTo(1);
    // 시스템 1 + 도구 1 + 요약 1 + 최근 답 1
    assertThat(1 + toolBreakpoints + 2).isLessThanOrEqualTo(4);
  }

  @Test
  void givenChatGptServer_whenSummarizing_thenSameModelUnstoredAndOutputTextReturned() throws Exception {
    // given
    var json = JsonMapper.builder().build();
    var body = new AtomicReference<JsonNode>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      body.set(json.readTree(exchange.getRequestBody().readAllBytes()));
      byte[] out = """
          {"output":[{"type":"reasoning"},{"type":"message","content":[{"type":"output_text","text":"{\\"summary\\":\\"요약\\"}"}]}]}
          """.getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(200, out.length);
      try (var stream = exchange.getResponseBody()) { stream.write(out); }
    });
    server.start();
    try {
      var keyFile = Files.writeString(directory.resolve("fixture"), "sk-fixture");
      var provider = new CodiChatGpt("fixture-model", keyFile.toString(), clock, json, HttpClient.newHttpClient(),
          URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses"));
      // when
      String text = provider.summarize("지시", "대화");
      // then
      assertThat(text).isEqualTo("{\"summary\":\"요약\"}");
      assertThat(body.get().path("model").asText()).isEqualTo("fixture-model");
      assertThat(body.get().path("store").asBoolean()).isFalse();
      assertThat(body.get().path("instructions").asText()).isEqualTo("지시");
      assertThat(body.get().path("input").asText()).isEqualTo("대화");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenChatGptError_whenSummarizing_thenModelFailureIsThrown() throws Exception {
    // given
    var json = JsonMapper.builder().build();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      exchange.getRequestBody().readAllBytes();
      exchange.sendResponseHeaders(500, -1);
      exchange.close();
    });
    server.start();
    try {
      var keyFile = Files.writeString(directory.resolve("fixture"), "sk-fixture");
      var provider = new CodiChatGpt("fixture-model", keyFile.toString(), clock, json, HttpClient.newHttpClient(),
          URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses"));
      // when / then
      assertThatThrownBy(() -> provider.summarize("지시", "대화")).isInstanceOf(CodiMessages.ModelFailure.class);
    } finally {
      server.stop(0);
    }
  }
}
