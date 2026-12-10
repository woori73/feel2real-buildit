package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemories;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/** 개인 비서(학원 업무 공간 없음) 대화의 F2R 도구: 학원 도구는 목록에도 호출에도 없다. */
class CodiAgentMcpPersonalTest {
  final McpOAuth oauth = mock(McpOAuth.class);
  final McpGateway gateway = mock(McpGateway.class);
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final JsonMapper json = JsonMapper.builder().build();
  final AuthenticatedPrincipal member = new AuthenticatedPrincipal(70L, "member", "STUDENT");
  final CodiAgentMcp bridge = new CodiAgentMcp(oauth, gateway, access, json, Clock.systemUTC());

  @Test
  void givenPersonalUser_whenListingTools_thenOnlyPersonalToolsAndNoAcademyTools() {
    // given
    when(access.requireWorkspace(member)).thenReturn(CodiAppAccess.PERSONAL);
    when(gateway.tools(any())).thenReturn(List.of(
        Map.of("name", "f2r_student_search"), Map.of("name", "f2r_tuition_status"),
        Map.of("name", "admissions_search"), Map.of("name", "get_final_context")));
    try (var turn = bridge.openPersonal(member)) {
      // when
      var names = bridge.tools(turn, bridge.identity(turn)).stream().map(t -> t.get("name")).toList();
      // then
      assertThat(names).containsExactlyInAnyOrder("admissions_search", CodiMemories.TOOL);
      assertThat(turn.isPersonal()).isTrue();
    }
  }

  @Test
  void givenPersonalUser_whenModelCallsAcademyTool_thenForbiddenAndGatewayNeverRuns() throws Exception {
    // given
    when(access.requireWorkspace(member)).thenReturn(CodiAppAccess.PERSONAL);
    try (var turn = bridge.openPersonal(member)) {
      for (String academyTool : List.of("f2r_student_search", "f2r_attendance_mark", "f2r_tuition_status", "f2r_confirm")) {
        // when / then
        assertThatThrownBy(() -> bridge.callForModel(turn, academyTool, json.createObjectNode()))
            .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(403));
      }
      assertThatThrownBy(() -> bridge.wikiCall(turn, bridge.identity(turn), "get_final_context", json.createObjectNode()))
          .isInstanceOf(ResponseStatusException.class);
    }
    verify(gateway, never()).execute(any(), anyString(), any());
  }

  @Test
  void givenUserWithAcademyWorkspace_whenOpeningPersonalTurn_thenRefused() {
    // given: 학원 업무 공간이 있는 원장은 개인 턴으로 학원 grant를 우회할 수 없다.
    var owner = new AuthenticatedPrincipal(1L, "owner", "TUTOR");
    when(access.requireWorkspace(owner)).thenReturn(12L);
    // when / then
    assertThatThrownBy(() -> bridge.openPersonal(owner)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenPersonalUser_whenApprovingNonMemoryDecision_thenForbidden() {
    // given
    var decision = new CodiAgentMcp.Decision("one", null, "f2r_attendance_mark", json.createObjectNode(), "출결");
    // when / then
    assertThatThrownBy(() -> bridge.approve(member, CodiAppAccess.PERSONAL, null, decision))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(403));
    verifyNoInteractions(gateway);
  }

  @Test
  void givenPersonalIdentity_whenAudited_thenUsesPerUserInternalIdNotAnOAuthGrant() {
    // given
    when(access.requireWorkspace(member)).thenReturn(CodiAppAccess.PERSONAL);
    try (var turn = bridge.openPersonal(member)) {
      // when
      var identity = bridge.identity(turn);
      // then
      assertThat(identity.grantId()).isEqualTo(CodiAgentMcp.PERSONAL_GRANT_PREFIX + "70");
      assertThat(identity.principal().codiAcademyId()).isNull();
      assertThat(identity.scopes()).isEqualTo(Set.of(McpOAuth.COORD_DRAFT));
    }
  }
}
