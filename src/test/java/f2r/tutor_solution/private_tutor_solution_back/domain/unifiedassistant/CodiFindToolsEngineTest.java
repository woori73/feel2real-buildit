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

/** 두 엔진(Claude·ChatGPT)이 보내는 도구: 핵심 도구 + f2r_find_tools, 찾은 도구는 같은 턴의 다음 요청부터 켜진다. */
class CodiFindToolsEngineTest {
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
        Map.of("name", "assistant_room_post", "description", "비서방에 글을 올립니다.", "inputSchema", Map.of("type", "object")),
        Map.of("name", "f2r_attendance_mark", "title", "출석·출결 기록 초안", "description", "출결 기록 초안을 만듭니다.",
            "inputSchema", Map.of("type", "object")),
        Map.of("name", "f2r_tuition_status", "description", "월별 수납 현황을 봅니다.", "inputSchema", Map.of("type", "object"))));
    return bridge.open(owner, 12, "grant");
  }

  static List<String> enabled(com.anthropic.models.beta.messages.BetaToolUnion toolset) {
    var configs = toolset.asMcpToolset().configs().orElseThrow()._additionalProperties();
    return List.copyOf(configs.keySet());
  }

  @Test
  void givenAcademyTurn_whenBuildingClaudeTools_thenOnlyCoreFindAndPhoneToolsAreSent() {
    // given
    try (var turn = openTurn()) {
      // when
      var tools = CodiMessages.tools(turn);

      // then: 웹 검색·웹 읽기·f2r_find_tools·F2R 묶음(핵심 도구만 켬), 12개 이하
      var f2r = tools.stream().filter(t -> t.isMcpToolset()).toList();
      assertThat(f2r).hasSize(1);
      assertThat(enabled(f2r.getFirst())).containsExactly("assistant_room_read", "assistant_room_post");
      assertThat(f2r.getFirst().asMcpToolset().defaultConfig().orElseThrow().enabled()).contains(false);
      assertThat(tools.stream().filter(t -> t.isBetaTool()).map(t -> t.asBetaTool().name()))
          .containsExactly(CodiAgentMcp.FIND_TOOLS, "phone_action");
      assertThat(tools.size() - 1 + enabled(f2r.getFirst()).size()).isLessThanOrEqualTo(12);
    }
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenFindToolsCall_whenNextRequestIsBuilt_thenTheFoundToolIsEnabledForBothEngines() {
    // given
    try (var turn = openTurn()) {
      // when: 모델이 f2r_find_tools {query: 출석}을 부르면
      turn.findTools("출석", List.of(CodiPhoneAction.definition()));

      // then: Claude 묶음과 ChatGPT allowed_tools에 같은 턴 안에서 켜진다
      var claude = CodiMessages.tools(turn).stream().filter(t -> t.isMcpToolset()).findFirst().orElseThrow();
      assertThat(enabled(claude)).contains("f2r_attendance_mark").doesNotContain("f2r_tuition_status");
      var chatGpt = CodiChatGpt.tools(turn).stream().filter(t -> "mcp".equals(t.get("type"))).findFirst().orElseThrow();
      assertThat((List<Object>) chatGpt.get("allowed_tools")).contains((Object) "f2r_attendance_mark").doesNotContain((Object) "f2r_tuition_status");
    }
  }

  @Test
  void givenPhoneWord_whenFound_thenPhoneActionIsAddedAsALocalTool() {
    // given
    try (var turn = openTurn()) {
      // when
      turn.findTools("카카오톡 알람", List.of(CodiPhoneAction.definition()));

      // then
      assertThat(CodiMessages.tools(turn).stream().filter(t -> t.isBetaTool()).map(t -> t.asBetaTool().name()))
          .contains(CodiPhoneAction.TOOL);
      assertThat(CodiChatGpt.tools(turn)).contains(CodiChatGpt.PHONE_FUNCTION);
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
