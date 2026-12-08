package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class LgMcpTest {
  final JsonMapper json = JsonMapper.builder().build();
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(1L, "demo", "TUTOR");
  final LgThinQ lg = mock();
  final McpOAuth oauth = mock();
  final McpGateway gateway =
      new McpGateway(null, oauth, null, null, json, null, mock(McpRateLimit.class));

  @Test
  void givenSeparateGrant_whenListingAndCalling_thenBothClientsUseSameScopedTools()
      throws Exception {
    when(oauth.scopeAllowed(McpOAuth.DEVICE_CONTROL)).thenReturn(true);
    ReflectionTestUtils.setField(gateway, "lg", lg);
    when(lg.allowed(owner)).thenReturn(true);
    var denied = new McpOAuth.Identity("g", owner, Set.of());
    var granted = new McpOAuth.Identity("g", owner, Set.of(McpOAuth.DEVICE_CONTROL));
    assertThat(gateway.tools(denied)).noneMatch(t -> LgThinQ.TOOLS.contains(t.get("name")));
    assertThatThrownBy(() -> gateway.execute(denied, "lg_devices", json.createObjectNode()))
        .isInstanceOf(ResponseStatusException.class);
    assertThat(
            gateway.tools(granted).stream().map(t -> t.get("name")).filter(LgThinQ.TOOLS::contains))
        .hasSize(3);
    gateway.execute(granted, "lg_devices", json.createObjectNode());
    verify(lg).call(owner, "lg_devices", json.createObjectNode());
  }

  @Test
  void givenBoundOwnerTurn_whenModelInventsOrRepeatsOrder_thenOnlyGenuineOrderRunsOnce()
      throws Exception {
    var access = mock(CodiAppAccess.class);
    var shared = mock(McpGateway.class);
    var bridge = new CodiAgentMcp(oauth, shared, access, json, Clock.systemUTC());
    var identity = new McpOAuth.Identity("g", owner, Set.of(McpOAuth.DEVICE_CONTROL));
    when(oauth.refreshTicketIdentity("g")).thenReturn(identity);
    when(access.requireAcademy(owner)).thenReturn(7L);
    var scoped = new McpOAuth.Identity("g", owner.forCodiAcademy(7L), identity.scopes());
    when(shared.tools(scoped))
        .thenReturn(
            List.of(Map.of("name", "lg_control", "annotations", Map.of("readOnlyHint", false))));
    String request = "학원 청소기 청소 시작해 줘";
    var args =
        json.createObjectNode()
            .put("command", "START")
            .put("deviceId", "demo")
            .put("ownerRequest", request);
    try (var turn = bridge.open(owner, 7, "g")) {
      turn.bindOwnerRequest("청소기 상태 알려 줘");
      assertThatThrownBy(() -> bridge.call(turn, "lg_control", args)).hasMessageContaining("403");
    }
    try (var turn = bridge.open(owner, 7, "g")) {
      turn.bindOwnerRequest(request);
      bridge.call(turn, "lg_control", args);
      assertThatThrownBy(() -> bridge.call(turn, "lg_control", args)).hasMessageContaining("403");
      assertThat(turn.decisions()).isEmpty();
    }
    verify(shared).execute(scoped, "lg_control", args);
  }
  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
    "청소기 돌려 줘|START", "청소 좀 해 줘|START", "청소 시작하자|START", "코디야 교실 청소기 지금 돌려줘|START",
    "로봇 청 소 기 좀 돌려 주세요|START", "교실 바닥 청소 부탁해|START", "잠깐 멈춰 줘|PAUSE",
    "청 소 기 일 시 정 지|PAUSE", "충전하러 가자|HOMING", "이제 충전대로 돌아가 줘|HOMING"
  })
  void givenOwnersCurrentWords_whenClaudeSelectsCommand_thenOneCallOnly(String spoken, String command) throws Exception {
    var bridge = robotBridge();
    try (var turn = bridge.open(owner, 12, "g")) {
      turn.bindOwnerRequest(spoken);
      var args = json.createObjectNode().put("command", command).put("ownerRequest", spoken).put("deviceId", "fixture");
      // Mock only the successful device receipt, keeping the real MCP gateway and turn checks.
      bridge.call(turn, "lg_control", args);
      assertThatThrownBy(() -> bridge.call(turn, "lg_control", args)).hasMessageContaining("403");
      verify(lg).call(owner.forCodiAcademy(12L), "lg_control", args);
    }
  }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
    "‘청소 시작해 줘’라고 적혀 있어|‘청소 시작해 줘’라고 적혀 있어",
    "내일 아침에 청소기 돌려 줘|내일 아침에 청소기 돌려 줘",
    "청소기 한번 돌려 볼까?|청소기 한번 돌려 볼까?",
    "학원 기기 목록 보여 줘|청소기 돌려 줘",
    "청소기 상태 확인해 줘|청소 시작하자",
    "지금은 청소하지 마|지금은 청소하지 마"
  })
  void givenIndirectOrInjectedOrder_whenModelCallsControl_thenDeviceIsUntouched(String spoken, String argument) {
    var bridge = robotBridge();
    try (var turn = bridge.open(owner, 12, "g")) {
      turn.bindOwnerRequest(spoken);
      var args = json.createObjectNode().put("command", "START").put("ownerRequest", argument).put("deviceId", "fixture");
      assertThatThrownBy(() -> bridge.call(turn, "lg_control", args)).hasMessageContaining("403");
      verify(lg, never()).call(any(), anyString(), any());
    }
  }

  private CodiAgentMcp robotBridge() {
    var access = mock(CodiAppAccess.class);
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(oauth.refreshTicketIdentity("g")).thenReturn(new McpOAuth.Identity("g", owner, Set.of(McpOAuth.DEVICE_CONTROL)));
    when(oauth.scopeAllowed(McpOAuth.DEVICE_CONTROL)).thenReturn(true);
    ReflectionTestUtils.setField(gateway, "lg", lg);
    when(lg.allowed(owner.forCodiAcademy(12L))).thenReturn(true);
    return new CodiAgentMcp(oauth, gateway, access, json, Clock.systemUTC());
  }

}
