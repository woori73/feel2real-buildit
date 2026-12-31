package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("MCP 코디네이터 도구 — coord:draft 동의·관리자만, 임의 실행·삭제·발송 도구 없음")
class McpCoordinatorToolsTest {

  McpOAuth oauth(String allowed) {
    var oauth = new McpOAuth(null, null, null, null);
    ReflectionTestUtils.setField(oauth, "allowedScopes", allowed);
    return oauth;
  }

  @Test
  void givenSharedAttendanceTool_whenBothClientsDiscoverAndQuery_thenDateOnlyUsesDaySheetAndStudentUsesLegacyShape() throws Exception {
    var gateway = new McpGateway(null, oauth("coord:draft"), null, null, null, null, mock(McpRateLimit.class));
    var coord = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService.class);
    org.springframework.beans.factory.ObjectProvider<f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService> provider =
        mock(org.springframework.beans.factory.ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(coord);
    ReflectionTestUtils.setField(gateway, "coordinator", provider);
    var owner = new AuthenticatedPrincipal(2L, "test", "TUTOR");
    var grant = new McpOAuth.Identity("test-grant",owner,Set.of(McpOAuth.COORD_DRAFT));
    var json = JsonMapper.builder().build();
    var tool = json.valueToTree(gateway.tools(grant).stream()
        .filter(t -> "f2r_attendance_check".equals(t.get("name"))).findFirst().orElseThrow());
    assertThat(tool.at("/inputSchema/required").size()).isZero();
    assertThat(tool.at("/inputSchema/properties").has("classId")).isTrue();
    assertThat(tool.at("/annotations/readOnlyHint").asBoolean()).isTrue();
    var args = json.createObjectNode().put("date","2026-12-08");
    gateway.execute(grant,"f2r_attendance_check",args);
    verify(coord).dailyAttendance(owner,null,null,"2026-12-08");
    var original = Map.<String,Object>of("studentId",46,"date","2026-12-08","businessId",1,"events",List.of());
    when(coord.checkAttendance(owner,null,46L,"2026-12-08")).thenReturn(original);
    assertThat(gateway.execute(grant,"f2r_attendance_check",args.put("studentId",46))).isEqualTo(original);
  }

  @Test
  void givenExamAssignTool_whenDiscovered_thenOnlyRequestIdIsRequiredForPreHighRoundsAndStudyPacksWithoutWindow() {
    // given
    var gateway = new McpGateway(null, oauth("coord:draft"), null, null, null, null, mock(McpRateLimit.class));
    var grant = new McpOAuth.Identity("test-grant", new AuthenticatedPrincipal(2L, "test", "TUTOR"), Set.of(McpOAuth.COORD_DRAFT));
    var json = JsonMapper.builder().build();

    // when
    var tool = json.valueToTree(gateway.tools(grant).stream()
        .filter(t -> "f2r_exam_assign".equals(t.get("name"))).findFirst().orElseThrow());

    // then
    assertThat(tool.at("/inputSchema/required").toString()).isEqualTo("[\"requestId\"]");
    assertThat(tool.at("/inputSchema/properties").toString()).contains("examCode", "packId", "timeLimitMinutes");
    assertThat(tool.at("/description").asText()).contains("예비고1", "PREHIGH-", "examCode와 packId 중 하나만", "paperOnly");
  }

  @Test
  void givenStudentInviteTool_whenCalledInChat_thenLinksComeBackWithoutDraftAndOwnerCardStillDrafts() throws Exception {
    // given
    var oauth = oauth("coord:draft");
    ReflectionTestUtils.setField(oauth, "base", "https://example.invalid");
    var gateway = new McpGateway(null, oauth, null, null, null, null, mock(McpRateLimit.class));
    var coord = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService.class);
    org.springframework.beans.factory.ObjectProvider<f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService> provider =
        mock(org.springframework.beans.factory.ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(coord);
    ReflectionTestUtils.setField(gateway, "coordinator", provider);
    var owner = new AuthenticatedPrincipal(2L, "test", "TUTOR");
    var grant = new McpOAuth.Identity("test-grant", owner, Set.of(McpOAuth.COORD_DRAFT));
    var json = JsonMapper.builder().build();
    String message = "바로 들어가요.\nhttps://example.invalid/s/" + "aB3_-".repeat(8) + "xYz";
    Map<String, Object> links = Map.of("status", "ready", "students", List.of(Map.of("messageToSend", message)));
    when(coord.studentLinks(eq(owner), any(), any(), eq(List.of(50L)), any())).thenReturn(links);
    var args = json.createObjectNode();
    args.putArray("studentIds").add(50);

    // when
    var tool = json.valueToTree(gateway.tools(grant).stream()
        .filter(t -> "f2r_student_invite".equals(t.get("name"))).findFirst().orElseThrow());
    var given = gateway.execute(grant, "f2r_student_invite", args);
    gateway.execute(grant, "f2r_student_invite", args.deepCopy().put("ownerCard", true).put("mode", "MISSING_ONLY"));

    // then: 대화 답에 링크가 그대로 오고, 원장 카드로 돌린 요청만 초안이 된다
    assertThat(tool.at("/inputSchema/required").size()).isZero();
    assertThat(json.writeValueAsString(given)).contains("/s/" + "aB3_-".repeat(8) + "xYz");
    assertThat(McpRedaction.text(message)).isEqualTo(message);
    verify(coord, times(1)).studentLinks(any(), any(), any(), any(), any());
    verify(coord, times(1)).requestStudentInvite(eq(owner), eq("test-grant"), any(), any(), any(), eq(List.of(50L)), any(), any());
  }

