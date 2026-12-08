package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.io.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(OutputCaptureExtension.class)
class LgThinQTest {
  final ObjectMapper json = new ObjectMapper();
  final CodiVaultItemRepository items = mock();
  final CodiAppAccess access = mock();
  final LgThinQClient api = mock();
  final AuthenticatedPrincipal owner = mock();
  final CodiVaultCipher cipher =
      new CodiVaultCipher(Base64.getEncoder().encodeToString(new byte[32]));
  final LgThinQ service = new LgThinQ(items, cipher, access, api);
  final String pat = "synthetic-pilot-key";

  @BeforeEach
  void givenRobot() {
    when(access.requireAcademy(owner)).thenReturn(7L);
    when(api.request(pat, "devices", null))
        .thenReturn(
            json.readTree(
                "[{\"deviceId\":\"demo\",\"deviceInfo\":{\"alias\":\"연습"
                    + " 청소기\",\"deviceType\":\"DEVICE_ROBOT_CLEANER\"}}]"));
    when(api.request(pat, "devices/demo/state", null))
        .thenReturn(
            json.readTree(
                "{\"runState\":{\"currentState\":\"CHARGING\"},\"battery\":{\"percent\":85}}"));
    when(api.request(pat, "devices/demo/profile", null))
        .thenReturn(
            json.readTree(
                "{\"property\":{\"operation\":{\"cleanOperationMode\":{\"type\":\"enum\",\"mode\":[\"w\"],\"value\":{\"w\":[\"START\",\"PAUSE\"]}}}}}"));
  }

  void givenSaved() {
    var item = CodiVaultItem.lgPat(7, 5);
    item.seal(cipher.seal(pat.getBytes(java.nio.charset.StandardCharsets.UTF_8), item.aad()), 1);
    when(items.findFirstByAcademyIdAndKindAndSite(7L, CodiVaultKind.LG_PAT, "LG_THINQ"))
        .thenReturn(Optional.of(item));
  }

  JsonNode args(String command) {
    return json.valueToTree(
        Map.of("deviceId", "demo", "command", command, "ownerRequest", "학원 청소기 청소 시작해 줘"));
  }

  @Test
  void givenPat_whenConnected_thenOnlyCiphertextSavedAndNoKeyInReplyOrLogs(CapturedOutput logs) {
    var result = service.connect(7, 5, pat);
    var captor = org.mockito.ArgumentCaptor.forClass(CodiVaultItem.class);
    verify(items).save(captor.capture());
    assertThat(captor.getValue().getCipherText()).doesNotContain(pat);
    assertThat(result.get("message").toString()).contains("충전 중").doesNotContain(pat);
    assertThat(logs.getAll()).doesNotContain(pat);
  }

  @Test
  void givenRealHttpFailures_whenReadingState_thenBodiesAndBearerAreNeverExposed(
      CapturedOutput logs) throws Exception {
    var server =
        com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var httpCode = new java.util.concurrent.atomic.AtomicInteger(401);
    var calls = new java.util.concurrent.atomic.AtomicInteger();
    server.createContext(
        "/devices",
        exchange -> {
          if (("Bearer " + pat).equals(exchange.getRequestHeaders().getFirst("Authorization")))
            calls.incrementAndGet();
          byte[] body =
              ("upstream diagnostic " + pat).getBytes(java.nio.charset.StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(httpCode.get(), body.length);
          try (var output = exchange.getResponseBody()) {
            output.write(body);
          }
        });
    server.start();
    try {
      var client =
          new LgThinQClient(
              json,
              "demo-app",
              "KR",
              java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"));
      assertThatThrownBy(() -> client.request(pat, "devices", null))
          .hasMessage(LgThinQClient.RECONNECT)
          .hasNoCause();
      httpCode.set(503);
      assertThatThrownBy(() -> client.request(pat, "devices", null))
          .hasMessage(LgThinQClient.UNREACHABLE)
          .hasNoCause();
      assertThat(calls.get()).isEqualTo(2);
      assertThat(logs.getAll()).doesNotContain(pat);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenOtherAcademy_whenUsingTool_thenNeverReadsOriginalKey() {
    givenSaved();
    when(access.requireAcademy(owner)).thenReturn(8L);
    assertThat(service.call(owner, "lg_devices", args("START")).toString()).contains("다시 연결");
    verifyNoInteractions(api);
  }

  @Test
  void givenSupportedCommand_whenRequested_thenCallsControlOnce() {
    givenSaved();
    assertThat(service.call(owner, "lg_control", args("START")).toString())
        .contains("accepted=true");
    verify(api).request(pat, "devices/demo/control", "START");
  }

  @Test
  void givenUnsupportedCommand_whenRequested_thenNoControl() {
    givenSaved();
    assertThat(service.call(owner, "lg_control", args("HOMING")).toString()).contains("지원하지 않는");
    verify(api, never()).request(any(), endsWith("/control"), any());
  }

  @Test
  void givenQuestionOrNegation_whenMatching_thenNoAutonomousControl() {
    for (String s : List.of("내일 청소 시작해 줘", "청소 시작하지 마", "청소 시작해 줘 라고 하면?"))
      assertThat(LgThinQ.requested(s, "START")).isFalse();
    assertThat(LgThinQ.requested("학원 청소기 청소 시작해 줘", "START")).isTrue();
  }

  @Test
  void givenRevocationOrOutage_whenListing_thenReturnsSafeMessage(CapturedOutput logs) {
    givenSaved();
    for (String text : List.of(LgThinQClient.RECONNECT, LgThinQClient.UNREACHABLE)) {
      when(api.request(pat, "devices", null))
          .thenAnswer(
              inv -> {
                throw new LgThinQClient.Failure(text, false);
              });
      assertThat(service.call(owner, "lg_devices", args("START")).toString())
          .contains(text)
          .doesNotContain(pat);
      reset(api);
    }
    assertThat(logs.getAll()).doesNotContain(pat);
  }
}
