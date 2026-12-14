package f2r.tutor_solution.private_tutor_solution_back.domain.thinq;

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
  final CodiAppAccess access = mock();
  final LgThinQClient api = mock();
  final AuthenticatedPrincipal owner = mock();
  final String pat = "synthetic-pilot-key";
  final f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService vault = mock();
  final LgThinQ service = new LgThinQ(access, api, vault);

  @BeforeEach
  void givenRobot() {
    when(access.enabledAcademy(owner)).thenReturn(12L);
    when(vault.openLgKey(any())).thenAnswer(inv -> pat.getBytes(java.nio.charset.StandardCharsets.UTF_8));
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

  JsonNode args(String command) {
    return json.valueToTree(
        Map.of("deviceId", "demo", "command", command, "ownerRequest", "학원 청소기 청소 시작해 줘"));
  }

  @Test
  void givenVaultPat_whenListingAndReading_thenOnlySafeStateIsReturned(CapturedOutput logs) {
    assertThat(service.allowed(owner)).isTrue();
    assertThat(service.call(owner,"lg_devices",args("START")).toString()).contains("연습 청소기").doesNotContain(pat);
    assertThat(service.call(owner,"lg_status",args("START")).toString()).contains("충전 중", "85").doesNotContain(pat);
    assertThat(logs.getAll()).doesNotContain(pat);
  }

  @Test
  void givenEmptyVault_whenAskedToClean_thenNoRequestIsMade() {
    when(vault.openLgKey(any())).thenReturn(null);
    assertThat(service.call(owner,"lg_control",args("START")).toString())
        .contains("설정에서 LG 열쇠를 붙여 넣어 주세요", "/codi/settings#lg-thinq");
    verifyNoInteractions(api);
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
    when(access.enabledAcademy(owner)).thenReturn(8L);
    assertThat(service.allowed(owner)).isFalse();
    for (String tool : LgThinQ.TOOLS) {
      var forged = json.createObjectNode().put("academyId",12).put("deviceId","demo").put("command","START");
      assertThatThrownBy(() -> service.call(owner,tool,forged))
          .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }
    verifyNoInteractions(api, vault);
  }

  @Test
  void givenSupportedCommand_whenRequested_thenCallsControlOnce() {
    assertThat(service.call(owner, "lg_control", args("START")).toString())
        .contains("accepted=true");
    verify(api).request(pat, "devices/demo/control", "START");
  }

  @Test
  void givenUnsupportedCommand_whenRequested_thenNoControl() {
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
