package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiPcMemory;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ConcurrentModel;
import org.springframework.web.server.ResponseStatusException;

/** 두뇌 통로는 진짜 HTTP로 흉내 낸 모델 서버를 두고 확인한다. */
class PcHandControllerTest {
  static final String STREAM = """
      event: message_start
      data: {"type":"message_start","message":{"id":"m","usage":{"input_tokens":12,"cache_read_input_tokens":900,"output_tokens":1}}}

      event: content_block_delta
      data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"안녕하세요"}}

      event: message_delta
      data: {"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":34}}

      """;
  static final String BODY = """
      {"model":"client-choice","max_tokens":1000,"stream":true,"output_config":{"effort":"low"},"new_field":{"a":1},
       "system":[{"type":"text","text":"s","cache_control":{"type":"ephemeral","ttl":"1h"}}],
       "tools":[{"name":"execute_batch","input_schema":{"type":"object","properties":{}}}],
       "messages":[{"role":"user","content":[{"type":"text","text":"메모장 열어 줘"}]}]}""";

  final AdminSessionValidator validator = mock(AdminSessionValidator.class);
  final JwtTokenProvider tokens = new JwtTokenProvider(
      new JwtProperties("test-jwt-secret-must-be-at-least-32-bytes-long-for-hs256", 3600, "ACCESS_TOKEN", false, null));
  final CodiDictation dictation = mock(CodiDictation.class);
  final CodiPcMemory memory = mock(CodiPcMemory.class);
  final PcHandCodes codes = new PcHandCodes(InstantSource.fixed(Instant.parse("2026-12-24T00:00:00Z")));
  final AuthenticatedPrincipal admin = new AuthenticatedPrincipal(1L, "boss", "ADMIN", "stamp");
  final AtomicReference<JsonNode> seen = new AtomicReference<>();
  final AtomicReference<String> beta = new AtomicReference<>();
  HttpServer upstream;
  AnthropicClient client;
  int status = 200;
  String answer = STREAM;

  @BeforeEach
  void startUpstream() throws Exception {
    when(validator.isValid(any())).thenReturn(true);
    upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    upstream.createContext("/v1/messages", exchange -> {
      seen.set(new ObjectMapper().readTree(exchange.getRequestBody()));
      beta.set(exchange.getRequestHeaders().getFirst("anthropic-beta"));
      byte[] out = answer.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", status == 200 ? "text/event-stream" : "application/json");
      exchange.sendResponseHeaders(status, out.length);
      exchange.getResponseBody().write(out);
      exchange.close();
    });
    upstream.start();
    client = AnthropicOkHttpClient.builder().apiKey("test").maxRetries(0)
        .baseUrl("http://127.0.0.1:" + upstream.getAddress().getPort()).build();
  }

  @AfterEach
  void stopUpstream() {
    client.close();
    upstream.stop(0);
  }

  PcHandController controller(AnthropicClient with) {
    return new PcHandController(codes, new PcHandBrain(with, "server-model"), tokens, validator, dictation, memory, List.of("https://feel2real.co.kr"));
  }

  MockHttpServletRequest call(String bearer, String body) {
    var request = new MockHttpServletRequest("POST", "/api/pc-hand/v1/messages");
    if (bearer != null) request.addHeader("Authorization", "Bearer " + bearer);
    request.addHeader("anthropic-beta", "some-beta-2026-01-01");
    request.setContent(body.getBytes(StandardCharsets.UTF_8));
    return request;
  }

  String key(AuthenticatedPrincipal who) {
    return PcHandController.KEY_PREFIX + tokens.issuePcHand(who, 60);
  }

  @Test
  void givenAdminLogin_whenPressingOnceAndExchanging_thenKeyBelongsToThatAdmin() {
    // given
    var controller = controller(client);
    var request = new MockHttpServletRequest();
    request.addHeader("Origin", "https://feel2real.co.kr");
    var link = new PcHandController.Link(50123, "s".repeat(43), PcHandCodesTest.CHALLENGE);

    // when
    String url = controller.link(admin, link, request).getBody().get("url");
    String code = url.replaceAll(".*code=([^&]+).*", "$1");
    String key = controller.token(new PcHandController.Exchange(code, PcHandCodesTest.VERIFIER)).getBody().get("key");

    // then
    assertThat(url).startsWith("http://127.0.0.1:50123/codi?code=").endsWith("&state=" + "s".repeat(43));
    assertThat(controller.owner(call(key, ""))).isEqualTo(admin);
  }

