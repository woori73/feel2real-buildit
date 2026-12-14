package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiTurnFixture;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpGateway;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** 두 엔진(Claude·ChatGPT)이 매 턴 보내는 도구: 이 연결의 도구 전부 + phone_action(Claude 앱처럼, 찾기 단계 없음). */
class CodiAllToolsEngineTest {
  final McpOAuth oauth = mock(McpOAuth.class);
  final McpGateway gateway = mock(McpGateway.class);
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(1L, "owner", "TUTOR");
  final CodiAgentMcp bridge = new CodiAgentMcp(oauth, gateway, access, JsonMapper.builder().build(), Clock.systemUTC());

  CodiAgentMcp.Turn openTurn() {
    CodiTurnFixture.grant(oauth, "grant", owner);
    when(oauth.resource()).thenReturn("https://f2r.invalid/mcp");
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(gateway.tools(any())).thenReturn(List.of(
        Map.of("name", "assistant_room_read", "description", "비서방 글을 읽습니다.", "inputSchema", Map.of("type", "object")),
        Map.of("name", "f2r_attendance_mark", "description", "출결 기록 초안을 만듭니다.", "inputSchema", Map.of("type", "object")),
        Map.of("name", "f2r_tuition_status", "description", "월별 수납 현황을 봅니다.", "inputSchema", Map.of("type", "object"))));
    return bridge.open(owner, 12, "grant");
  }

  @Test
  void givenAcademyTurn_whenBuildingClaudeTools_thenWholeF2rToolsetAndPhoneActionAreSent() {
    // given
    try (var turn = openTurn()) {
      // when
      var tools = CodiMessages.tools(turn);

      // then: 웹 검색·웹 읽기·phone_action·F2R 묶음(전부 켬, 마지막에 캐시 지점)
      var toolsets = tools.stream().filter(t -> t.isMcpToolset()).toList();
      assertThat(toolsets).hasSize(1);
      assertThat(toolsets.getFirst().asMcpToolset().defaultConfig().orElseThrow().enabled()).contains(true);
      assertThat(tools.getLast().asMcpToolset().cacheControl()).isPresent();
      assertThat(tools.stream().filter(t -> t.isBetaTool()).map(t -> t.asBetaTool().name())).containsExactly(CodiPhoneAction.TOOL);
      assertThat(tools.toString()).doesNotContain("f2r_find_tools");
    }
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenAcademyTurn_whenBuildingChatGptTools_thenEveryListedToolIsAllowedAndPhoneActionIsLast() {
    // given
    try (var turn = openTurn()) {
      // when
      var tools = CodiChatGpt.tools(turn);

      // then
      var f2r = tools.stream().filter(t -> "mcp".equals(t.get("type"))).findFirst().orElseThrow();
      assertThat((List<Object>) f2r.get("allowed_tools"))
          .containsExactly("assistant_room_read", "f2r_attendance_mark", "f2r_tuition_status");
      assertThat(tools.getLast()).isEqualTo(CodiChatGpt.PHONE_FUNCTION);
      assertThat(tools.toString()).doesNotContain("f2r_find_tools");
    }
  }

  @Test
  void givenPersonalTurn_whenBuildingTools_thenWebAndPhoneOnly() {
    // given / when
    var claude = CodiMessages.tools(null);
    var chatGpt = CodiChatGpt.tools(null);

    // then
    assertThat(claude).hasSize(3);
    assertThat(chatGpt).containsExactly(Map.of("type", "web_search"), CodiChatGpt.PHONE_FUNCTION);
  }
}
