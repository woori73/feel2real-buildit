package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CodiAgentMcpTest {
  final McpOAuth oauth = mock(McpOAuth.class);
  final McpGateway gateway = mock(McpGateway.class);
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final JsonMapper json = JsonMapper.builder().build();
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(1L, "owner", "TUTOR");
  final CodiAgentMcp bridge = new CodiAgentMcp(oauth, gateway, access, json, Clock.systemUTC());

  @Test
  void givenGrantedTools_whenModelRequestsRecord_thenOnlyHumanCanExecuteAndBearerExpiresAtEnd()
      throws Exception {
    var id = new McpOAuth.Identity("grant", owner, Set.of("coord:draft"));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(id);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), id.scopes());
    when(gateway.tools(scoped))
        .thenReturn(List.of(Map.of("name", "f2r_confirm"), Map.of("name", "f2r_attendance_mark")));
    var args = json.createObjectNode().put("studentId", 46);
    var confirm = json.createObjectNode().put("jobId", "test-job").put("planHash", "test-plan");
    when(gateway.execute(scoped, "f2r_attendance_mark", args))
        .thenReturn(Map.of("summary", "등원", "jobId", "test-job", "planHash", "test-plan"));
    String bearer;
    try (var turn = bridge.open(owner, 12, "grant")) {
      bearer = "Bearer " + turn.bearer();
      assertThat(bridge.lookup(bearer)).isSameAs(turn);
      bridge.call(turn, "f2r_attendance_mark", args);
      bridge.call(turn, "f2r_confirm", confirm);
      verify(gateway, never()).execute(scoped, "f2r_confirm", confirm);
      assertThat(turn.decisions()).hasSize(1);
      bridge.approve(owner, 12, "grant", turn.decisions().getFirst());
      verify(gateway).execute(scoped, "f2r_confirm", confirm);
    }
    assertThatThrownBy(() -> bridge.lookup(bearer)).hasMessageContaining("401");
  }

  @Test
  void givenLiveTurn_whenTransportAuthenticates_thenPreserveGrantScopesAndRejectAfterClose() {
    var scopes = Set.of("coord:draft", "parent-notice:draft");
    when(oauth.refreshTicketIdentity("grant")).thenReturn(new McpOAuth.Identity("grant", owner, scopes));
    when(access.requireAcademy(owner)).thenReturn(12L);
    var turn = bridge.open(owner, 12L, "grant");
    String header = "Bearer " + turn.bearer();
    try (turn) {
      var caller = McpRequestIdentity.resolve(oauth, bridge, header, "filter");
      assertThat(caller.turn()).isSameAs(turn);
      assertThat(caller.identity().scopes()).isEqualTo(scopes);
    }
    assertThatThrownBy(() -> McpRequestIdentity.resolve(oauth, bridge, header, "controller"))
        .hasMessageContaining("401");
    verify(oauth, never()).authenticate(anyString());
  }

  @Test
  void givenGradingResultWithCard_whenToolReturnsDraft_thenKeepExactlyOneOwnerApproval() throws Exception {
    var id = new McpOAuth.Identity("grant", owner, Set.of("coord:draft"));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(id);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), id.scopes());
    when(gateway.tools(scoped)).thenReturn(List.of(Map.of("name", "f2r_grading_save"),
        Map.of("name", "f2r_confirm")));
    var args = json.createObjectNode().put("gradingId", 1);
    var saved = new McpCodiApps.Result(Map.of("jobId", "job", "planHash", "hash",
        "summary", Map.of("title", "가명 채점 결과")), Map.of());
    when(gateway.execute(scoped, "f2r_grading_save", args)).thenReturn(saved);
    try (var turn = bridge.open(owner, 12, "grant")) {
      assertThat(bridge.call(turn, "f2r_grading_save", args)).isSameAs(saved);
      assertThat(turn.decisions()).singleElement().satisfies(card -> {
        assertThat(card.tool()).isEqualTo("f2r_confirm");
        assertThat(card.summary()).isEqualTo("가명 채점 결과");
      });
      verify(gateway, never()).execute(eq(scoped), eq("f2r_confirm"), any());
    }
  }

  @Test
  void givenOrdinaryAccessToken_whenTransportAuthenticates_thenUseExistingOAuthValidator() {
    var granted = new McpOAuth.Identity("grant", owner, Set.of("coord:draft"));
    when(oauth.authenticate("Bearer opaque")).thenReturn(granted);
    var caller = McpRequestIdentity.resolve(oauth, bridge, "Bearer opaque", "filter");
    assertThat(caller.identity()).isSameAs(granted);
    assertThat(caller.turn()).isNull();
  }

  @Test
  void givenGrantOfAnotherOwner_whenOpeningTurn_thenNoToolsAreAvailable() {
    when(oauth.refreshTicketIdentity("other"))
        .thenReturn(
            new McpOAuth.Identity(
                "other", new AuthenticatedPrincipal(3L, "other", "ADMIN"), Set.of()));
    assertThatThrownBy(() -> bridge.open(owner, 12, "other")).hasMessageContaining("403");
    verifyNoInteractions(gateway);
  }
}
