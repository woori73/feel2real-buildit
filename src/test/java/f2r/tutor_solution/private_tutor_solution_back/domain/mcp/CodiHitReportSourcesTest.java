package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordAnswerKeyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 실사용(코디 앱, 원장 계정): 실제 시험 사진 6장 + 「적중 분석」에 코디가 「디지털 모의고사·직보 원문 조회가 막혀」라고 답했다.
 * Claude 앱(F2R 커넥터)과 같은 자료(내신 Wiki·디지털 내신 정답·적중 리포트 도구)를 코디의 원장 세션으로도 끝까지 읽고 쓸 수 있는지 본다.
 */
class CodiHitReportSourcesTest {
  final JsonMapper json = JsonMapper.builder().build();
  final McpOAuth oauth = mock();
  final McpRateLimit rate = mock();
  final CodiAppAccess access = mock();
  final CodiWikiScope wikiScope = mock();
  final CoordinatorService coordinator = mock();
  final CoordAnswerKeyService answerKeys = mock();
  final Instant[] now = {Instant.parse("2026-12-11T05:00:00Z")};
  final McpGateway gateway = new McpGateway(null, oauth, null, null, json, null, rate);
  final CodiAgentMcp codi = new CodiAgentMcp(oauth, gateway, access, json, () -> now[0]);
  final McpController controller = new McpController(oauth, gateway, rate, json, new McpConcurrency(1));
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner-fixture", "ADMIN");
  final List<String> wikiTools = List.of("get_final_context", "get_jikbo_context", "get_material_pages",
      "list_exam_contexts", "get_csat_problem_context", "get_csat_weakness", "save_final", "save_jikbo");