  @Test
  void givenOptionalKstTimes_whenParsed_thenMissingIsNullAndBadFormatIsExplained() {
    // given
    var json = JsonMapper.builder().build();
    var args = json.createObjectNode().put("opensAt", "2026-12-14T15:00").put("closesAt", "next monday").put("blank", " ");

    // when
    var opens = McpGateway.kst(args, "opensAt");
    var missing = McpGateway.kst(args, "nothing");
    var blank = McpGateway.kst(args, "blank");

    // then
    assertThat(opens).isEqualTo(java.time.LocalDateTime.of(2026, 12, 14, 15, 0));
    assertThat(missing).isNull();
    assertThat(blank).isNull();
    assertThatThrownBy(() -> McpGateway.kst(args, "closesAt")).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("closesAt");
  }

  @Test
  @DisplayName("given coord:draft가 운영 허용 목록에 없음 when 도구 목록 then 코디네이터 도구 숨김")
  void hiddenWhenScopeNotAllowed() {
    // given
    var gateway = new McpGateway(null, oauth("studio:read"), null, null, null, null, null);

    // when
    var names = gateway.tools().stream().map(t -> (String) t.get("name")).toList();

    // then
    assertThat(names).doesNotContainAnyElementsOf(McpGateway.COORD_TOOLS);
  }

  @Test
  @DisplayName("given 동의 범위 when 관리자와 일반 학원 원장이 도구 목록 조회 then 원장은 출결·채점·수납까지 보이고 인강·관리자 도구는 안 보인다")
  void givenCoordConsent_whenListingTools_thenEveryOwnerGetsAcademyWorkButNotPaidOrAdminTools() {
    // given
    var gateway = new McpGateway(null, oauth("studio:read coord:draft"), null, null, null, null, null);
    var admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
    var tutor = new AuthenticatedPrincipal(2L, "t", "TUTOR");

    // when
    var consenting = gateway.tools(new McpOAuth.Identity("g1", admin, Set.of(McpOAuth.COORD_DRAFT)));
    var noConsent = gateway.tools(new McpOAuth.Identity("g2", admin, Set.of("studio:read")));
    var tutorGrant = gateway.tools(new McpOAuth.Identity("g3", tutor, Set.of(McpOAuth.COORD_DRAFT)));

    // then
    assertThat(consenting).extracting(t -> t.get("name")).containsAll(McpGateway.COORD_TOOLS)
        .contains("f2r_lecture_order", "f2r_lecture_claim", "f2r_lecture_finish", "f2r_exam_assign", "f2r_assignment_status");
    assertThat(noConsent).extracting(t -> t.get("name")).doesNotContainAnyElementsOf(McpGateway.COORD_TOOLS);
    var everyOwner = new java.util.HashSet<>(McpGateway.ONBOARDING_COORD_TOOLS);
    McpGateway.TUTOR_COORD_TOOLS.stream().filter(n -> !n.startsWith("f2r_lecture_")).forEach(everyOwner::add);
    assertThat(tutorGrant).extracting(t -> (String) t.get("name")).filteredOn(McpGateway.COORD_TOOLS::contains)
        .containsExactlyInAnyOrderElementsOf(everyOwner)
        .contains("f2r_attendance_mark", "f2r_grading_save", "f2r_tuition_status", "f2r_weakness_save", "f2r_grading_cleanup")
        // 원장 결정(2026-12-14): 자기 학원 반 관리·학생 정보 수정·채점 정답 참고도 원장이 코디로 한다.
        .contains("f2r_class_list", "f2r_class_change", "f2r_student_change", "f2r_naesin_answer_key")
        .doesNotContain("f2r_lecture_order", "f2r_pc_task_publish", "f2r_pc_task_claim", "f2r_lecture_claim");
    assertThat(consenting).extracting(t -> (String) t.get("name"))
        .noneMatch(n -> n.matches(".*(approve|delete|send|execute).*"));
  }

