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

/** 코디는 Claude 앱처럼(2026-12-14 원장 지시): 이 연결의 F2R 도구 전부 + 내신 Wiki 도구 전부 + phone_action을 매 턴 보인다. 찾기 단계는 없다. */
class CodiVisibleToolsTest {
  final McpOAuth oauth = mock(McpOAuth.class);
  final McpGateway gateway = mock(McpGateway.class);
  final CodiAppAccess access = mock(CodiAppAccess.class);
  final JsonMapper json = JsonMapper.builder().build();
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(1L, "owner", "TUTOR");
  final CodiAgentMcp bridge = new CodiAgentMcp(oauth, gateway, access, json, Clock.systemUTC());
  final McpOAuth.Identity scoped =
      new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), Set.of(McpOAuth.COORD_DRAFT));
  List<Map<String, Object>> catalog;

  /** 실제 F2R 도구 목록을 학원 12 연결의 도구로 준다. */
  void givenRealToolCatalogForAcademy12() {
    when(oauth.refreshTicketIdentity("grant")).thenReturn(new McpOAuth.Identity("grant", owner, Set.of(McpOAuth.COORD_DRAFT)));
    when(access.requireAcademy(owner)).thenReturn(12L);
    var everything = mock(McpOAuth.class);
    when(everything.scopeAllowed(anyString())).thenReturn(true);
    catalog = new McpGateway(null, everything, null, null, json, null, mock(McpRateLimit.class)).tools();
    when(gateway.tools(scoped)).thenReturn(catalog);
  }

  @Test
  void givenRealCatalog_whenOpeningATurn_thenEveryListedToolAndPhoneActionAreVisible() {
    // given
    givenRealToolCatalogForAcademy12();
    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var visible = turn.visibleTools();

      // then: 이 연결이 나열하는 도구 전부(찾지 않아도 출석·수납 도구가 있다) + phone_action
      var listed = bridge.tools(turn, bridge.identity(turn)).stream().map(t -> String.valueOf(t.get("name"))).toList();
      assertThat(visible.get(CodiAgentMcp.F2R_SERVER)).containsExactlyElementsOf(listed)
          .contains("f2r_attendance_mark", "f2r_tuition_status", McpAssistantRoomTools.READ);
      assertThat(visible.get(CodiAgentMcp.LOCAL_TOOLS)).containsExactly("phone_action");
      assertThat(visible.values().stream().flatMap(List::stream)).doesNotContain("f2r_find_tools");
    }
  }

  @Test
  void givenSameTurn_whenAskedTwice_thenSameListInSameOrder() {
    // given
    givenRealToolCatalogForAcademy12();
    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var first = turn.visibleTools();
      var second = turn.visibleTools();

      // then: 캐시 앞부분이 바뀌지 않게 같은 순서
      assertThat(second).isEqualTo(first);
      assertThat(second.get(CodiAgentMcp.F2R_SERVER)).containsExactlyElementsOf(first.get(CodiAgentMcp.F2R_SERVER));
    }
  }

  @Test
  void givenTutorOfAcademy12_whenListingTools_thenAnotherAcademysToolsAreNeverListed() throws Exception {
    // given: 학원 99 신원으로는 다른 도구가 나온다
    givenRealToolCatalogForAcademy12();
    var other = new McpOAuth.Identity("grant", owner.forCodiAcademy(99L), Set.of(McpOAuth.COORD_DRAFT));
    when(gateway.tools(other)).thenReturn(List.of(Map.of("name", "academy99_only_tool", "description", "x",
        "inputSchema", Map.of("type", "object"))));

    // when / then: 다른 학원으로는 턴을 열 수 없다
    assertThatThrownBy(() -> bridge.open(owner, 99, "grant")).isInstanceOf(ResponseStatusException.class);
    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var visible = turn.visibleTools();
      var args = json.createObjectNode().put("academyId", 99).put("date", "2026-12-14");
      when(gateway.execute(any(), eq("f2r_attendance_check"), any())).thenReturn(Map.of("rows", List.of()));
      bridge.call(turn, "f2r_attendance_check", args);

      // then: 목록은 턴의 학원(12) 신원으로만 만들고, 실행도 12로만 간다
      assertThat(visible.values().stream().flatMap(List::stream)).doesNotContain("academy99_only_tool");
      verify(gateway, never()).tools(other);
      verify(gateway).execute(scoped, "f2r_attendance_check", args);
      verify(gateway, never()).execute(argThat(i -> i != null && !scoped.equals(i)), anyString(), any());
    }
  }

  @Test
  void givenWikiConsent_whenWikiListsTools_thenEveryWikiToolIsVisible() throws Exception {
    // given
    givenRealToolCatalogForAcademy12();
    var spy = spy(bridge);
    var wikiList = json.createArrayNode();
    wikiList.addObject().put("name", "get_final_context");
    wikiList.addObject().put("name", "save_final");
    doReturn(wikiList).when(spy).wikiTools(any());
    try (var turn = spy.open(owner, 12, "grant")) {
      // when
      var visible = spy.visibleTools(turn);

      // then
      assertThat(visible.get(CodiAgentMcp.WIKI_SERVER)).containsExactly("get_final_context", "save_final");
    }
  }

  @Test
  void givenWikiDown_whenListingTools_thenWikiIsEmptyAndF2rStillListed() throws Exception {
    // given
    givenRealToolCatalogForAcademy12();
    var spy = spy(bridge);
    doThrow(new java.io.IOException("down")).when(spy).wikiTools(any());
    try (var turn = spy.open(owner, 12, "grant")) {
      // when
      var visible = spy.visibleTools(turn);

      // then
      assertThat(visible.get(CodiAgentMcp.WIKI_SERVER)).isEmpty();
      assertThat(visible.get(CodiAgentMcp.F2R_SERVER)).contains("f2r_attendance_mark");
      assertThat(visible.get(CodiAgentMcp.LOCAL_TOOLS)).containsExactly("phone_action");
    }
  }

  @Test
  void givenListedTool_whenModelCallsItInTheTurn_thenItRunsAsADraftCard() throws Exception {
    // given
    givenRealToolCatalogForAcademy12();
    try (var turn = bridge.open(owner, 12, "grant")) {
      var args = json.createObjectNode().put("studentId", 7).put("eventType", "CHECK_IN");
      when(gateway.execute(scoped, "f2r_attendance_mark", args))
          .thenReturn(Map.of("jobId", "job-1", "planHash", "hash-1", "summary", "가○ · 등원"));

      // when
      bridge.call(turn, "f2r_attendance_mark", args);

      // then
      assertThat(turn.decisions()).extracting(CodiAgentMcp.Decision::tool).containsExactly("f2r_confirm");
    }
  }
}
