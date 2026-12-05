package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import f2r.tutor_solution.private_tutor_solution_back.config.NewStartLlmProperties;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class MuseSparkCodiClientTest {
  private final AtomicReference<byte[]> request = new AtomicReference<>();
  private final AtomicReference<String> authorization = new AtomicReference<>();
  private final AtomicInteger status = new AtomicInteger(200);
  private final ObjectMapper json = new ObjectMapper();
  private final NewStartLlmProperties properties = new NewStartLlmProperties();
  private HttpServer server;
  private MuseSparkCodiClient client;

  @BeforeEach void givenLocalProvider() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/chat/completions", exchange -> {
      try (exchange) {
        authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        request.set(exchange.getRequestBody().readAllBytes());
        byte[] reply = MuseSparkCodiToolsTest.CALL.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status.get(), reply.length);
        exchange.getResponseBody().write(reply);
      }
    });
    server.start();
    var meta = properties.getMeta();
    meta.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
    meta.setApiKey("example-test-key");
    meta.setModel("configured-model");
    meta.setMaxTokens(500);
    client = new MuseSparkCodiClient(HttpClient.newHttpClient(), json, properties);
  }

  @AfterEach void closeProvider() { server.stop(0); }

  @Test void givenNoticeDateAndTime_whenDrafting_thenSendOnlyTypedFactsAndReturnUnconfirmedDraft() throws Exception {
    var part = client.draftNotice(MuseSparkCodiClient.Topic.보강, LocalDate.of(2026, 12, 5), LocalTime.of(15, 30));
    var body = json.readTree(request.get());
    assertThat(authorization.get()).isEqualTo("Bearer example-test-key");
    assertThat(body.toString()).doesNotContain("example-test-key", "studentId", "businessId");
    assertThat(body.path("model").asText()).isEqualTo("configured-model");
    assertThat(body.path("max_tokens").asInt()).isEqualTo(8000);
    assertThat(body.path("tools").size()).isEqualTo(1);
    assertThat(body.at("/tool_choice/function/name").asText()).isEqualTo(MuseSparkCodiToolsTest.NOTICE);
    assertThat(json.readTree(body.at("/messages/1/content").asText())).isEqualTo(
        json.readTree("{\"주제\":\"보강\",\"날짜\":\"2026-12-05\",\"시각\":\"15:30\"}"));
    assertThat(part.name()).isEqualTo(MuseSparkCodiToolsTest.NOTICE);
  }

  @Test void givenNoDateAndHigherBudget_whenDrafting_thenNoInventedDateAndKeepConfiguredLimit() throws Exception {
    properties.getMeta().setMaxTokens(9000);
    client.draftNotice(MuseSparkCodiClient.Topic.휴원, null, null);
    var body = json.readTree(request.get());
    assertThat(body.path("max_tokens").asInt()).isEqualTo(9000);
    assertThat(json.readTree(body.at("/messages/1/content").asText())).isEqualTo(json.readTree("{\"주제\":\"휴원\"}"));
  }

  @Test void givenNoKey_whenDrafting_thenFailBeforeSending() {
    properties.getMeta().setApiKey("");
    assertThatThrownBy(() -> client.draftNotice(MuseSparkCodiClient.Topic.시험, null, null))
        .isInstanceOf(ResponseStatusException.class);
    assertThat(request.get()).isNull();
  }

  @Test void givenProviderLimit_whenDrafting_thenNoDraftOrProviderBodyInFailure() {
    status.set(429);
    assertThatThrownBy(() -> client.draftNotice(MuseSparkCodiClient.Topic.시험, null, null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503")
        .hasMessageNotContaining("보강 수업").hasNoCause();
  }
}
