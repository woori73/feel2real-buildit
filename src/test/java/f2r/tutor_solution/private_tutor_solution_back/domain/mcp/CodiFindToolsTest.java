package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/** 코디 입구를 가볍게(2026-12-14): 핵심 도구만 늘 보내고 나머지는 f2r_find_tools로 찾아 그 턴에 붙인다. */
class CodiFindToolsTest {
  final McpOAuth oauth = mock(McpOAuth.class);
  final McpGateway gateway = mock(McpGateway.class);
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final JsonMapper json = JsonMapper.builder().build();
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(1L, "owner", "TUTOR");
  final CodiAgentMcp bridge = new CodiAgentMcp(oauth, gateway, access, json, Clock.systemUTC());
  final McpOAuth.Identity scoped =
      new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), Set.of(McpOAuth.COORD_DRAFT));

  /** 실제 F2R 도구 목록(이름·설명·제목)을 이 연결의 도구로 준다. */
  void givenRealToolCatalogForAcademy12() {
    when(oauth.refreshTicketIdentity("grant")).thenReturn(new McpOAuth.Identity("grant", owner, Set.of(McpOAuth.COORD_DRAFT)));
    when(access.requireAcademy(owner)).thenReturn(12L);
    var everything = mock(McpOAuth.class);
    when(everything.scopeAllowed(anyString())).thenReturn(true);
    var catalog = new McpGateway(null, everything, null, null, json, null, mock(McpRateLimit.class)).tools();
    when(gateway.tools(scoped)).thenReturn(catalog);
  }

  @Test
  void givenAttendanceWord_whenFindingTools_thenAttendanceMarkIsReturnedWithItsSchema() {
    // given
    givenRealToolCatalogForAcademy12();
    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var found = bridge.findTools(turn, "출석", List.of());

      // then
      @SuppressWarnings("unchecked")
      var tools = (List<Map<String, Object>>) found.get("tools");
      assertThat(tools).hasSizeLessThanOrEqualTo(CodiAgentMcp.FIND_LIMIT)
          .extracting(t -> t.get("name")).contains("f2r_attendance_mark");
      var mark = tools.stream().filter(t -> "f2r_attendance_mark".equals(t.get("name"))).findFirst().orElseThrow();
      assertThat(mark).containsKeys("description", "inputSchema");
    }
  }

  @Test
  void givenAnOwnerTurn_whenNothingWasSearched_thenPhoneToolsAreAlreadyVisible() throws Exception {
    // given
    givenRealToolCatalogForAcademy12();
    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var visible = turn.visibleTools();

      // then: 휴대폰 앱 카드(phone_action)는 찾기 없이 늘 보이고, 핵심 목록에 휴대폰 도우미 도구가 들어 있다
      assertThat(visible.get(CodiAgentMcp.LOCAL_TOOLS)).contains("phone_action");
      assertThat(CodiAgentMcp.CORE_TOOLS).contains(CodiAgentMcp.PHONE_TASK, CodiAgentMcp.PHONE_SCREEN_READ,
          CodiAgentMcp.PHONE_ASK_ASSISTANT);
    }
  }

  @Test
  void givenAFoundTool_whenModelCallsItInTheSameTurn_thenItIsVisibleAndRunsAsADraftCard() throws Exception {
    // given
    givenRealToolCatalogForAcademy12();
    try (var turn = bridge.open(owner, 12, "grant")) {
      assertThat(turn.visibleTools().get(CodiAgentMcp.F2R_SERVER)).doesNotContain("f2r_attendance_mark");

      // when
      bridge.findTools(turn, "출석", List.of());
      var args = json.createObjectNode().put("studentId", 7).put("eventType", "CHECK_IN");
      when(gateway.execute(scoped, "f2r_attendance_mark", args))
          .thenReturn(Map.of("jobId", "job-1", "planHash", "hash-1", "summary", "가○ · 등원"));
      bridge.call(turn, "f2r_attendance_mark", args);

      // then: 같은 턴에 보이는 도구가 되고, 부르면 초안을 만들어 승인 카드로 올라간다
      assertThat(turn.visibleTools().get(CodiAgentMcp.F2R_SERVER)).contains("f2r_attendance_mark");
      assertThat(turn.decisions()).extracting(CodiAgentMcp.Decision::tool).containsExactly("f2r_confirm");
    }
  }

  @Test
  void givenOwnerOfAcademy12_whenReachingForAcademy99_thenNoTurnAndFoundToolsStillRunAsAcademy12() throws Exception {
    // given
    givenRealToolCatalogForAcademy12();

    // when / then: 다른 학원으로는 턴을 열 수 없다(도구 찾기도 할 수 없다)
    assertThatThrownBy(() -> bridge.open(owner, 99, "grant")).isInstanceOf(ResponseStatusException.class);

    // when: 찾은 도구에 다른 학원 번호를 넣어 불러도
    try (var turn = bridge.open(owner, 12, "grant")) {
      bridge.findTools(turn, "출석 조회", List.of());
      var args = json.createObjectNode().put("academyId", 99).put("date", "2026-12-14");
      when(gateway.execute(any(), eq("f2r_attendance_check"), any())).thenReturn(Map.of("rows", List.of()));
      bridge.call(turn, "f2r_attendance_check", args);

      // then: 실행은 턴의 학원(12) 신원으로만 간다
      verify(gateway).execute(scoped, "f2r_attendance_check", args);
      verify(gateway, never()).execute(argThat(i -> i != null && !scoped.equals(i)), anyString(), any());
    }
  }

  @Test
  void givenClosedTurn_whenFindingTools_thenRejected() {
    // given
    givenRealToolCatalogForAcademy12();
    var turn = bridge.open(owner, 12, "grant");
    turn.close();

    // when / then
    assertThatThrownBy(() -> bridge.findTools(turn, "출석", List.of())).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenCodiTurn_whenCountingCoreTools_thenAtMostSixteenWithTheFindTool() {
    // given: 핵심 도구 + f2r_find_tools + 웹 검색·웹 읽기
    int sentEveryTurn = CodiAgentMcp.CORE_TOOLS.size() + 1 + 2;

    // when / then
    assertThat(sentEveryTurn).isLessThanOrEqualTo(16);
    assertThat(CodiAgentMcp.CORE_TOOLS).doesNotContain(CodiAgentMcp.FIND_TOOLS).doesNotHaveDuplicates();
  }

  @Test
  void givenRealCatalog_whenOpeningATurn_thenOnlyCoreToolsPresentInTheConnectionAreVisible() {
    // given
    givenRealToolCatalogForAcademy12();
    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var visible = turn.visibleTools();

      // then
      assertThat(visible.get(CodiAgentMcp.F2R_SERVER)).isSubsetOf(CodiAgentMcp.CORE_TOOLS)
          .contains(McpAssistantRoomTools.READ, McpAssistantRoomTools.POST);
      assertThat(visible.get(CodiAgentMcp.WIKI_SERVER)).isEmpty();
      assertThat(visible.get(CodiAgentMcp.LOCAL_TOOLS)).containsExactly("phone_action");
    }
  }

  @Test
  void givenFoundTool_whenReturned_thenFullDescriptionIsKept() {
    // given: 실제 F2R 도구 목록(설명이 여러 문장인 출결 초안 도구)
    givenRealToolCatalogForAcademy12();
    String full = String.valueOf(gateway.tools(scoped).stream()
        .filter(t -> "f2r_attendance_mark".equals(t.get("name"))).findFirst().orElseThrow().get("description"));
    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var found = bridge.findTools(turn, "출석", List.of());

      // then: 설명을 줄이지 않고 외부 커넥터와 같은 전문을 준다(2026-12-14 제한 철거)
      @SuppressWarnings("unchecked")
      var tools = (List<Map<String, Object>>) found.get("tools");
      var mark = tools.stream().filter(t -> "f2r_attendance_mark".equals(t.get("name"))).findFirst().orElseThrow();
      assertThat(mark.get("description")).isEqualTo(full);
    }
  }
}
