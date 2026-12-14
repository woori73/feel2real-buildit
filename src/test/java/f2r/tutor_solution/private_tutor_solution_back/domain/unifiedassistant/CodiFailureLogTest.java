package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

/** 502 원인 한 줄: 공급자·모델·실패 종류·공급자 오류 코드·걸린 시간·도구 수·요청 id가 남고, 대화 글·키는 남지 않는다. */
@ExtendWith(OutputCaptureExtension.class)
class CodiFailureLogTest {
  static final String PROMPT = "비밀질문-김하늘-010-0000-0000";
  static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T13:23:25Z"), ZoneOffset.UTC);
  @TempDir Path directory;
  HttpServer server;

  @AfterEach
  void stop() {
    if (server != null) server.stop(0);
  }

  private int serve(String path, int status, String contentType, String requestHeader, String requestId, String body)
      throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(path, exchange -> respond(exchange, status, contentType, requestHeader, requestId, body));
    server.start();
    return server.getAddress().getPort();
  }

  private static void respond(HttpExchange exchange, int status, String contentType, String requestHeader,
      String requestId, String body) throws java.io.IOException {
    exchange.getRequestBody().readAllBytes();
    var out = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", contentType);
    if (requestHeader != null) exchange.getResponseHeaders().set(requestHeader, requestId);
    exchange.sendResponseHeaders(status, out.length);
    try (var stream = exchange.getResponseBody()) { stream.write(out); }
  }

  private static String log(CapturedOutput output) {
    return output.getOut() + output.getErr();
  }

  private CodiChatGpt openAi(int port) throws Exception {
    var key = Files.writeString(directory.resolve("key"), "sk-fixture");
    return new CodiChatGpt("luna", "terra", "sol", key.toString(), CLOCK, JsonMapper.builder().build(),
        HttpClient.newHttpClient(), URI.create("http://127.0.0.1:" + port + "/v1/responses"));
  }

  @Test
  void givenClaudeAuthenticationError_whenAnswering_thenOneLineHasProviderModelTypeAndRequestIds(CapturedOutput output)
      throws Exception {
    // given
    int port = serve("/v1/messages", 401, "application/json", "request-id", "req_fixture401",
        "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"invalid x-api-key " + PROMPT
            + "\"}}");
    var request = UUID.fromString("00000000-0000-4000-8000-000000000401");
    try (var claude = new CodiMessages(AnthropicOkHttpClient.builder().baseUrl("http://127.0.0.1:" + port)
        .apiKey("sk-ant-fixture-key").build(), "quick", "deep-model", CLOCK)) {
      // when
      assertThatThrownBy(() -> CodiFailureLog.withRequest(request,
          () -> claude.answer(List.of(), PROMPT, null, null)))
          .isInstanceOf(CodiMessages.ModelFailure.class)
          .hasMessageContaining("코디 답변을 완료하지 못했습니다.");
    }
    // then
    assertThat(log(output).lines().filter(line -> line.contains("Codi model HTTP")).toList()).singleElement()
        .asString().contains("HTTP 502", "route=general", "code=provider_http_401", "provider=Claude",
            "model=deep-model", "error_type=authentication_error", "elapsed_ms=", "tool_calls=0",
            "request=" + request, "provider_request=req_fixture401", "cause=UnauthorizedException");
    assertThat(log(output)).doesNotContain(PROMPT, "invalid x-api-key", "sk-ant-fixture-key");
  }

  @Test
  void givenClaudeTimeout_whenAnswering_thenLineSaysProviderTimeout(CapturedOutput output) {
    // given
    var client = mock(AnthropicClient.class, RETURNS_DEEP_STUBS);
    when(client.withOptions(any()).beta().messages().createStreaming(any(MessageCreateParams.class)))
        .thenThrow(new AnthropicIoException("Request failed", new SocketTimeoutException("timeout")));
    var claude = new CodiMessages(client, "quick", "deep-model", CLOCK);
    // when
    assertThatThrownBy(() -> CodiFailureLog.withRequest("00000000-0000-4000-8000-000000000504",
        () -> claude.answer(List.of(), PROMPT, null, null)))
        .isInstanceOfSatisfying(CodiMessages.ModelFailure.class,
            failure -> assertThat(failure.code).isEqualTo("provider_connection"));
    // then
    assertThat(log(output)).contains("HTTP 502", "code=provider_connection", "provider=Claude", "model=deep-model",
        "error_type=provider_timeout", "tool_calls=0", "request=00000000-0000-4000-8000-000000000504",
        "cause=AnthropicIoException");
    assertThat(log(output)).doesNotContain(PROMPT);
  }

  @Test
  void givenOpenAiEmptyAnswerAfterToolCall_whenAnswering_thenLineSaysEmptyResponseWithToolCount(
      CapturedOutput output) throws Exception {
    // given: 웹 검색 한 번 뒤 글 없이 끝난 스트림
    int port = serve("/v1/responses", 200, "text/event-stream", null, null,
        "data: {\"type\":\"response.output_item.added\",\"item\":{\"type\":\"web_search_call\",\"id\":\"ws_1\"}}\n\n"
            + "data: {\"type\":\"response.completed\",\"response\":{\"model\":\"terra\",\"usage\":{},\"output\":[]}}\n\n");
    var provider = openAi(port);
    // when
    assertThatThrownBy(() -> CodiFailureLog.withRequest("req-empty",
        () -> provider.answer(List.of(), PROMPT, null, null, new CodiToolActivity(ignored -> {}, ignored -> {}),
            CodiBrain.Tier.LIGHT)))
        .isInstanceOfSatisfying(CodiMessages.ModelFailure.class,
            failure -> assertThat(failure.code).isEqualTo("openai_empty_response"));
    // then
    assertThat(log(output)).contains("HTTP 502", "code=openai_empty_response", "provider=OpenAI", "model=terra",
        "elapsed_ms=", "tool_calls=1", "tool_errors=0", "request=req-empty");
    assertThat(log(output)).doesNotContain(PROMPT, "sk-fixture");
  }

  @Test
  void givenOpenAi4xxWithErrorCode_whenAnswering_thenLineHasStatusCodeAndProviderRequestOnly(CapturedOutput output)
      throws Exception {
    // given: 오류 문장에 키와 질문이 섞여 와도 code 만 남는다
    int port = serve("/v1/responses", 401, "application/json", "x-request-id", "req_openai401",
        "{\"error\":{\"message\":\"Incorrect API key provided: sk-fixture " + PROMPT
            + "\",\"type\":\"invalid_request_error\",\"code\":\"invalid_api_key\"}}");
    var provider = openAi(port);
    // when
    assertThatThrownBy(() -> CodiFailureLog.withRequest("req-4xx",
        () -> provider.answer(List.of(), PROMPT, null, null, new CodiToolActivity(ignored -> {}, ignored -> {}),
            CodiBrain.Tier.WORK)))
        .isInstanceOfSatisfying(CodiMessages.ModelFailure.class,
            failure -> assertThat(failure.code).isEqualTo("openai_provider_http_401"));
    // then
    assertThat(log(output)).contains("HTTP 502", "code=openai_provider_http_401", "provider=OpenAI", "model=sol",
        "error_type=invalid_api_key", "tool_calls=0", "request=req-4xx", "provider_request=req_openai401");
    assertThat(log(output)).doesNotContain(PROMPT, "sk-fixture", "Incorrect API key");
  }

  @Test
  void givenFreeTextValue_whenMakingItSafe_thenOnlyFixedTokensPass() {
    // given / when / then
    assertThat(CodiFailureLog.safe("overloaded_error")).isEqualTo("overloaded_error");
    assertThat(CodiFailureLog.safe("prompt is too long: " + PROMPT)).isEqualTo("other");
    assertThat(CodiFailureLog.safe(null)).isEqualTo("-");
  }
}
