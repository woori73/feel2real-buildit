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
  void givenGrantedLectureTool_whenDiscoveredAndCalled_thenKeepSharedDescriptionAndReturnPendingOwnerCard() throws Exception {
    String name = "f2r_lecture_request";
    var grant = new McpOAuth.Identity("grant", owner, Set.of("coord:draft"));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(grant);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), grant.scopes());
    Map<String,Object> tool = Map.of("name",name,"description","인강 작업 생성","inputSchema",Map.of("type","object"));
    when(gateway.tools(scoped)).thenReturn(List.of(tool));
    org.springframework.test.util.ReflectionTestUtils.setField(bridge, "ownerDraftInbox",
        mock(org.springframework.beans.factory.ObjectProvider.class));
    try (var turn = bridge.open(owner,12,"grant")) {
      assertThat(bridge.tools(null,scoped)).containsExactly(tool);
      assertThat(bridge.tools(turn,scoped)).containsExactly(tool, CodiViewCards.choicesDefinition());
      var args = json.createObjectNode().put("concept","가명 학교 확인 범위").put("lengthSec",60).put("requestId","synthetic");
      bridge.call(turn,name,args);
      assertThat(turn.decisions()).singleElement().satisfies(card -> assertThat(card.tool()).isEqualTo(name));
      verify(gateway,never()).execute(any(),eq(name),any());
    }
  }

  @Test
  void givenActiveCodiTurn_whenShowingPublicAlternatives_thenOnlyInputOptionsAppear() throws Exception {
    // given
    var grant = new McpOAuth.Identity("grant", owner, Set.of());
    when(oauth.refreshTicketIdentity("grant")).thenReturn(grant);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), grant.scopes());
    var choices = json.valueToTree(Map.of("heading", "어디서 출발하세요?", "options",
        List.of("서울역", "수서역", "편한 출발지를 추천해 줘")));

    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var shown = bridge.callForModel(turn, CodiViewCards.CHOICES_TOOL, choices);

      // then
      assertThat(shown.hasView()).isTrue();
      assertThat(turn.views()).singleElement().satisfies(view -> {
        assertThat(view.type()).isEqualTo("FOLLOW_UP_CHOICES");
        assertThat(view.actions()).extracting(CodiViewCards.Action::fill)
            .containsExactly("서울역", "수서역", "편한 출발지를 추천해 줘");
      });
      assertThat(turn.decisions()).isEmpty();
      assertThat(bridge.tools(null, scoped)).doesNotContain(CodiViewCards.choicesDefinition());
      verify(gateway, never()).execute(any(), any(), any());
    }
  }

  @Test
  void givenContactOrRepeatedValues_whenShowingAlternatives_thenNoViewIsCreated() throws Exception {
    // given
    var grant = new McpOAuth.Identity("grant", owner, Set.of("coord:draft"));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(grant);
    when(access.requireAcademy(owner)).thenReturn(12L);

    try (var turn = bridge.open(owner, 12, "grant")) {
      for (var invalid : List.of(List.of("서울역", "010-0000-0000"), List.of("서울역", "서울역"))) {
        var args = json.valueToTree(Map.of("heading", "어디서 출발하세요?", "options", invalid));

        // when
        var shown = bridge.callForModel(turn, CodiViewCards.CHOICES_TOOL, args);

        // then
        assertThat(shown.hasView()).isFalse();
        assertThat(turn.views()).isEmpty();
        assertThat(turn.decisions()).isEmpty();
      }
      verify(gateway, never()).execute(any(), any(), any());
    }
  }

  @Test
  void givenNoticeWithTransportFields_whenProposedOrReopened_thenCardShowsOnlyTitleAndBody() throws Exception {
    String name = McpGateway.SAVE_PARENT_NOTICE_DRAFT;
    var identity = new McpOAuth.Identity("grant", owner, Set.of("parent-notice:draft"));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(identity);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), identity.scopes());
    when(gateway.tools(scoped)).thenReturn(List.of(Map.of("name", name)));
    var args = json.createObjectNode().put("title", "휴강 안내").put("body", "내일은 쉽니다.\n다음 수업에서 뵙겠습니다.")
        .put("kind","NOTICE").put("requestId","fixture-internal-id");
    String expected = "휴강 안내\n내일은 쉽니다.\n다음 수업에서 뵙겠습니다.";
    try (var turn = bridge.open(owner,12,"grant")) {
      bridge.call(turn,name,args);
      var card = turn.decisions().getFirst();
      assertThat(card.noticeDraft()).isTrue();
      assertThat(card.summary()).isEqualTo(expected);
      assertThat(card.displaySummary()).isEqualTo(expected);
      assertThat(card.arguments()).isEqualTo(args);
      assertThat(turn.argumentKeys()).contains("title","body","requestId");
      verify(gateway,never()).execute(any(),eq(name),any());
    }
    var old = new CodiAgentMcp.Decision("one","grant",name,args,name + " · " + args);
    assertThat(old.displaySummary()).isEqualTo(expected);
  }

  @Test
  void givenOtherTools_whenReopeningSerializedSummary_thenNoRawArgumentsReachCard() {
    var args = json.createObjectNode().put("requestId","internal-id").put("title","검토할 작업");
    for (String name : List.of("academy_homepage_publish", "another_future_tool")) {
      var card = new CodiAgentMcp.Decision("one", "grant", name, args, name + " · " + args);
      assertThat(card.displaySummary()).contains("검토할 작업")
          .doesNotContain(name, "requestId", "internal-id", "{", "}");
    }
  }

  @Test
  void givenCodiToolResults_whenMakingModelReply_thenOnlyAConvertedResultGetsViewGuidance() throws Exception {
    var id = new McpOAuth.Identity("grant", owner, Set.of("coord:draft"));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(id);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), id.scopes());
    String tool = "f2r_tuition_status";
    when(gateway.tools(scoped)).thenReturn(List.of(Map.of("name", tool, "annotations", Map.of("readOnlyHint", true))));
    var args = json.createObjectNode();
    when(gateway.execute(scoped, tool, args))
        .thenReturn(Map.of("totalPaid", 0, "totalBalance", 0, "notFullyPaidCount", 0), Map.of());

    try (var turn = bridge.open(owner, 12, "grant")) {
      assertThat(bridge.callForModel(turn, tool, args).hasView()).isTrue();
      assertThat(turn.views()).hasSize(1);
      assertThat(bridge.callForModel(turn, tool, args).hasView()).isFalse();
      assertThat(turn.views()).isEmpty();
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
