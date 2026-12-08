package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.LgThinQ;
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
}