  @BeforeEach
  void givenOwnerWithCodiConnection() throws Exception {
    var beans = new DefaultListableBeanFactory();
    beans.registerSingleton("coordinator", coordinator);
    beans.registerSingleton("answerKeys", answerKeys);
    ReflectionTestUtils.setField(gateway, "coordinator", beans.getBeanProvider(CoordinatorService.class));
    ReflectionTestUtils.setField(gateway, "answerKeys", beans.getBeanProvider(CoordAnswerKeyService.class));
    ReflectionTestUtils.setField(codi, "ownerDraftInbox", beans.getBeanProvider(CodiAgentMcp.OwnerDraftInbox.class));
    ReflectionTestUtils.setField(codi, "wiki", wikiScope);
    ReflectionTestUtils.setField(controller, "codi", codi);
    var privacy = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkReads.class);
    when(privacy.providerPrivacy(any())).thenReturn(java.util.function.UnaryOperator.identity());
    ReflectionTestUtils.setField(controller, "codiPrivacy", privacy);
    ReflectionTestUtils.setField(codi, "wikiPrivacy", privacy);
    when(access.requireAcademy(any())).thenReturn(12L);
    when(oauth.scopeAllowed(anyString())).thenReturn(true);
    when(oauth.coordinatorAllowed(any())).thenReturn(true);
    when(oauth.pilotAllowed(any())).thenReturn(true);
    when(oauth.noticeAllowed(any())).thenReturn(true);
    when(oauth.base()).thenReturn("https://example.invalid");
    when(oauth.resource()).thenReturn("https://example.invalid/mcp");
    // 「코디 연결하기」 한 번으로 받는 범위와 같은 동의(CodiAgentConsent → McpOAuthController.CODI_PRESET).
    var identity = new McpOAuth.Identity("codi-grant", owner, Set.copyOf(McpOAuthController.CODI_PRESET));
    when(oauth.refreshTicketIdentity("codi-grant")).thenReturn(identity);
    when(wikiScope.rpc(any(), eq("list"), eq(""), any())).thenReturn(json.valueToTree(
        Map.of("tools", wikiTools.stream().map(name -> Map.of("name", name)).toList())));
  }

  private JsonNode rpc(String bearer, String path, String method, Map<String, ?> params) {
    var http = new MockHttpServletRequest("POST", path);
    http.addHeader("Authorization", "Bearer " + bearer);
    var response = controller.rpc(json.valueToTree(Map.of("jsonrpc", "2.0", "method", method, "id", 1, "params", params)), http);
    assertThat(response.getStatusCode().value()).as(method).isEqualTo(200);
    var body = json.valueToTree(response.getBody());
    assertThat(body.has("error")).as(method).isFalse();
    return body.path("result");
  }

  private Set<String> names(JsonNode tools) {
    var out = new TreeSet<String>();
    tools.forEach(tool -> out.add(tool.path("name").asText()));
    return out;
  }

  @Test
  void givenOwnerCodiSession_whenListingBothServers_thenEveryHitReportSourceAndToolIsThere() {
    // given
    try (var turn = codi.open(owner, 12, "codi-grant")) {
      // when
      var f2r = names(rpc(turn.bearer(), "/mcp", "tools/list", Map.of()).path("tools"));
      var wiki = names(rpc(turn.bearer(), "/mcp/wiki", "tools/list", Map.of()).path("tools"));

      // then
      assertThat(f2r).contains("f2r_hit_report_draft", "f2r_hit_report_decide", "f2r_hit_report_prepare_confirmation",
          "f2r_naesin_answer_key", "testprep_overview", "f2r_pc_task_list", "f2r_confirm");
      assertThat(wiki).contains("get_final_context", "get_jikbo_context", "get_material_pages", "list_exam_contexts");
    }
  }

  @Test
  void givenOwnerCodiSession_whenReadingJikboAndDigitalAnswerKey_thenBothSucceedWithTheOwnersIdentity() throws Exception {
    // given
    var args = Map.of("school", "예시고", "grade", "2", "year", 2026, "semester", "2학기", "exam", "기말");
    when(wikiScope.rpc(any(), eq("read"), eq("get_jikbo_context"), any())).thenReturn(json.valueToTree(Map.of(
        "isError", false, "content", List.of(Map.of("type", "text", "text", "{\"ready\":true}")))));
    when(answerKeys.lookup(any(), isNull(), eq("예시고"))).thenReturn(Map.of("exams", List.of(Map.of("examCode", "N-1"))));

    try (var turn = codi.open(owner, 12, "codi-grant")) {
      // when
      var jikbo = rpc(turn.bearer(), "/mcp/wiki", "tools/call", Map.of("name", "get_jikbo_context", "arguments", args));
      var key = rpc(turn.bearer(), "/mcp", "tools/call", Map.of("name", "f2r_naesin_answer_key",
          "arguments", Map.of("query", "예시고")));

      // then
      assertThat(jikbo.path("isError").asBoolean()).isFalse();
      assertThat(jikbo.toString()).contains("ready");
      assertThat(key.path("isError").asBoolean()).as(key.toString()).isFalse();
      assertThat(key.toString()).contains("N-1");
      verify(wikiScope).rpc(argThat(i -> i.principal().userId() == 7L && "ADMIN".equals(i.principal().role())
          && Long.valueOf(12L).equals(i.principal().codiAcademyId())), eq("read"), eq("get_jikbo_context"), any());
    }
  }

  @Test
  void givenOwnerCodiSession_whenModelDraftsHitReport_thenOnlyAnOwnerApprovalCardIsMade() throws Exception {
    // given
    var args = Map.of("school", "예시고", "grade", 2, "examYear", 2026, "semester", 2, "examType", "FINAL",
        "subject", "영어", "totalQuestions", 30);

    try (var turn = codi.open(owner, 12, "codi-grant")) {
      // when
      var reply = rpc(turn.bearer(), "/mcp", "tools/call", Map.of("name", "f2r_hit_report_draft", "arguments", args));

      // then: 서버 규칙 그대로 — 원장이 카드를 누르기 전에는 저장하지 않는다
      assertThat(reply.path("isError").asBoolean()).isFalse();
      assertThat(reply.toString()).contains("AWAITING_OWNER_BUTTON");
      assertThat(turn.decisions()).extracting(CodiAgentMcp.Decision::tool).containsExactly("f2r_hit_report_draft");
    }
  }

  @Test
  void givenLongTurn_whenSixMinutesPass_thenTheSameBearerStillReadsUntilTheTurnCloses() {
    // given: 사진 여러 장을 나눠 읽고 대조하느라 턴이 5분을 넘긴다
    var turn = codi.open(owner, 12, "codi-grant");
    now[0] = now[0].plus(Duration.ofMinutes(6));

    // when
    var wiki = rpc(turn.bearer(), "/mcp/wiki", "tools/list", Map.of());

    // then: 턴 안에서는 그대로 읽고, 턴이 끝나면 같은 열쇠는 바로 거절된다
    assertThat(names(wiki.path("tools"))).contains("get_jikbo_context");
    turn.close();
    var http = new MockHttpServletRequest("POST", "/mcp");
    http.addHeader("Authorization", "Bearer " + turn.bearer());
    var closed = controller.rpc(json.valueToTree(Map.of("jsonrpc", "2.0", "method", "tools/list", "id", 1)), http);
    assertThat(closed.getStatusCode().value()).isEqualTo(401);
  }

  @Test
  void givenTurnNeverClosed_whenPastTheUpperLimit_thenTheBearerIsRejected() {
    // given
    var turn = codi.open(owner, 12, "codi-grant");

    // when
    now[0] = now[0].plus(CodiAgentMcp.TURN_LIMIT).plusSeconds(1);

    // then
    assertThatThrownBy(() -> codi.lookup("Bearer " + turn.bearer()))
        .hasMessageContaining("invalid_token");
  }

  @Test
  void givenCodiAndClaudeApp_whenInitializing_thenCodiGetsTheSameGuideAsClaudeApp() {
    // given
    when(oauth.authenticate("Bearer external")).thenReturn(
        new McpOAuth.Identity("external", owner, Set.copyOf(McpOAuthController.CODI_PRESET)));

    try (var turn = codi.open(owner, 12, "codi-grant")) {
      // when
      var claudeApp = rpc("external", "/mcp", "initialize", Map.of());
      var codiF2r = rpc(turn.bearer(), "/mcp", "initialize", Map.of());
      var codiWiki = rpc(turn.bearer(), "/mcp/wiki", "initialize", Map.of());

      // then: 코디 턴도 Claude 앱과 같은 안내문(2026-12-14 원장 지시 「코디는 Claude 앱처럼」)
      assertThat(claudeApp.path("instructions").asText()).isEqualTo(McpServerGuide.F2R);
      // 지피지기만 연결한 회원에게는 학원 안내 대신 지피지기 안내가 나간다.
      when(oauth.authenticate("Bearer member")).thenReturn(new McpOAuth.Identity("member",
          new f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal(70L, "m", "STUDENT"),
          Set.of("newstart:read", "offline_access")));
      assertThat(rpc("member", "/mcp", "initialize", Map.of()).path("instructions").asText()).isEqualTo(McpServerGuide.JIPIJIGI);
      assertThat(codiF2r.path("instructions").asText()).isEqualTo(McpServerGuide.F2R);
      assertThat(codiWiki.path("instructions").asText()).isEqualTo(McpServerGuide.WIKI);
    }
  }

}