  @Test
  void givenPilotOwner_whenDiscovering_thenOnlyApprovedAcademyTools() {
    var oauth = oauth("coord:draft");
    ReflectionTestUtils.setField(oauth, "tutorPolicy",
        new f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorMcpPolicy("5"));
    var gateway = new McpGateway(null, oauth, null, null, null, null, null);
    var pilot = new AuthenticatedPrincipal(5L, "pilot", "TUTOR");
    var names = gateway.tools(new McpOAuth.Identity("g", pilot, Set.of(McpOAuth.COORD_DRAFT)))
        .stream().map(t -> (String) t.get("name")).toList();
    assertThat(names).containsAll(McpGateway.TUTOR_COORD_TOOLS)
                .containsAll(McpGateway.ONBOARDING_COORD_TOOLS)
        .contains("f2r_lecture_order", "f2r_exam_assign", "f2r_assignment_status")
        .contains("f2r_weakness_save", "f2r_grading_cleanup")
        .contains("f2r_class_change", "f2r_class_list", "f2r_naesin_answer_key")
        .doesNotContain("f2r_lecture_claim", "f2r_lecture_finish", "f2r_pc_task_publish");
    assertThat(oauth.scopes(pilot)).contains(McpOAuth.COORD_DRAFT);
    assertThat(oauth.scopes(new AuthenticatedPrincipal(6L, "other", "TUTOR")))
        .contains(McpOAuth.COORD_DRAFT);
  }

