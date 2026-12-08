package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiCloudJobs;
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
  void givenCloudRequest_whenModelCallsThenOwnerApproves_thenOnlyTheOwnerQueuesWork() throws Exception {
    // given
    var cloud = mock(CodiCloudJobs.class);
    org.springframework.test.util.ReflectionTestUtils.setField(bridge, "cloudJobs", cloud);
    when(cloud.available()).thenReturn(true);
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(oauth.refreshTicketIdentity("grant")).thenReturn(new McpOAuth.Identity("grant", owner, Set.of("coord:draft")));
    var args = json.createObjectNode().put("task", "CARD_SALES");

    try (var turn = bridge.open(owner, 12L, "grant")) {
      // when
      var result = bridge.call(turn, CodiAgentMcp.CLOUD_TASK, args);

      // then
      assertThat(result).isEqualTo(Map.of("status", "AWAITING_OWNER_BUTTON"));
      assertThat(turn.decisions()).hasSize(1);
      verify(cloud, never()).approve(any(), anyLong(), anyString(), any());
      var decision = turn.decisions().getFirst();
      bridge.approve(owner, 12L, "grant", decision);
      verify(cloud).approve(eq(owner.forCodiAcademy(12L)), eq(12L), eq(decision.id()), eq(args));
    }
  }

  @Test
  void givenCloudStatus_whenModelReadsIt_thenOnlySafeSummaryFieldsReachTheModel() throws Exception {
    // given
    var cloud = mock(CodiCloudJobs.class);
    org.springframework.test.util.ReflectionTestUtils.setField(bridge, "cloudJobs", cloud);
    when(cloud.available()).thenReturn(true);
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(oauth.refreshTicketIdentity("grant")).thenReturn(new McpOAuth.Identity("grant", owner, Set.of("coord:draft")));
    var id = UUID.randomUUID().toString();
    var result = json.createObjectNode().put("outcome", "DONE").put("total", 50).put("rows", "fixture-metadata");
    when(cloud.status(owner.forCodiAcademy(12L), 12L, id))
        .thenReturn(new CodiCloudJobs.OwnerStatus("completed", "집계", result));

    try (var turn = bridge.open(owner, 12L, "grant")) {
      // when
      var summary = bridge.call(turn, "f2r_codi_cloud_browser_status", json.createObjectNode().put("jobId", id));

      // then
      var node = json.valueToTree(summary);
      assertThat(node.path("total").asInt()).isEqualTo(50);
      assertThat(node.has("rows")).isFalse();
      verify(cloud, never()).approve(any(), anyLong(), anyString(), any());
    }
  }

  @Test
  void givenDemoOwner_whenModelRequestsDailyAbsences_thenOnlyTheOwnerButtonSaves() throws Exception {
    var scheduler = mock(f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiScheduledAbsences.class);
    org.springframework.test.util.ReflectionTestUtils.setField(bridge, "absences", scheduler);
    when(oauth.refreshTicketIdentity("grant")).thenReturn(new McpOAuth.Identity("grant", owner, Set.of("coord:draft")));
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(scheduler.available(12L)).thenReturn(true);
    var args = json.createObjectNode().put("action","SET").put("time","09:00");
    var scoped = owner.forCodiAcademy(12);
    when(scheduler.apply(scoped,12,args)).thenReturn("예약했어요.");
    try (var turn = bridge.open(owner,12,"grant")) {
      bridge.call(turn,"f2r_demo_absence_schedule",args);
      var decision = turn.decisions().getFirst();
      assertThat(decision.summary()).contains("09:00");
      verify(scheduler,never()).apply(any(),anyLong(),any());
      bridge.approve(owner,12,"grant",decision);
      verify(scheduler).apply(scoped,12,args);
    }
  }

  @Test
  void givenHometaxRequest_whenModelProposes_thenOnlyOwnersApprovalQueuesWork() throws Exception {
    var jobs = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiHometaxJobs.class);
    var demo = mock(CodiDemoTools.class);
    org.springframework.test.util.ReflectionTestUtils.setField(bridge, "hometax", jobs);
    org.springframework.test.util.ReflectionTestUtils.setField(bridge, "demo", demo);
    var id = new McpOAuth.Identity("grant", owner, Set.of("coord:draft"));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(id);
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(demo.allowed(eq(CodiDemoTools.HOMETAX), eq(12L), any())).thenReturn(true);
    var args = json.createObjectNode();
    when(demo.preview(CodiDemoTools.HOMETAX, args)).thenReturn("학원 PC에 맡기기");
    try (var turn = bridge.open(owner, 12, "grant")) {
      bridge.call(turn, CodiDemoTools.HOMETAX, args);
      assertThat(turn.decisions()).hasSize(1);
      verifyNoInteractions(jobs);
      var decision = turn.decisions().getFirst();
      bridge.approve(owner, 12, "grant", decision);
      verify(jobs).queue(owner.forCodiAcademy(12L), 12, decision.id());
    }
  }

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
  void givenAuthorizedGradingPhotos_whenForwarded_thenOnlyThisTurnReceivesThemOnce() throws Exception {
    var identity = new McpOAuth.Identity("grant", owner, Set.of("coord:draft"));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(identity);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), identity.scopes());
    when(gateway.tools(scoped)).thenReturn(List.of(Map.of("name", "f2r_grading_save"),
        Map.of("name", "f2r_grading_photos", "annotations", Map.of("readOnlyHint", true))));
    var args = json.createObjectNode().put("gradingId", 7);
    var bundle = new McpGateway.MultiImageBlocks(Map.of("images", List.of("정답지")), List.of(new byte[]{5}));
    when(gateway.execute(scoped, "f2r_grading_photos", args)).thenReturn(bundle);
    try (var turn = bridge.open(owner, 12, "grant"); var other = bridge.open(owner, 12, "grant")) {
      Object metadata = bridge.call(turn, "f2r_grading_photos", args);
      assertThat(metadata).isInstanceOf(Map.class).isNotInstanceOf(McpGateway.MultiImageBlocks.class);
      assertThat(other.takeGradingPhotos()).isEmpty();
      assertThatThrownBy(() -> bridge.call(turn, "f2r_grading_save", args)).hasMessageContaining("wait_for_grading_images");
      assertThat(turn.takeGradingPhotos()).singleElement().satisfies(group -> {
        assertThat(group.gradingId()).isEqualTo(7);
        assertThat(group.labels()).containsExactly("정답지");
        assertThat(group.images().getFirst()).containsExactly(5);
      });
      bridge.call(turn, "f2r_grading_photos", args);
      assertThat(turn.takeGradingPhotos()).isEmpty();
      bridge.call(other, "f2r_grading_photos", args);
      other.close();
      assertThat(other.takeGradingPhotos()).isEmpty();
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
