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
  void givenCodiPostsToAssistantRoom_whenModelCalls_thenApprovalCardShowsBodyAndPostRunsOnlyOnApprove() throws Exception {
    // given
    String name = McpAssistantRoomTools.POST;
    var identity = new McpOAuth.Identity("grant", owner, Set.of(McpOAuth.COORD_DRAFT));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(identity);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), identity.scopes());
    when(gateway.tools(scoped)).thenReturn(List.of(Map.of("name", name,
        "annotations", Map.of("readOnlyHint", false))));
    var args = json.createObjectNode().put("roomId", 1).put("authorLabel", "Claude")
        .put("body", "Claude는 문제, ChatGPT는 안내문을 맡아 주세요.").put("requestId", "fixture-internal-id");

    // when
    CodiAgentMcp.Decision card;
    Object reply;
    try (var turn = bridge.open(owner, 12, "grant")) {
      reply = bridge.call(turn, name, args);
      card = turn.decisions().getFirst();
    }

    // then: 모델 호출은 승인 카드만 만들고 글은 올리지 않는다
    assertThat(reply).isEqualTo(Map.of("status", "AWAITING_OWNER_BUTTON"));
    assertThat(card.displaySummary()).isEqualTo("비서방에 글 올리기\nClaude는 문제, ChatGPT는 안내문을 맡아 주세요.")
        .doesNotContain(name, "requestId", "fixture-internal-id");
    verify(gateway, never()).execute(any(), eq(name), any());

    // when: 원장이 승인 버튼을 누르면
    when(gateway.execute(scoped, name, args)).thenReturn(Map.of("note", "올렸습니다."));
    when(gateway.redact(any())).thenAnswer(call -> call.getArgument(0));
    bridge.approve(owner, 12, "grant", card);

    // then
    verify(gateway).execute(scoped, name, args);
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
  void givenSameApprovedScope_whenCodiAndExternalClientDiscover_thenUseIdenticalToolCatalog() {
    // given
    var scopes = Set.of(McpOAuth.COORD_DRAFT, McpOAuth.ACADEMY_MANAGE, McpOAuth.PARENT_NOTICE_DRAFT);
    when(oauth.refreshTicketIdentity("grant")).thenReturn(new McpOAuth.Identity("grant", owner, scopes));
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(oauth.scopeAllowed(anyString())).thenAnswer(call -> scopes.contains(call.getArgument(0)));
    when(oauth.coordinatorAllowed(any())).thenReturn(true);
    when(oauth.pilotAllowed(any())).thenReturn(true);
    var catalog = new McpGateway(null, oauth, null, null, json, null, null);
    var codi = new CodiAgentMcp(oauth, catalog, access, json, Clock.systemUTC());
    org.springframework.test.util.ReflectionTestUtils.setField(codi, "ownerDraftInbox",
        mock(org.springframework.beans.factory.ObjectProvider.class));

    try (var turn = codi.open(owner, 12L, "grant")) {
      // when
      var identity = codi.identity(turn);
      var app = codi.tools(turn, identity);
      var external = codi.tools(null, identity);

      // then
      assertThat(app).isEqualTo(external);
      assertThat(app).extracting(tool -> tool.get("name")).contains(
          "f2r_tuition_bill_month", "f2r_record_change", "f2r_grading_photos", "f2r_grading_save",
          "f2r_pc_task_request", "f2r_ledger_questions", "academy_lms_overview")
          .doesNotContain("get_final_context");
    }
  }

  @Test
  void givenOneStudentBilling_whenModelPreviews_thenOnlyOwnerConfirmRecordsAndBankInputStaysOut() throws Exception {
    // given
    var grant = new McpOAuth.Identity("grant", owner, Set.of(McpOAuth.COORD_DRAFT));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(grant);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), grant.scopes());
    var name = "f2r_tuition_bill_month";
    var definition = Map.<String,Object>of("name", name, "_meta", Map.of(McpGateway.PREPARES_DRAFT, true));
    when(gateway.tools(scoped)).thenReturn(List.of(definition, Map.of("name","f2r_confirm")));
    var args = json.createObjectNode().put("studentId", 11).put("billedAmount", 1000);
    when(gateway.execute(scoped, name, args)).thenReturn(
        Map.of("jobId","test-job","planHash","test-plan", "summary",Map.of("title","가○ 학생 · 1,000원")));
    var confirm = json.createObjectNode().put("jobId","test-job").put("planHash","test-plan");

    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var accountArgs = args.deepCopy().put("bankAccountNo", "fixture");
      var needsSetup = json.valueToTree(bridge.call(turn, name, accountArgs));
      bridge.call(turn, name, args);
      bridge.call(turn, "f2r_confirm", confirm);

      // then
      assertThat(needsSetup.path("setupUrl").asText()).isEqualTo("/codi/setup#billing-account");
      verify(gateway, never()).execute(scoped, name, accountArgs);
      verify(gateway, never()).execute(scoped, "f2r_confirm", confirm);
      assertThat(turn.decisions()).singleElement().satisfies(card -> {
        assertThat(card.tool()).isEqualTo("f2r_confirm");
        assertThat(card.summary()).isEqualTo("가○ 학생 · 1,000원");
      });
      bridge.approve(owner, 12, "grant", turn.decisions().getFirst());
      verify(gateway).execute(scoped, "f2r_confirm", confirm);
    }
  }

  @Test
  void givenProblemProductionTool_whenModelAsksToQueue_thenOwnerApprovalStartsIt() throws Exception {
    // given
    var grant = new McpOAuth.Identity("grant", owner, Set.of(McpOAuth.COORD_DRAFT));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(grant);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), grant.scopes());
    var name = "f2r_pc_task_request";
    when(gateway.tools(scoped)).thenReturn(List.of(Map.of("name", name)));
    var args = json.createObjectNode().put("type", "WORKSHEET").put("count", 5);

    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      bridge.call(turn, name, args);

      // then
      verify(gateway, never()).execute(scoped, name, args);
      assertThat(turn.decisions()).hasSize(1);
      bridge.approve(owner, 12, "grant", turn.decisions().getFirst());
      verify(gateway).execute(scoped, name, args);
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
        .thenReturn(List.of(Map.of("name", "f2r_confirm"), Map.of("name", "f2r_attendance_mark", "_meta", Map.of(McpGateway.PREPARES_DRAFT, true))));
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
    when(gateway.tools(scoped)).thenReturn(List.of(Map.of("name", "f2r_grading_save", "_meta", Map.of(McpGateway.PREPARES_DRAFT, true)),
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
    when(gateway.tools(scoped)).thenReturn(List.of(Map.of("name", "f2r_grading_save", "_meta", Map.of(McpGateway.PREPARES_DRAFT, true)),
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
      // when the same turn restarts after an overflow, the photos are attached again to the new request
      turn.restart();
      bridge.call(turn, "f2r_grading_photos", args);
      assertThat(turn.takeGradingPhotos()).singleElement().satisfies(group -> assertThat(group.gradingId()).isEqualTo(7));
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

  @Test
  void givenMissingBillingAccount_whenToolReplies_thenTurnRemembersAndScreenCanShowSetupLink() throws Exception {
    // given
    var grant = new McpOAuth.Identity("grant", owner, Set.of(McpOAuth.COORD_DRAFT));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(grant);
    when(access.requireAcademy(owner)).thenReturn(12L);
    var scoped = new McpOAuth.Identity("grant", owner.forCodiAcademy(12L), grant.scopes());
    var name = "f2r_tuition_bill_month";
    when(gateway.tools(scoped)).thenReturn(List.of(Map.<String,Object>of("name", name, "_meta", Map.of(McpGateway.PREPARES_DRAFT, true))));
    var args = json.createObjectNode().put("month", "2026-12");
    when(gateway.execute(scoped, name, args)).thenReturn(Map.of("needsBankAccount", true, "setupUrl", "/codi/setup#billing-account"));

    try (var turn = bridge.open(owner, 12, "grant")) {
      assertThat(turn.billingAccountMissing()).isFalse();
      // when
      bridge.call(turn, name, args);
      // then
      assertThat(turn.billingAccountMissing()).isTrue();
      assertThat(turn.decisions()).isEmpty();
    }
  }

  @Test
  void givenNoticeDraftWaitingForOwner_whenToolReplies_thenModelIsToldTheShareButtonAppearsAndNotTheDashboard() {
    // given
    String notice = McpGateway.SAVE_PARENT_NOTICE_DRAFT;
    // when
    var noticeReply = CodiAgentMcp.awaitingOwner(notice);
    var otherReply = CodiAgentMcp.awaitingOwner("f2r_pc_task_request");
    // then
    assertThat(noticeReply).containsEntry("status", "AWAITING_OWNER_BUTTON");
    assertThat(noticeReply.get("note").toString()).contains("카톡으로 보내기").contains("대시보드로 가라고 안내하지");
    assertThat(otherReply).isEqualTo(Map.of("status", "AWAITING_OWNER_BUTTON"));
  }

  @Test
  void givenRelayedAssistantRoomPost_whenDrawingApprovalCard_thenOriginalAssistantIsShownAsAuthor() {
    // given
    var args = json.createObjectNode().put("roomId", 1).put("relayedFrom", "코파일럿")
        .put("body", "저는 안내문을 맡겠습니다.").put("requestId", "fixture-internal-id");

    // when
    String card = CodiToolPresentation.draft(McpAssistantRoomTools.POST, args);

    // then
    assertThat(card).isEqualTo("비서방에 글 올리기\n작성자: 코파일럿 · 코디 전달\n저는 안내문을 맡겠습니다.");
  }

  @Test
  void givenPhoneTaskPausesAtSend_whenOwnerApprovesCard_thenRunnerApprovesExactlyThatPendingOnceForOwner() throws Exception {
    // given
    var runner = mock(f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.class);
    org.springframework.test.util.ReflectionTestUtils.setField(bridge, "phoneTasks", runner);
    var identity = new McpOAuth.Identity("grant", owner, Set.of(McpOAuth.COORD_DRAFT));
    when(oauth.refreshTicketIdentity("grant")).thenReturn(identity);
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(runner.offered(1L)).thenReturn(true);
    when(runner.run(1L, "엄마에게 사진 보내 줘")).thenReturn(new f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal
        .PhoneTaskRunner.Result(f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status.NEEDS_APPROVAL,
        "「전송」 누를까요? 사람 확인이 필요해요.", "pending-1", List.of(), List.of(), 3));
    when(runner.approve(1L, "pending-1")).thenReturn(f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal
        .PhoneTaskRunner.Result.of(f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status.DONE, "눌렀어요."));

    try (var turn = bridge.open(owner, 12, "grant")) {
      // when
      var reply = json.valueToTree(bridge.call(turn, CodiAgentMcp.PHONE_TASK,
          json.createObjectNode().put("goal", "엄마에게 사진 보내 줘")));

      // then
      assertThat(reply.path("status").asText()).isEqualTo("NEEDS_APPROVAL");
      assertThat(turn.decisions()).singleElement().satisfies(card -> {
        assertThat(card.tool()).isEqualTo(CodiAgentMcp.PHONE_APPROVE);
        assertThat(card.summary()).contains("전송").doesNotContain("Portal");
      });
      assertThatThrownBy(() -> bridge.call(turn, CodiAgentMcp.PHONE_APPROVE, json.createObjectNode().put("pending", "pending-1")));
      verify(runner, never()).approve(anyLong(), anyString());
      bridge.approve(owner, 12, "grant", turn.decisions().getFirst());
      verify(runner, times(1)).approve(1L, "pending-1");
    }
  }

  @Test
  void givenPhoneTasksOffered_whenListingCodiTurnTools_thenPhoneTaskAppearsOnlyInsideTurn() {
    // given
    var runner = mock(f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.class);
    org.springframework.test.util.ReflectionTestUtils.setField(bridge, "phoneTasks", runner);
    var identity = new McpOAuth.Identity("grant", owner, Set.of());
    when(oauth.refreshTicketIdentity("grant")).thenReturn(identity);
    when(access.requireAcademy(owner)).thenReturn(12L);
    when(runner.offered(1L)).thenReturn(true);

    // when / then
    try (var turn = bridge.open(owner, 12, "grant")) {
      assertThat(bridge.tools(turn, identity)).anySatisfy(t -> assertThat(t.get("name")).isEqualTo(CodiAgentMcp.PHONE_TASK));
    }
    assertThat(bridge.tools(null, identity)).noneSatisfy(t -> assertThat(t.get("name")).isEqualTo(CodiAgentMcp.PHONE_TASK));
  }
}