  @Test
  void givenPcKey_whenUsingMemory_thenItIsTheKeyOwnersMemoryAndNoKeyIsRefused() {
    // given
    var controller = controller(client);
    var id = java.util.UUID.randomUUID();
    when(memory.recall(admin, "숙제 정리")).thenReturn("[코디 기억] …");
    when(memory.remember(admin, "월요일은 단어 시험")).thenReturn(true);

    // when
    var recalled = controller.recall(call(key(admin), ""), new PcHandController.Command("숙제 정리")).getBody();
    controller.remember(call(key(admin), ""), new PcHandController.Turn(id, "1번 답은?", "②"));
    var saved = controller.note(call(key(admin), ""), new PcHandController.Note("월요일은 단어 시험")).getBody();

    // then
    assertThat(recalled).containsEntry("memory", "[코디 기억] …");
    org.mockito.Mockito.verify(memory).save(admin, id, "1번 답은?", "②");
    assertThat(saved).containsEntry("saved", true);
    assertThatThrownBy(() -> controller.answers(call(null, ""))).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenOtherSiteOrBadLink_whenLinking_thenRejected() {
    // given
    var controller = controller(client);
    var good = new PcHandController.Link(50123, "s".repeat(43), PcHandCodesTest.CHALLENGE);
    var other = new MockHttpServletRequest();
    other.addHeader("Origin", "https://evil.example");
    var same = new MockHttpServletRequest();
    same.addHeader("Origin", "https://feel2real.co.kr");

    // when / then
    assertThatThrownBy(() -> controller.link(admin, good, other)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> controller.link(admin, new PcHandController.Link(80, "s".repeat(43), PcHandCodesTest.CHALLENGE), same))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> controller.link(admin, null, same)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenPcKey_whenSendingARecording_thenOnlyTheTextComesBack() throws Exception {
    // given
    when(dictation.transcribe(any(), org.mockito.ArgumentMatchers.eq("audio/wav"))).thenReturn("메모장 열어 줘");
    var request = call(key(admin), "RIFF");
    request.setContentType("audio/wav");
    // when / then
    assertThat(controller(client).dictation(request).getBody()).containsOnly(java.util.Map.entry("text", "메모장 열어 줘"));
    assertThatThrownBy(() -> controller(client).dictation(call(null, "RIFF"))).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenUnknownCode_whenExchanging_thenUnauthorized() {
    // given / when / then
    assertThat(controller(client).token(new PcHandController.Exchange("nope", "v")).getStatusCode().value()).isEqualTo(401);
    assertThat(controller(client).token(null).getStatusCode().value()).isEqualTo(401);
  }

  @Test
  void givenPageWithoutLink_whenOpened_thenShowsHintInsteadOfButton() {
    // given
    var model = new ConcurrentModel();
    // when
    String view = controller(client).page(null, null, null, new MockHttpServletResponse(), model);
    // then
    assertThat(view).isEqualTo("codi_pc");
    assertThat(model.getAttribute("ready")).isEqualTo(false);
  }

  @Test
  void givenPcKey_whenAskingBrain_thenServerModelIsUsedAndStreamPassesUnchanged() throws Exception {
    // given
    var response = new MockHttpServletResponse();

    // when
    controller(client).messages(call(key(admin), BODY), response);

    // then
    assertThat(response.getStatus()).isEqualTo(200);
    assertThat(response.getContentType()).startsWith("text/event-stream");
    assertThat(new String(response.getContentAsByteArray(), StandardCharsets.UTF_8)).isEqualTo(STREAM);
    JsonNode sent = seen.get();
    assertThat(sent.path("model").asText()).isEqualTo("server-model");
    assertThat(sent.path("stream").asBoolean()).isTrue();
    assertThat(sent.path("output_config").path("effort").asText()).isEqualTo("low");
    assertThat(sent.path("new_field").path("a").asInt()).isEqualTo(1);
    assertThat(sent.path("system").get(0).path("cache_control").path("ttl").asText()).isEqualTo("1h");
    assertThat(sent.path("messages").get(0).path("content").get(0).path("text").asText()).isEqualTo("메모장 열어 줘");
    assertThat(beta.get()).isEqualTo("some-beta-2026-01-01");
  }

  @Test
  void givenLoginTokenOrTutorOrChangedPassword_whenAskingBrain_thenUnauthorized() throws Exception {
    // given
    String login = PcHandController.KEY_PREFIX + tokens.issue(1L, "boss", "ADMIN", "stamp");
    String tutor = key(new AuthenticatedPrincipal(2L, "t", "TUTOR"));
    var old = new AuthenticatedPrincipal(1L, "boss", "ADMIN", "old-password");
    when(validator.isValid(old)).thenReturn(false);

    // when / then
    for (String bearer : new String[] {null, "garbage", login, tutor, key(old)}) {
      var response = new MockHttpServletResponse();
      controller(client).messages(call(bearer, BODY), response);
      assertThat(response.getStatus()).isEqualTo(401);
    }
    assertThat(seen.get()).isNull();
  }

  @Test
  void givenAiOffOrBrokenBody_whenAskingBrain_thenClearError() throws Exception {
    // given
    var off = new MockHttpServletResponse();
    var broken = new MockHttpServletResponse();
    // when
    controller(null).messages(call(key(admin), BODY), off);
    controller(client).messages(call(key(admin), "{not json"), broken);
    // then
    assertThat(off.getStatus()).isEqualTo(503);
    assertThat(broken.getStatus()).isEqualTo(400);
  }

  @Test
  void givenModelRefuses_whenAskingBrain_thenStatusPassesButServerKeyProblemIsNotALoginProblem() throws Exception {
    // given
    answer = "{\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"busy\"}}";
    status = 529;
    var busy = new MockHttpServletResponse();
    var badKey = new MockHttpServletResponse();
    // when
    controller(client).messages(call(key(admin), BODY), busy);
    status = 401;
    controller(client).messages(call(key(admin), BODY), badKey);
    // then
    assertThat(busy.getStatus()).isEqualTo(529);
    assertThat(busy.getContentAsString()).contains("overloaded_error");
    assertThat(badKey.getStatus()).isEqualTo(503);
  }

  @Test
  void givenStreamInSmallPieces_whenCounting_thenOnlyTokenNumbersAreKept() {
    // given
    var usage = new PcHandUsage();
    byte[] bytes = STREAM.getBytes(StandardCharsets.UTF_8);
    // when
    for (byte b : bytes) usage.accept(new byte[] {b}, 1);
    usage.finish();
    // then
    assertThat(List.of(usage.input, usage.cacheRead, usage.output, usage.cacheWrite)).containsExactly(12L, 900L, 34L, 0L);
  }
}
