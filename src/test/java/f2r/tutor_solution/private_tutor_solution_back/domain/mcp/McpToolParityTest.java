package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition;
import f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiScheduledAbsences;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class McpToolParityTest {
  final JsonMapper json = JsonMapper.builder().build();
  final McpOAuth oauth = mock();
  final McpRateLimit rate = mock();
  final CodiAppAccess access = mock();
  final CodiAgentMcp.OwnerDraftInbox inbox = mock();
  final LgThinQ lg = mock();
  final CodiDemoTuition tuition = mock();
  final CodiScheduledAbsences absences = mock();
  final McpGateway gateway = new McpGateway(null, oauth, null, null, json, null, rate);
  final CodiWikiScope wikiScope = mock();
  final CodiAgentMcp codi = new CodiAgentMcp(oauth, gateway, access, json, Clock.systemUTC());
  final McpController controller = new McpController(oauth, gateway, rate, json, new McpConcurrency(1));
  final Set<String> scopes = Set.copyOf(new McpOAuth(null, null, null, null).scopes());

  @Test
  void givenSavedDraftBeforeMetrics_whenReading_thenItHasNoModelAndZeroApprovalClicks() {
    // given
    String saved = """
        {"id":"draft","grant":"fixture","tool":"f2r_attendance_mark","arguments":{},"summary":"출석"}
        """;

    // when
    var decision = json.readValue(saved, CodiAgentMcp.Decision.class);

    // then
    assertThat(decision.id()).isEqualTo("draft");
    assertThat(decision.processingModel()).isNull();
    assertThat(decision.approvalClicks()).isZero();
  }

  @BeforeEach
  void givenBothMcpClients() {
    var beans = new DefaultListableBeanFactory();
    beans.registerSingleton("draftInbox", inbox);
    ReflectionTestUtils.setField(codi, "ownerDraftInbox", beans.getBeanProvider(CodiAgentMcp.OwnerDraftInbox.class));
    ReflectionTestUtils.setField(codi, "demo", new CodiDemoTools(null, tuition));
    ReflectionTestUtils.setField(codi, "absences", absences);
    ReflectionTestUtils.setField(controller, "codi", codi);
    ReflectionTestUtils.setField(codi, "wiki", wikiScope);
    var privacy = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkReads.class);
    when(privacy.providerPrivacy(any())).thenReturn(java.util.function.UnaryOperator.identity());
    ReflectionTestUtils.setField(controller, "codiPrivacy", privacy);
    ReflectionTestUtils.setField(codi, "wikiPrivacy", privacy);
    ReflectionTestUtils.setField(gateway, "lg", lg);
    when(access.requireAcademy(any())).thenReturn(12L);
    when(access.enabledAcademy(any())).thenReturn(12L);
    when(lg.allowed(any())).thenReturn(true);
    when(oauth.scopeAllowed(anyString())).thenReturn(true);
    when(oauth.coordinatorAllowed(any())).thenReturn(true);
    when(oauth.pilotAllowed(any())).thenReturn(true);
    when(oauth.noticeAllowed(any())).thenReturn(true);
    when(oauth.base()).thenReturn("https://example.invalid");
    when(tuition.available(12)).thenReturn(true);
    when(tuition.fakeCheckout()).thenReturn(true);
    when(absences.available(12)).thenReturn(true);
  }

  private McpOAuth.Identity connect(String role, Set<String> grant) {
    var owner = new AuthenticatedPrincipal(1L, "fixture", role);
    var identity = new McpOAuth.Identity("external", owner, grant);
    when(oauth.authenticate("Bearer fixture")).thenReturn(identity);
    when(oauth.refreshTicketIdentity("external")).thenReturn(identity);
    when(oauth.refreshTicketIdentity("app")).thenReturn(new McpOAuth.Identity("app", owner, grant));
    return identity;
  }

  private JsonNode rpc(String bearer, String method, Map<String, ?> params) {
    var http = new MockHttpServletRequest();
    http.addHeader("Authorization", "Bearer " + bearer);
    var response = controller.rpc(json.valueToTree(Map.of("jsonrpc", "2.0", "method", method, "id", 1, "params", params)), http);
    assertThat(response.getStatusCode().value()).isEqualTo(200);
    var body = json.valueToTree(response.getBody());
    assertThat(body.has("error")).as(method).isFalse();
    return body.path("result");
  }

  @Test
  void givenNoDeviceConsent_whenModelRequestsConsent_thenOnlyShowTheCard() throws Exception {
    var owner = connect("TUTOR", Set.of(McpOAuth.COORD_DRAFT)).principal();
    try (var turn = codi.open(owner, 12, "app")) {
      var result = call(turn.bearer(), CodiAgentMcp.DEVICE_CONSENT, Map.of());
      assertThat(result.path("isError").asBoolean()).isFalse();
      assertThat(turn.deviceConsentRequested()).isTrue();
      assertThat(turn.hasDeviceControl()).isFalse();
      verify(lg, never()).call(any(), anyString(), any());
    }
  }

  @Test
  void givenWikiConsent_whenBothReadersListTools_thenAllCanonicalToolsAreOnTheWikiEndpoint() throws Exception {
    var identity = connect("TUTOR", Set.of(McpOAuth.COORD_DRAFT, "wiki:read"));
    var names = List.of("get_final_context", "get_jikbo_context", "get_material_pages", "get_csat_problem_context",
        "get_csat_weakness", "list_exam_contexts", "save_final", "save_jikbo", "save_generated_test", "save_generated_questions",
        "save_class_insights", "register_weekly_exam_draft");
    when(wikiScope.rpc(any(), eq("list"), eq(""), any()))
        .thenReturn(json.valueToTree(Map.of("tools", names.stream().map(name -> Map.of("name", name)).toList())));
    assertThat(catalog("fixture")).containsKeys("get_final_context", "f2r_lecture_request");
    try (var turn = codi.open(identity.principal(), 12, "app")) {
      // 코디 대화 턴에서는 같은 이름의 f2r get_final_context를 빼고 Wiki 쪽(전체 Context) 하나만 둔다(원장 승인 2026-12-11)
      assertThat(catalog(turn.bearer())).containsKey("f2r_lecture_request").doesNotContainKey("get_final_context");
      var request = json.valueToTree(Map.of("jsonrpc", "2.0", "method", "tools/list", "id", 1));
      var wiki = new MockHttpServletRequest("POST", "/mcp/wiki");
      wiki.addHeader("Authorization", "Bearer " + turn.bearer());
      var response = controller.rpc(request, wiki);
      assertThat(response.getStatusCode().value()).isEqualTo(200);
      var tools = json.valueToTree(response.getBody()).path("result").path("tools");
      assertThat(tools).hasSize(names.size());
      assertThat(tools.toString()).contains("get_final_context");
      var external = new MockHttpServletRequest("POST", "/mcp/wiki");
      external.addHeader("Authorization", "Bearer fixture");
      assertThat(controller.rpc(request, external).getStatusCode().value()).isEqualTo(403);
    }
  }

  @Test
  void givenWikiSave_whenModelRequestsAndOwnerApproves_thenApplyOnlyAfterCardWithoutExposingTokens() throws Exception {
    var owner = connect("TUTOR", Set.of("wiki:read")).principal();
    var args = json.createObjectNode().put("title", "예상 시험 자료");
    when(wikiScope.rpc(any(), eq("prepare"), eq("save_final"), eq(args)))
        .thenReturn(json.createObjectNode().put("summary", "예상 시험 자료 저장"));
    when(wikiScope.rpc(any(), eq("apply"), eq("save_final"), eq(args)))
        .thenReturn(json.createObjectNode().put("isError", false));
    try (var turn = codi.open(owner, 12, "app")) {
      var identity = codi.identity(turn);
      var result = codi.wikiCall(turn, identity, "save_final", args);
      assertThat(result.toString()).contains("needs_confirmation").doesNotContain("confirm_token");
      verify(wikiScope, never()).rpc(any(), eq("apply"), anyString(), any());
      var forged = args.deepCopy().put("confirm_token", "model-cannot-confirm");
      assertThatThrownBy(() -> codi.wikiCall(turn, identity, "save_final", forged))
          .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
      assertThat(turn.decisions()).hasSize(1);
      codi.approve(owner, 12, "app", turn.decisions().getFirst());
      verify(wikiScope).rpc(any(), eq("apply"), eq("save_final"), eq(args));
    }
  }

  @Test
  void givenFullOwnerGrant_whenCodiChatAndExternalConnectorListTools_thenChatKeepsWorkerToolsAndHasOneFinalContext() throws Exception {
    // given: 모든 동의가 있는 원장, 내신 Wiki도 붙어 있다
    var identity = connect("ADMIN", scopes);
    when(wikiScope.rpc(any(), eq("list"), eq(""), any()))
        .thenReturn(json.valueToTree(Map.of("tools", List.of(Map.of("name", "get_final_context"), Map.of("name", "save_final")))));

    // when
    var external = catalog("fixture");
    Map<String, JsonNode> chat;
    JsonNode wikiTools;
    try (var turn = codi.open(identity.principal(), 12, "app")) {
      chat = catalog(turn.bearer());
      var wiki = new MockHttpServletRequest("POST", "/mcp/wiki");
      wiki.addHeader("Authorization", "Bearer " + turn.bearer());
      wikiTools = json.valueToTree(controller.rpc(json.valueToTree(Map.of("jsonrpc", "2.0", "method", "tools/list", "id", 1)), wiki)
          .getBody()).path("result").path("tools");
    }

    // then: 코디 대화도 외부 커넥터처럼 제작·검수 단계 도구까지 모두 가진다(2026-12-14 제한 철거)
    var workerTools = new String[] {"f2r_pc_task_claim", "f2r_pc_task_upload_begin", "f2r_pc_task_review", "f2r_pc_task_finish",
        "f2r_lecture_claim", "f2r_lecture_finish", "upload_studio_asset", "submit_studio_review"};
    assertThat(external).containsKeys(workerTools).containsKey("get_final_context");
    assertThat(chat).containsKeys(workerTools)
        .containsKeys("f2r_pc_task_request", "f2r_pc_task_list", "f2r_pc_task_cancel", "f2r_pc_task_publish", "f2r_job_status",
            "f2r_lecture_request", "f2r_lecture_status", "list_studio_assets");
    // 「승인 기다리는 초안 보여 줘」: jobId 없이도 부를 수 있어 코디가 직접 본다(외부 비서 위임 대신, 2026-12-13 실사용)
    assertThat(chat.get("f2r_job_status").toString()).contains("jobId 없이 부르면 지금 승인을 기다리는 초안");
    assertThat(chat.get("f2r_job_status").path("inputSchema").path("required")).isEmpty();
    long finalContexts = chat.keySet().stream().filter("get_final_context"::equals).count()
        + java.util.stream.StreamSupport.stream(wikiTools.spliterator(), false)
            .filter(t -> "get_final_context".equals(t.path("name").asText())).count();
    assertThat(finalContexts).isEqualTo(1);
  }

  @Test
  void givenToolListWithoutWiki_whenFilteringForCodiChat_thenF2rFinalContextStaysAndWorkerToolsStay() {
    // given
    List<Map<String, Object>> tools = List.of(Map.of("name", "get_final_context"), Map.of("name", "f2r_pc_task_claim"),
        Map.of("name", "f2r_pc_task_request"));
    // when
    var withoutWiki = CodiAgentMcp.forCodiChat(tools, false);
    var withWiki = CodiAgentMcp.forCodiChat(tools, true);
    // then: Wiki가 없으면 f2r 쪽 get_final_context가 유일한 것이라 남긴다. 작업 단계 도구도 숨기지 않는다.
    assertThat(withoutWiki).extracting(t -> t.get("name")).containsExactly("get_final_context", "f2r_pc_task_claim", "f2r_pc_task_request");
    assertThat(withWiki).extracting(t -> t.get("name")).containsExactly("f2r_pc_task_claim", "f2r_pc_task_request");
  }

  private Map<String, JsonNode> catalog(String bearer) {
    Map<String, JsonNode> tools = new TreeMap<>();
    for (var tool : rpc(bearer, "tools/list", Map.of()).path("tools")) {
      var name = tool.path("name").asText();
      assertThat(tools.put(name, tool)).as("duplicate %s", name).isNull();
    }
    return tools;
  }

  private Set<String> migrations() throws Exception {
    var names = new TreeSet<String>();
    var lines = Files.readAllLines(Path.of("docs/codi/CODI_PARITY_ALLOWLIST.tsv"));
    assertThat(lines.getFirst()).isEqualTo("tool\treason\ttarget_date");
    for (var line : lines.subList(1, lines.size())) {
      var fields = line.split("\t", -1);
      assertThat(fields).hasSize(3);
      assertThat(fields[0]).matches("[a-z0-9_]+");
      assertThat(fields[1]).isNotBlank();
      assertThat(LocalDate.parse(fields[2])).isAfterOrEqualTo(LocalDate.now(ZoneId.of("Asia/Seoul")));
      assertThat(names.add(fields[0])).isTrue();
    }
    return names;
  }

  @Test
  void givenEqualOwnerGrants_whenBothClientsListTools_thenOnlyNamedMigrationsMayDiffer() throws Exception {
    // 이관 중인 도구 + 코디 대화에서 빼는 도구(Wiki와 같은 이름의 get_final_context, 이름 겹침 정리)
    var allowed = new TreeSet<>(migrations());
    allowed.add(CodiAgentMcp.WIKI_FINAL_CONTEXT);
    var differences = new TreeSet<String>();
    var inventory = new TreeSet<String>();
    for (String role : List.of("ADMIN", "TUTOR")) {
      for (var grant : List.of(scopes, Set.of("device:control"), Set.of("studio:read"), Set.<String>of())) {
        var identity = connect(role, grant);
        var external = catalog("fixture");
        try (var turn = codi.open(identity.principal(), 12, "app")) {
          var app = catalog(turn.bearer());
          var consentCard = app.remove(CodiAgentMcp.DEVICE_CONSENT);
          assertThat(consentCard != null).isEqualTo(!grant.contains(McpOAuth.DEVICE_CONTROL));
          assertThat(external).doesNotContainKey(CodiAgentMcp.DEVICE_CONSENT);
          // 코디 대화 턴 전용 읽기 도구(코디 대화의 승인 카드·코디에 보낸 사진을 읽는다): 외부 커넥터에는 없다(2026-12-13)
          app.remove(CodiAgentMcp.PENDING_APPROVALS);
          app.remove(CodiAgentMcp.RECENT_ATTACHMENT_VIEW);
          // 코디 방의 지난 대화 찾기(2026-12-14)도 코디 대화 턴 전용이다
          app.remove(CodiAgentMcp.PAST_CONVERSATIONS);
          // 비서방 영상 올리기 카드: 코디 앱 화면에 그리는 카드라 코디 대화 턴에만 있다(2026-12-14)
          app.remove(CodiAgentMcp.ROOM_VIDEO_CARD);
          // 한글 문서 만들기: 코디 방의 문서함에 남기고 코디 앱이 내려받는다(2026-12-16)
          app.remove(CodiAgentMcp.DOCUMENT);
          assertThat(external).doesNotContainKeys(CodiAgentMcp.PENDING_APPROVALS, CodiAgentMcp.RECENT_ATTACHMENT_VIEW,
              CodiAgentMcp.PAST_CONVERSATIONS, CodiAgentMcp.ROOM_VIDEO_CARD, CodiAgentMcp.DOCUMENT);
          // 코디 훈련 통로·바깥 Claude의 코디 손 지휘(2026-12-16)는 외부 커넥터 전용 도구다
          inventory.addAll(external.keySet());
          assertThat(app).doesNotContainKeys(McpGateway.EXTERNAL_ONLY.toArray(String[]::new));
          external.keySet().removeAll(McpGateway.EXTERNAL_ONLY);
          // 코디 쪽은 같은 도구·같은 입력 형식·같은 설명 전문이다(2026-12-14 설명 줄이기 철거)
          assertThat(external.entrySet()).containsAll(app.entrySet());
          var missing = new TreeSet<>(external.keySet());
          missing.removeAll(app.keySet());
          assertThat(allowed).containsAll(missing);
          differences.addAll(missing);
          inventory.addAll(external.keySet());
        }
      }
    }
    assertThat(differences).containsExactlyInAnyOrderElementsOf(allowed);

    // 지피지기 사례 등록(2026-12-23)은 원장이 연결한 뮤즈 전용이라 일반 외부 연결에도 코디에도 보이지 않는다
    assertThat(inventory).doesNotContain(McpNewstartTools.REGISTER);
    inventory.add(McpNewstartTools.REGISTER);

    // Keep the human evidence table complete even if an authorization change hides a tool in both clients.
    for (var tool : gateway.tools()) assertThat(inventory).contains((String)tool.get("name"));
    var documented = new TreeSet<String>();
    var row = Pattern.compile("^\\| `([a-z0-9_]+)` \\|.*");
    for (var line : Files.readAllLines(Path.of("docs/codi/CODI_PARITY_r1.md"))) {
      var match = row.matcher(line);
      if (match.matches()) assertThat(documented.add(match.group(1))).isTrue();
    }
    assertThat(documented).containsExactlyInAnyOrderElementsOf(inventory);
  }

  private JsonNode call(String bearer, String name, Map<String, ?> args) {
    return rpc(bearer, "tools/call", Map.of("name", name, "arguments", args));
  }

  @Test
  void givenSameSpokenCommand_whenClaudeThenCodiCall_thenEachDispatchesOneIdenticalRobotCommand() throws Exception {
    var identity = connect("TUTOR", Set.of(McpOAuth.DEVICE_CONTROL));
    var sentence = "학원 청소기 청소 시작해 줘";
    var args = Map.of("deviceId", "robot-fixture", "ownerRequest", sentence, "command", "START");
    when(lg.call(any(), eq("lg_control"), any())).thenReturn(Map.of("accepted", true));
    var external = call("fixture", "lg_control", args);
    assertThat(external.path("isError").asBoolean()).isFalse();
    try (var turn = codi.open(identity.principal(), 12, "app")) {
      turn.bindOwnerRequest(sentence);
      var app = call(turn.bearer(), "lg_control", args);
      assertThat(app.path("isError").asBoolean()).isFalse();
      assertThat(app.path("content")).isEqualTo(external.path("content"));
      assertThat(call(turn.bearer(), "lg_control", args).path("isError").asBoolean()).isTrue();
    }
    verify(lg, times(2)).call(any(), eq("lg_control"), eq(json.valueToTree(args)));
  }

  @Test
  void givenExternalDemoOwner_whenProposingPayment_thenOnlyOwnerDraftIsStored() {
    var identity = connect("TUTOR", Set.of(McpOAuth.COORD_DRAFT));
    var receipt = call("fixture", CodiDemoTools.PAYMENT, Map.of());
    assertThat(receipt.path("isError").asBoolean()).isFalse();
    verify(inbox).store(eq(identity.principal()), eq(12L), argThat(drafts ->
        drafts.size() == 1 && drafts.getFirst().grant().equals("external") && drafts.getFirst().tool().equals(CodiDemoTools.PAYMENT)));
    verify(tuition, never()).prepare(anyLong());
    connect("TUTOR", Set.of("studio:read"));
    assertThat(call("fixture", CodiDemoTools.PAYMENT, Map.of()).path("isError").asBoolean()).isTrue();
    verifyNoMoreInteractions(inbox);
  }

  @Test
  void givenEveryWikiWrite_whenCodiModelCallsWikiEndpointAndOwnerApproves_thenApplyRunsOnlyAfterCard() throws Exception {
    // given: 내신 Wiki 동의가 있는 원장의 코디 대화 턴
    var owner = connect("ADMIN", Set.of(McpOAuth.COORD_DRAFT, "wiki:read")).principal();
    for (String tool : List.of("save_final", "save_jikbo", "save_generated_test", "save_generated_questions",
        "save_class_insights", "register_weekly_exam_draft")) {
      var args = json.createObjectNode().put("school", "가상고").put("exam", "기말");
      when(wikiScope.rpc(any(), eq("prepare"), eq(tool), eq(args)))
          .thenReturn(json.createObjectNode().put("summary", tool + " 요약"));
      when(wikiScope.rpc(any(), eq("apply"), eq(tool), eq(args)))
          .thenReturn(json.createObjectNode().put("isError", false));
      try (var turn = codi.open(owner, 12, "app")) {
        // when: 모델이 /mcp/wiki로 저장을 부른다
        var http = new MockHttpServletRequest("POST", "/mcp/wiki");
        http.addHeader("Authorization", "Bearer " + turn.bearer());
        var response = controller.rpc(json.valueToTree(Map.of("jsonrpc", "2.0", "method", "tools/call", "id", 1,
            "params", Map.of("name", tool, "arguments", args))), http);

        // then: 카드만 생기고, 원장이 누른 뒤에만 Wiki에 쓴다
        assertThat(json.valueToTree(response.getBody()).toString()).contains("needs_confirmation");
        verify(wikiScope, never()).rpc(any(), eq("apply"), eq(tool), any());
        assertThat(turn.decisions()).singleElement().extracting(CodiAgentMcp.Decision::summary).isEqualTo(tool + " 요약");
        assertThat(codi.approve(owner, 12, "app", turn.decisions().getFirst()).toString()).contains("내신 Wiki에 저장했습니다");
        verify(wikiScope).rpc(any(), eq("apply"), eq(tool), eq(args));
      }
    }
  }

  @Test
  void givenAttachedPhotosAndWikiConsent_whenModelSavesMaterial_thenOwnerCardThenUpload() throws Exception {
    // given: 원장이 이 턴에 사진 두 장을 붙였고 내신 Wiki 동의가 있다
    var materials = mock(CodiWikiMaterials.class);
    ReflectionTestUtils.setField(codi, "wikiMaterials", materials);
    var owner = connect("TUTOR", Set.of(McpOAuth.COORD_DRAFT, "wiki:read")).principal();
    var staged = json.createObjectNode().put("school", "가상고").put("upload", "staged-key").put("files", 2);
    when(materials.stage(any(), any(), any()))
        .thenReturn(new CodiWikiMaterials.Draft(staged, "내신 Wiki 자료 올리기 · 가상고 · 파일 2장"));
    when(materials.apply(any(), eq(staged))).thenReturn(Map.of("saved", true, "message", "내신 Wiki에 자료를 올렸습니다."));
    try (var turn = codi.open(owner, 12, "app")) {
      assertThat(catalog(turn.bearer())).doesNotContainKey(CodiWikiMaterials.TOOL);
      turn.bindAttachments(List.of(new byte[] {1}, new byte[] {2}));

      // when
      var listed = catalog(turn.bearer());
      var reply = call(turn.bearer(), CodiWikiMaterials.TOOL, Map.of("school", "가상고", "grade", "고2", "year", 2026,
          "semester", "1학기", "exam", "기말", "material_type", "SCHOOL_PRINT"));

      // then: 목록에 보이고, 부르면 카드만 생기며 업로드는 원장이 누른 뒤
      assertThat(listed).containsKey(CodiWikiMaterials.TOOL);
      assertThat(reply.toString()).contains("AWAITING_OWNER_BUTTON");
      verify(materials, never()).apply(any(), any());
      var card = turn.decisions().getFirst();
      assertThat(card.displaySummary()).contains("가상고", "파일 2장");
      assertThat(codi.approve(owner, 12, "app", card).toString()).contains("내신 Wiki에 자료를 올렸습니다");
      verify(materials).apply(any(), eq(staged));
    }
  }

  @Test
  void givenAttachedPhotosWithoutWikiConsent_whenListingAndCalling_thenMaterialToolIsNotOffered() throws Exception {
    // given
    var materials = mock(CodiWikiMaterials.class);
    ReflectionTestUtils.setField(codi, "wikiMaterials", materials);
    var owner = connect("TUTOR", Set.of(McpOAuth.COORD_DRAFT)).principal();
    try (var turn = codi.open(owner, 12, "app")) {
      turn.bindAttachments(List.of(new byte[] {1}));
      // when
      var listed = catalog(turn.bearer());
      var reply = call(turn.bearer(), CodiWikiMaterials.TOOL, Map.of("school", "가상고"));
      // then
      assertThat(listed).doesNotContainKey(CodiWikiMaterials.TOOL);
      assertThat(reply.path("isError").asBoolean()).isTrue();
      verifyNoInteractions(materials);
    }
  }

  @Test
  void givenAttachedExamPhotosAndWikiConsent_whenModelRequestsHitReport_thenOwnerCardThenJobQueued() throws Exception {
    // given: 원장이 기출 시험지 사진을 붙였고 내신 Wiki 동의·작업 초안 권한이 있다
    var materials = mock(CodiWikiMaterials.class);
    ReflectionTestUtils.setField(codi, "wikiMaterials", materials);
    var owner = connect("TUTOR", Set.of(McpOAuth.COORD_DRAFT, "wiki:read")).principal();
    var staged = json.createObjectNode().put("school", "가상중").put("upload", "staged-key").put("files", 2)
        .put("purpose", CodiWikiMaterials.HIT_TOOL);
    when(materials.stageHitReport(any(), any(), any()))
        .thenReturn(new CodiWikiMaterials.Draft(staged, "적중률 리포트 맡기기 · 가상중 · 기출 시험지 2장"));
    when(materials.applyHitReport(any(), eq(staged))).thenReturn(Map.of("queued", true, "jobId", "job-1",
        "message", "적중률 리포트 작업을 맡겼습니다."));
    try (var turn = codi.open(owner, 12, "app")) {
      assertThat(catalog(turn.bearer())).doesNotContainKey(CodiWikiMaterials.HIT_TOOL);
      turn.bindAttachments(List.of(new byte[] {1}, new byte[] {2}));

      // when
      var listed = catalog(turn.bearer());
      var reply = call(turn.bearer(), CodiWikiMaterials.HIT_TOOL, Map.of("school", "가상중", "grade", "1학년", "year", 2026,
          "semester", "2학기", "exam", "기말고사"));

      // then: 목록에 보이고, 부르면 카드만 생기며 작업은 원장이 누른 뒤 원장 학원으로 맡겨진다
      assertThat(listed).containsKey(CodiWikiMaterials.HIT_TOOL);
      assertThat(reply.toString()).contains("AWAITING_OWNER_BUTTON");
      verify(materials, never()).applyHitReport(any(), any());
      var card = turn.decisions().getFirst();
      assertThat(card.displaySummary()).contains("적중률 리포트 맡기기", "기출 시험지 2장");
      assertThat(codi.approve(owner, 12, "app", card).toString()).contains("적중률 리포트 작업을 맡겼습니다");
      var principal = org.mockito.ArgumentCaptor.forClass(
          f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal.class);
      verify(materials).applyHitReport(principal.capture(), eq(staged));
      assertThat(principal.getValue().codiAcademyId()).isEqualTo(12L);
    }
  }

  @Test
  void givenAttachedPhotosWithoutDraftScope_whenListing_thenHitReportToolIsNotOffered() throws Exception {
    // given
    var materials = mock(CodiWikiMaterials.class);
    ReflectionTestUtils.setField(codi, "wikiMaterials", materials);
    var owner = connect("TUTOR", Set.of("wiki:read")).principal();
    try (var turn = codi.open(owner, 12, "app")) {
      turn.bindAttachments(List.of(new byte[] {1}));
      // when
      var listed = catalog(turn.bearer());
      var reply = call(turn.bearer(), CodiWikiMaterials.HIT_TOOL, Map.of("school", "가상중"));
      // then
      assertThat(listed).doesNotContainKey(CodiWikiMaterials.HIT_TOOL);
      assertThat(reply.path("isError").asBoolean()).isTrue();
      verifyNoInteractions(materials);
    }
  }

  @Test
  void givenWideOwnerGrant_whenUsingJipijigiAddress_thenOnlyCaseSearchAndRead() throws Exception {
    // given: 범위가 넓은 원장 연결로 지피지기 전용 주소를 부른다
    connect("ADMIN", scopes);
    java.util.function.BiFunction<String, Map<String, ?>, JsonNode> call = (method, params) -> {
      var http = new MockHttpServletRequest("POST", "/mcp/jipijigi");
      http.addHeader("Authorization", "Bearer fixture");
      var response = controller.rpc(json.valueToTree(Map.of("jsonrpc", "2.0", "method", method, "id", 1, "params", params)), http);
      assertThat(response.getStatusCode().value()).isEqualTo(200);
      return json.valueToTree(response.getBody()).path("result");
    };

    // when
    var hello = call.apply("initialize", Map.of());
    var tools = call.apply("tools/list", Map.of()).path("tools");
    var denied = call.apply("tools/call", Map.of("name", "read_newstart", "arguments", Map.of()));

    // then
    assertThat(hello.path("serverInfo").path("name").asText()).isEqualTo("F2R 지피지기");
    assertThat(hello.path("instructions").asText()).isEqualTo(McpServerGuide.JIPIJIGI);
    assertThat(tools.valueStream().map(t -> t.path("name").asText()).toList())
        .containsExactlyInAnyOrder("newstart_case_search", "newstart_case_read", "newstart_result_save");
    assertThat(denied.path("isError").asBoolean()).isTrue();
    assertThat(denied.toString()).contains("tool_not_granted");
  }

  @Test
  void givenOwnerGrant_whenUsingPcAddress_thenOnlyThePcToolMarkedAsActing() throws Exception {
    // given
    connect("ADMIN", scopes);

    // when
    var hello = pcRpc("initialize", Map.of());
    var tools = pcRpc("tools/list", Map.of()).path("tools");
    var denied = pcRpc("tools/call", Map.of("name", "codi_phone_step", "arguments", Map.of()));

    // then
    assertThat(hello.path("serverInfo").path("name").asText()).isEqualTo("F2R PC 코디");
    assertThat(hello.path("instructions").asText()).isEqualTo(McpServerGuide.PC);
    assertThat(tools.valueStream().map(t -> t.path("name").asText()).toList()).containsExactly("codi_pc_step");
    assertThat(tools.get(0).at("/annotations/readOnlyHint").asBoolean(true)).isFalse();
    assertThat(denied.path("isError").asBoolean()).isTrue();
    assertThat(denied.toString()).contains("tool_not_granted");
  }

  private JsonNode pcRpc(String method, Map<String, ?> params) {
    var http = new MockHttpServletRequest("POST", "/mcp/pc");
    http.addHeader("Authorization", "Bearer fixture");
    var response = controller.rpc(json.valueToTree(Map.of("jsonrpc", "2.0", "method", method, "id", 1, "params", params)), http);
    assertThat(response.getStatusCode().value()).isEqualTo(200);
    return json.valueToTree(response.getBody()).path("result");
  }

  @Test
  void givenTeacherGrant_whenUsingPcAddress_thenForbidden() {
    // given
    connect("TUTOR", Set.of(McpOAuth.COORD_DRAFT));
    var http = new MockHttpServletRequest("POST", "/mcp/pc");
    http.addHeader("Authorization", "Bearer fixture");

    // when
    var response = controller.rpc(json.valueToTree(Map.of("jsonrpc", "2.0", "method", "tools/list", "id", 1)), http);

    // then
    assertThat(response.getStatusCode().value()).isEqualTo(403);
  }

  @Test
  void givenGrantWithoutJipijigi_whenUsingJipijigiAddress_thenForbidden() {
    // given
    connect("TUTOR", Set.of("wiki:read"));
    var http = new MockHttpServletRequest("POST", "/mcp/jipijigi");
    http.addHeader("Authorization", "Bearer fixture");

    // when
    var response = controller.rpc(json.valueToTree(Map.of("jsonrpc", "2.0", "method", "tools/list", "id", 1)), http);

    // then
    assertThat(response.getStatusCode().value()).isEqualTo(403);
  }
}