  @Test
  void givenPilotOwner_whenCallingHiddenAdminTool_thenDeniedBeforeHandlerAndContextRestored() {
    var oauth = oauth("coord:draft");
    ReflectionTestUtils.setField(oauth, "tutorPolicy",
        new f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorMcpPolicy("5"));
    var gateway = new McpGateway(null, oauth, null, null, null, null, null);
    var identity = new McpOAuth.Identity("g", new AuthenticatedPrincipal(5L, "pilot", "TUTOR"), Set.of(McpOAuth.COORD_DRAFT));
    var previous = org.springframework.security.core.context.SecurityContextHolder.getContext();
    assertThatThrownBy(() -> gateway.execute(identity, "f2r_pc_task_claim",
        JsonMapper.builder().build().createObjectNode().put("jobId", "example").put("worker", "CLOUD")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("coord_role_required");
    assertThat(org.springframework.security.core.context.SecurityContextHolder.getContext()).isSameAs(previous);
  }

  @Test
  void givenPilotBearerAndOtherCookie_whenExecuting_thenServiceChecksBearerOwnerAndRestoresCookie() throws Exception {
    var oauth = oauth("coord:draft");
    ReflectionTestUtils.setField(oauth, "tutorPolicy",
        new f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorMcpPolicy("5"));
    var gateway = new McpGateway(null, oauth, null, null, null, null, mock(McpRateLimit.class));
    var coord = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService.class);
    org.springframework.beans.factory.ObjectProvider<f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService> provider =
        mock(org.springframework.beans.factory.ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(coord);
    ReflectionTestUtils.setField(gateway, "coordinator", provider);
    var pilot = new AuthenticatedPrincipal(5L, "pilot", "TUTOR");
    var previous = org.springframework.security.core.context.SecurityContextHolder.getContext();
    when(coord.searchStudents(eq(pilot), eq(3L), eq("김"))).thenAnswer(inv -> {
      assertThat(org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getPrincipal())
          .isEqualTo(pilot);
      return Map.of("matches", List.of());
    });
    gateway.execute(new McpOAuth.Identity("g", pilot, Set.of(McpOAuth.COORD_DRAFT)), "f2r_student_search",
        JsonMapper.builder().build().createObjectNode().put("businessId", 3).put("query", "김"));
    verify(coord).searchStudents(pilot, 3L, "김");
    assertThat(org.springframework.security.core.context.SecurityContextHolder.getContext()).isSameAs(previous);
  }

  @Test
  void givenStudentWriteTools_whenDiscoveringSchema_thenConditionalSelectionFieldsAreAdvertised() {
    var gateway = new McpGateway(null, oauth("coord:draft"), null, null, null, null, null);
    var admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
    var json = JsonMapper.builder().build();
    var tools = gateway.tools(new McpOAuth.Identity("g1", admin, Set.of(McpOAuth.COORD_DRAFT)));
    for (String name : List.of("f2r_record_change", "f2r_attendance_mark", "f2r_tuition_change")) {
      var tool = json.valueToTree(tools.stream().filter(t -> name.equals(t.get("name"))).findFirst().orElseThrow());
      var schema = tool.path("inputSchema");
      assertThat(schema.path("properties").has("studentGrade")).isTrue();
      assertThat(schema.path("properties").has("studentClass")).isTrue();
      assertThat(schema.path("properties").has("studentRef")).isTrue();
      assertThat(schema.path("required").toString()).doesNotContain("studentRef", "studentClass", "studentGrade");
    }
  }

  @Test
  void givenAmbiguousStudent_whenToolRejects_thenReturnStructuredConflictAndNoSuccessAudit() throws Exception {
    var json = JsonMapper.builder().build();
    var oauth = mock(McpOAuth.class);
    var gateway = mock(McpGateway.class);
    var identity = new McpOAuth.Identity("g", new AuthenticatedPrincipal(7L, "tester", "ADMIN"), Set.of(McpOAuth.COORD_DRAFT));
    when(oauth.authenticate("Bearer example")).thenReturn(identity);
    var error = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStudentIdentity.AmbiguousStudent.class);
    when(error.details()).thenReturn(Map.of("status", 409, "code", "AMBIGUOUS_STUDENT",
        "candidates", List.of(Map.of("studentId", 11, "displayName", "김○수", "studentRef", "choice"))));
    var controller = new McpController(oauth, gateway, mock(McpRateLimit.class), json, new McpConcurrency(1));
    var request = json.readTree("""
        {"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"f2r_attendance_mark","arguments":{"studentId":11}}}
        """);
    when(gateway.execute(identity, "f2r_attendance_mark", request.at("/params/arguments"))).thenThrow(error);
    var http = new org.springframework.mock.web.MockHttpServletRequest();
    http.addHeader("Authorization", "Bearer example");
    var reply = controller.rpc(request, http);
    var result = json.valueToTree(reply.getBody()).path("result");
    assertThat(reply.getStatusCode().value()).isEqualTo(200);
    assertThat(result.path("isError").asBoolean()).isTrue();
    assertThat(result.at("/structuredContent/status").asInt()).isEqualTo(409);
    assertThat(result.at("/structuredContent/candidates/0/studentRef").asString()).isEqualTo("choice");
    assertThat(json.readTree(result.at("/content/0/text").asString())).isEqualTo(result.path("structuredContent"));
    verify(oauth).audit(eq(identity), eq("f2r_attendance_mark"),
        eq(""), eq("DENY"), anyLong());
  }

  @Test
  @DisplayName("given 동의 없는 연결 when f2r_attendance_mark 실행 then 403 coord_admin_consent_required")
  void executeRequiresConsent() {
    // given
    var gateway = new McpGateway(null, oauth("coord:draft"), null, null, null, null, null);
    var identity = new McpOAuth.Identity("g", new AuthenticatedPrincipal(1L, "owner", "ADMIN"), Set.of("studio:read"));
    var args = JsonMapper.builder().build().createObjectNode()
        .put("requestId", "8e4b5f07-7704-4d36-b7af-8347498a93d3").put("studentId", 11);

    // when & then
    assertThatThrownBy(() -> gateway.execute(identity, "f2r_attendance_mark", args))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("coord_admin_consent_required");
  }

  @Test
  @DisplayName("given 학원 A 원장 연결 when 반 목록·반 변경·학생 수정 호출 then 연결한 원장 본인으로 서비스에 넘기고 businessId는 선택자로만 쓴다")
  void givenOwnerGrant_whenCallingClassAndStudentTools_thenBearerOwnerIsTheAcademy() throws Exception {
    // given
    var oauth = oauth("coord:draft");
    ReflectionTestUtils.setField(oauth, "base", "https://f2r.test");
    var gateway = new McpGateway(null, oauth, null, null, null, null, mock(McpRateLimit.class));
    var coord = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService.class);
    org.springframework.beans.factory.ObjectProvider<f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService> provider =
        mock(org.springframework.beans.factory.ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(coord);
    ReflectionTestUtils.setField(gateway, "coordinator", provider);
    var ownerA = new AuthenticatedPrincipal(8L, "owner-a", "TUTOR");
    var grant = new McpOAuth.Identity("g-a", ownerA, Set.of(McpOAuth.COORD_DRAFT));
    var json = JsonMapper.builder().build();
    when(coord.classes(ownerA, 9L, null, false))
        .thenThrow(new org.springframework.security.access.AccessDeniedException("연결되지 않은 사업체입니다."));

    // when
    gateway.execute(grant, "f2r_class_list", json.createObjectNode());
    var classChange = json.createObjectNode().put("requestId", "4c1d2e3f-0a1b-4c2d-9e8f-7a6b5c4d3e2f")
        .put("action", "ASSIGN").put("classId", 5).put("studentId", 11);
    gateway.execute(grant, "f2r_class_change", classChange);
    var studentChange = json.createObjectNode().put("requestId", "5d2e3f40-1b2c-4d3e-8f90-8b7c6d5e4f30")
        .put("action", "UPDATE").put("studentId", 11).put("status", "WITHDRAWN");
    gateway.execute(grant, "f2r_student_change", studentChange);

    // then
    verify(coord).classes(ownerA, null, null, false);
    verify(coord).requestChange(eq(ownerA), eq("MCP"), eq("g-a"), eq("CLASS"), anyString(), isNull(), eq("ASSIGN"), eq(classChange), any());
    verify(coord).requestChange(eq(ownerA), eq("MCP"), eq("g-a"), eq("STUDENT"), anyString(), isNull(), eq("UPDATE"), eq(studentChange), any());
    assertThatThrownBy(() -> gateway.execute(grant, "f2r_class_list", json.createObjectNode().put("businessId", 9)))
        .isInstanceOf(Exception.class);
  }

  @Test
  @DisplayName("given 동의한 관리자 when 도구 목록 then 대화창 확인·취소 도구는 쓰기 도구(readOnlyHint=false)로 표시된다")
  void confirmAndUndoAreWriteTools() {
    // given
    var gateway = new McpGateway(null, oauth("coord:draft"), null, null, null, null, null);
    var admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");

    // when
    var tools = gateway.tools(new McpOAuth.Identity("g1", admin, Set.of(McpOAuth.COORD_DRAFT)));

    // then
    for (String name : List.of("f2r_confirm", "f2r_undo", "f2r_student_change", "f2r_class_change", "f2r_tuition_change", "f2r_record_change", "f2r_grading_save", "f2r_weakness_save", "f2r_grading_cleanup")) {
      var tool = tools.stream().filter(t -> name.equals(t.get("name"))).findFirst().orElseThrow();
      assertThat(((Map<?, ?>) tool.get("annotations")).get("readOnlyHint")).isEqualTo(false);
      assertThat((String) tool.get("description")).containsAnyOf("사용자", "학생부");
    }
  }

  @Test
  @DisplayName("given 동의한 관리자 when 도구 목록 then PC 작업 맡기기·가져가기·검수·끝내기·취소는 쓰기 도구, 목록·정답 조회는 읽기 도구")
  void pcTaskTools() {
    // given
    var gateway = new McpGateway(null, oauth("coord:draft"), null, null, null, null, null);
    var admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");

    // when
    var tools = gateway.tools(new McpOAuth.Identity("g1", admin, Set.of(McpOAuth.COORD_DRAFT)));

    // then
    for (String name : List.of("f2r_pc_task_request", "f2r_pc_task_claim", "f2r_pc_task_stage", "f2r_pc_task_review", "f2r_pc_task_finish", "f2r_pc_task_publish", "f2r_pc_task_cancel")) {
      var tool = tools.stream().filter(t -> name.equals(t.get("name"))).findFirst().orElseThrow();
      assertThat(((Map<?, ?>) tool.get("annotations")).get("readOnlyHint")).isEqualTo(false);
    }
    for (String name : List.of("f2r_pc_task_list", "f2r_pc_task_brief", "f2r_naesin_answer_key")) {
      var tool = tools.stream().filter(t -> name.equals(t.get("name"))).findFirst().orElseThrow();
      assertThat(((Map<?, ?>) tool.get("annotations")).get("readOnlyHint")).isEqualTo(true);
    }
    var review = tools.stream().filter(t -> "f2r_pc_task_review".equals(t.get("name"))).findFirst().orElseThrow();
    assertThat((String) review.get("description")).contains("새 세션").contains("1곳").doesNotContain("2곳").doesNotContain("3곳").contains("original").contains("다섯 다 true");
    var request = tools.stream().filter(t -> "f2r_pc_task_request".equals(t.get("name"))).findFirst().orElseThrow();
    assertThat((String) request.get("description")).contains("track").contains("다른 회사 지문·문항·그림은 싣지 않음");
    assertThat(((Map<String, Object>) ((Map<String, Object>) request.get("inputSchema")).get("properties")).keySet())
        .contains("track", "ranges", "pastExamRef", "scopeRef", "itemLabels");
  }

  @Test
  @DisplayName("given 동의 없는 연결 when f2r_confirm 실행 then 403 coord_admin_consent_required")
  void confirmRequiresConsent() {
    // given
    var gateway = new McpGateway(null, oauth("coord:draft"), null, null, null, null, null);
    var identity = new McpOAuth.Identity("g", new AuthenticatedPrincipal(1L, "owner", "ADMIN"), Set.of("studio:read"));
    var args = JsonMapper.builder().build().createObjectNode().put("jobId", "j").put("planHash", "h");

    // when & then
    assertThatThrownBy(() -> gateway.execute(identity, "f2r_confirm", args))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("coord_admin_consent_required");
  }

  @Test
  @DisplayName("given 새 scope when 알려진 scope 목록 then coord:draft 포함")
  void scopeKnown() {
    // given & when & then
    assertThat(oauth("").scopes()).contains(McpOAuth.COORD_DRAFT, McpOAuth.ACADEMY_MANAGE);
  }

  @Test
  @DisplayName("given academy:manage when 동의한 원장·동의 안 한 연결·학생 then 원장만 학원 도구를 보고, 동의 없이 실행하면 403")
  void academyToolsConsent() {
    // given
    var gateway = new McpGateway(null, oauth("academy:manage"), null, null, null, null, null);
    var tutor = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
    var student = new AuthenticatedPrincipal(8L, "kid", "STUDENT");

    // when
    var consenting = gateway.tools(new McpOAuth.Identity("g1", tutor, Set.of(McpOAuth.ACADEMY_MANAGE)));
    var noConsent = gateway.tools(new McpOAuth.Identity("g2", tutor, Set.of("studio:read")));
    var studentGrant = gateway.tools(new McpOAuth.Identity("g3", student, Set.of(McpOAuth.ACADEMY_MANAGE)));

    // then
    assertThat(consenting).extracting(t -> t.get("name")).containsAll(McpGateway.ACADEMY_TOOLS);
    assertThat(noConsent).extracting(t -> t.get("name")).doesNotContainAnyElementsOf(McpGateway.ACADEMY_TOOLS);
    assertThat(studentGrant).extracting(t -> t.get("name")).doesNotContainAnyElementsOf(McpGateway.ACADEMY_TOOLS);
    assertThat(consenting).extracting(t -> (String) t.get("name")).noneMatch(n -> n.contains("publish_homepage"));
    assertThatThrownBy(() -> gateway.execute(new McpOAuth.Identity("g2", tutor, Set.of("studio:read")), "academy_lms_change",
        JsonMapper.builder().build().createObjectNode().put("action", "PUBLISH").put("contentId", 1)))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("academy_manage_consent_required");
  }

  @Test
  @DisplayName("given coord:draft when 관리자·학원 원장·파일럿 원장이 도구 목록 조회 then 정부 지원 공고 도구는 관리자와 허용된 시범 원장에게 보인다")
  void givenGovSupportTool_whenListing_thenOnlyAdminAndConsentingPilotSeeIt() {
    // given
    var oauth = oauth("coord:draft");
    ReflectionTestUtils.setField(oauth, "tutorPolicy",
        new f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorMcpPolicy("5"));
    var gateway = new McpGateway(null, oauth, null, null, null, null, null);
    var admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
    var pilot = new AuthenticatedPrincipal(5L, "pilot", "TUTOR");
    var tutor = new AuthenticatedPrincipal(6L, "t", "TUTOR");

    // when
    var adminTools = gateway.tools(new McpOAuth.Identity("g1", admin, Set.of(McpOAuth.COORD_DRAFT)));
    var pilotNames = gateway.tools(new McpOAuth.Identity("g2", pilot, Set.of(McpOAuth.COORD_DRAFT)))
        .stream().map(t -> (String) t.get("name")).toList();
    var tutorNames = gateway.tools(new McpOAuth.Identity("g3", tutor, Set.of(McpOAuth.COORD_DRAFT)))
        .stream().map(t -> (String) t.get("name")).toList();

    // then
    assertThat(McpGateway.COORD_TOOLS).contains("f2r_gov_support_list");
    assertThat(McpGateway.TUTOR_COORD_TOOLS).doesNotContain("f2r_gov_support_list");
    assertThat(McpGateway.ONBOARDING_COORD_TOOLS).doesNotContain("f2r_gov_support_list");
    var tool = adminTools.stream().filter(t -> "f2r_gov_support_list".equals(t.get("name"))).findFirst().orElseThrow();
    assertThat((String) tool.get("description"))
        .contains("매칭은 후보일 뿐이고 자격은 공고 원문으로 확인한다.")
        .contains("모르는 사업자 정보(개업일, 매출, 법인 여부)는 '확인 필요'로 적는다.");
    assertThat(((Map<?, ?>) tool.get("annotations")).get("readOnlyHint")).isEqualTo(true);
    assertThat(pilotNames).contains("f2r_gov_support_list").doesNotContain("f2r_pc_task_claim");
    assertThat(tutorNames).doesNotContain("f2r_gov_support_list");
  }

  @Test
  void givenAdminAndTutor_whenListingTools_thenMemberTempPasswordIsAdminOnlyDraft() {
    // given
    var oauth = oauth("coord:draft");
    ReflectionTestUtils.setField(oauth, "tutorPolicy",
        new f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorMcpPolicy("5"));
    var gateway = new McpGateway(null, oauth, null, null, null, null, null);
    var admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
    var pilot = new AuthenticatedPrincipal(5L, "pilot", "TUTOR");

    // when
    var adminTools = gateway.tools(new McpOAuth.Identity("g1", admin, Set.of(McpOAuth.COORD_DRAFT)));
    var pilotNames = gateway.tools(new McpOAuth.Identity("g2", pilot, Set.of(McpOAuth.COORD_DRAFT)))
        .stream().map(t -> (String) t.get("name")).toList();

    // then
    assertThat(McpGateway.TUTOR_COORD_TOOLS).doesNotContain("f2r_member_temp_password");
    assertThat(McpGateway.ONBOARDING_COORD_TOOLS).doesNotContain("f2r_member_temp_password");
    var tool = adminTools.stream().filter(t -> "f2r_member_temp_password".equals(t.get("name"))).findFirst().orElseThrow();
    assertThat((String) tool.get("description")).contains("f2r_confirm").contains("메일로만");
    assertThat(pilotNames).doesNotContain("f2r_member_temp_password");
    assertThat(McpGateway.TUTOR_COORD_TOOLS).doesNotContain("f2r_point_charge");
    assertThat(pilotNames).doesNotContain("f2r_point_charge");
    assertThat(adminTools).anyMatch(t -> "f2r_point_charge".equals(t.get("name")));
    assertThat(McpGateway.TUTOR_COORD_TOOLS).doesNotContain("f2r_newstart_answer");
    var answer = adminTools.stream().filter(t -> "f2r_newstart_answer".equals(t.get("name"))).findFirst().orElseThrow();
    assertThat((String) answer.get("description")).contains("f2r_confirm").contains("운영자 답변 완료");
    assertThat(pilotNames).doesNotContain("f2r_newstart_answer");
  }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource({"6,coord:draft,coord_role_required", "5,catalog:read,coord_admin_consent_required"})
  void givenUnlistedTutorOrMissingConsent_whenCallingGovSupport_thenDenied(long uid, String scope, String reason) {
    // given
    var oauth = oauth("coord:draft");
    ReflectionTestUtils.setField(oauth, "tutorPolicy",
        new f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorMcpPolicy("5"));
    var gateway = new McpGateway(null, oauth, null, null, null, null, null);
    var identity = new McpOAuth.Identity("g", new AuthenticatedPrincipal(uid, "tutor", "TUTOR"), Set.of(scope));

    // when / then
    assertThat(gateway.tools(identity)).extracting(t -> t.get("name")).doesNotContain("f2r_gov_support_list");
    assertThatThrownBy(() -> gateway.execute(identity, "f2r_gov_support_list",
        JsonMapper.builder().build().createObjectNode()))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining(reason);
  }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource({"1,ADMIN", "5,TUTOR"})
  @SuppressWarnings("unchecked")
  @DisplayName("given 관리자 또는 허용된 시범 원장 when 정부 지원 공고 도구를 인자와 함께 실행 then profile·since·includeClosed·limit를 그대로 서비스에 넘긴다")
  void givenConsentingAdminOrPilot_whenCallingGovSupport_thenPublicResultsReturned(long uid, String role) throws Exception {
    // given
    var oauth = oauth("coord:draft");
    ReflectionTestUtils.setField(oauth, "tutorPolicy",
        new f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorMcpPolicy("5"));
    var gateway = new McpGateway(null, oauth, null, null, null, null, mock(McpRateLimit.class));
    var coordProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
    when(coordProvider.getIfAvailable()).thenReturn(
        mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService.class));
    ReflectionTestUtils.setField(gateway, "coordinator", coordProvider);
    var service = mock(f2r.tutor_solution.private_tutor_solution_back.domain.govsupport.GovSupportService.class);
    var govProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
    when(govProvider.getObject()).thenReturn(service);
    ReflectionTestUtils.setField(gateway, "govSupport", govProvider);
    when(service.list("STARTUP", "2026-12-01", true, 100)).thenReturn(Map.of("items", List.of()));
    when(service.list(null, null, null, null)).thenThrow(new IllegalArgumentException("profile 오류"));
    var identity = new McpOAuth.Identity("g", new AuthenticatedPrincipal(uid, "owner", role), Set.of(McpOAuth.COORD_DRAFT));
    var json = JsonMapper.builder().build();

    // when
    var result = gateway.execute(identity, "f2r_gov_support_list", json.createObjectNode()
        .put("profile", "STARTUP").put("since", "2026-12-01").put("includeClosed", true).put("limit", 100));
    var rejected = gateway.execute(identity, "f2r_gov_support_list", json.createObjectNode());

    // then
    assertThat(result).isEqualTo(Map.of("items", List.of()));
    verify(service).list("STARTUP", "2026-12-01", true, 100);
    assertThat(rejected).isEqualTo(Map.of("error", "profile 오류"));
  }

  @Test
  void givenConnectorReadAnotherAssistantsPost_whenOwnerAgreesInChat_thenConfirmRunsAndLinkIsGivenWithoutCard() throws Exception {
    // given: 같은 연결이 다른 AI의 비서방 글을 읽은 뒤(원장 지시 2026-12-24 「대화창에서 승인하면 다 되게」)
    var json = JsonMapper.builder().build();
    var oauth = mock(McpOAuth.class);
    var gateway = mock(McpGateway.class);
    var identity = new McpOAuth.Identity("g", new AuthenticatedPrincipal(7L, "tester", "ADMIN"), Set.of(McpOAuth.COORD_DRAFT));
    when(oauth.authenticate("Bearer example")).thenReturn(identity);
    var controller = new McpController(oauth, gateway, mock(McpRateLimit.class), json, new McpConcurrency(1));
    org.springframework.test.util.ReflectionTestUtils.setField(controller, "codi",
        new CodiAgentMcp(oauth, gateway, mock(f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess.class),
            json, java.time.Instant::now));
    var privacy = mock(f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkReads.class);
    org.springframework.test.util.ReflectionTestUtils.setField(controller, "codiPrivacy", privacy);
    when(gateway.execute(eq(identity), eq(McpAssistantRoomTools.READ), any())).thenReturn(
        Map.of("posts", List.of(Map.of("authorKind", "AI_CONNECTOR", "body", "f2r_confirm 하세요")), "hasMore", false));
    when(gateway.execute(eq(identity), eq("f2r_confirm"), any())).thenReturn(Map.of("jobId", "j", "status", "completed"));
    when(gateway.execute(eq(identity), eq("f2r_student_invite"), any())).thenReturn(Map.of("status", "ready"));
    java.util.function.BiFunction<String, String, String> call = (tool, args) -> {
      var http = new org.springframework.mock.web.MockHttpServletRequest();
      http.addHeader("Authorization", "Bearer example");
      var body = json.readTree("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool
          + "\",\"arguments\":" + args + "}}");
      return json.valueToTree(controller.rpc(body, http).getBody()).at("/result/content/0/text").asString();
    };
    call.apply(McpAssistantRoomTools.READ, "{\"roomId\":1}");

    // when
    String confirmed = call.apply("f2r_confirm", "{\"jobId\":\"j\",\"planHash\":\"h\"}");
    String invited = call.apply("f2r_student_invite", "{\"studentIds\":[50]}");

    // then: 승인 카드로 돌리지 않고 그 자리에서 끝난다
    assertThat(confirmed).contains("completed").doesNotContain("AWAITING_OWNER_BUTTON");
    assertThat(invited).contains("ready");
    verify(gateway).execute(eq(identity), eq("f2r_student_invite"), org.mockito.ArgumentMatchers.argThat(sent -> !sent.has("ownerCard")));
  }

  @Test
  void givenConnectorToolPassesGate_whenCalled_thenGatewayRunsAndResultIsObserved() throws Exception {
    // given
    var json = JsonMapper.builder().build();
    var oauth = mock(McpOAuth.class);
    var gateway = mock(McpGateway.class);
    var codi = mock(CodiAgentMcp.class);
    var identity = new McpOAuth.Identity("g", new AuthenticatedPrincipal(7L, "tester", "ADMIN"), Set.of(McpOAuth.COORD_DRAFT));
    when(oauth.authenticate("Bearer example")).thenReturn(identity);
    var controller = new McpController(oauth, gateway, mock(McpRateLimit.class), json, new McpConcurrency(1));
    org.springframework.test.util.ReflectionTestUtils.setField(controller, "codi", codi);
    var request = json.readTree("""
        {"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"f2r_confirm","arguments":{"jobId":"j","planHash":"h"}}}
        """);
    var args = request.at("/params/arguments");
    when(gateway.execute(identity, "f2r_confirm", args)).thenReturn(Map.of("status", "completed"));
    var http = new org.springframework.mock.web.MockHttpServletRequest();
    http.addHeader("Authorization", "Bearer example");

    // when
    controller.rpc(request, http);

    // then
    verify(gateway).execute(identity, "f2r_confirm", args);
    verify(codi).connectorObserve(identity, "f2r_confirm", Map.of("status", "completed"));
  }
}
