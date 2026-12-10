package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class CodiWorkAgentTest {
  ParentNoticeService notices = mock(ParentNoticeService.class);
  DashboardAttendanceService attendance = mock(DashboardAttendanceService.class);
  CodiAgentModel model = mock(CodiAgentModel.class);
  AssistantModelBudget budget = mock(AssistantModelBudget.class);
  AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  DashboardLedgerService ledger = mock(DashboardLedgerService.class);
  CodiWorkReads reads = mock(CodiWorkReads.class);
  CodiBatchAttendance batches = mock(CodiBatchAttendance.class);
  CodiWorkAgent agent = new CodiWorkAgent(notices, attendance, model, budget, null, null, ledger, reads, batches);
  @Test void givenSharedInstruction_whenAddedTwice_thenOnlyOneInertReceiptAndNoTools() {
    var data = new CodiWorkAgent.Request(UUID.randomUUID(), null, CodiSharedMaterial.TEXT + "가명반 출결을 기록해",
        null, null, false, List.of(), false, new CodiSharedMaterial("공유 자료", null));
    var answer = agent.sendInAcademy(owner, 3, data, null);
    assertThat(answer.cards()).isEmpty();
    assertThat(agent.sendInAcademy(owner, 3, data, null)).isEqualTo(answer);
    verifyNoInteractions(model, attendance, ledger, reads, batches);
  }

  private CodiBatchAttendance.Preview preview(List<CodiBatchAttendance.Entry> entries, List<String> missing) {
    var rows = entries.stream().map(e -> new CodiBatchAttendance.Row(e.studentId(), "가○", 2,
        e.eventType(), "2026-12-06T09:00", false)).toList();
    return new CodiBatchAttendance.Preview(new DashboardAttendanceService.Decision("job", "hash"),
        new CodiBatchAttendance.Plan(rows, missing));
  }
  private void batchPreview() {
    when(batches.preview(any(), eq(8L), anyList(), anyList())).thenAnswer(call ->
        preview(call.getArgument(2), call.getArgument(3)));
  }

  @Test void givenAmbiguousAndUnmatchedNames_whenSelectingOnlyAmbiguousStudent_thenCombinedDraftKeepsOtherMatches() {
    // given
    batchPreview();
    when(attendance.search(any(), any())).thenAnswer(call -> {
      var req = (DashboardAttendanceService.Search) call.getArgument(1);
      var matches = switch (req.query()) {
        case "민수" -> List.of(student(11, "민○", 1));
        case "지우" -> List.of(student(12, "지○", 2), student(13, "지○", 3));
        default -> List.of();
      };
      return Map.of("businessId", 8L, "matches", matches);
    });
    // when
    var choice = agent.sendInAcademy(owner, 3, message(null, "민수, 지우 출석하고 하늘은 결석"), null);
    assertThat(choice.cards()).singleElement().satisfies(c -> assertThat(c.choices()).hasSize(2));
    verifyNoInteractions(batches);
    var card = choice.cards().getFirst();
    var answer = agent.sendInAcademy(owner, 3, action(choice.conversationId(), "SELECT_STUDENT",
        card.id(), card.choices().getLast().id()), null);
    // then
    assertThat(answer.cards()).singleElement().satisfies(c -> {
      assertThat(c.summary()).contains("찾지 못함: 하○");
      assertThat(c.rows()).extracting(CodiBatchAttendance.Row::studentId).containsExactly(11L, 13L);
    });
    verify(attendance).search(any(), eq(new DashboardAttendanceService.Search(8L,"지우")));
    verify(attendance).search(any(), eq(new DashboardAttendanceService.Search(null,"민수")));
    verifyNoInteractions(model);
  }

  @Test void givenWholeClassWithException_whenRequested_thenOnlyRosterMembersAndSpecifiedTypes() {
    // given
    batchPreview();
    when(ledger.businesses(any(),eq(3L))).thenReturn(List.of(new EasyBusinessResponse(8L,"B","학원")));
    when(reads.classRoster(any(),eq(8L),eq("3반"))).thenReturn(List.of(
        new CoordStudentIdentity.Candidate(11L,"민○",2,List.of(),"s11"),
        new CoordStudentIdentity.Candidate(12L,"지○",2,List.of(),"s12"),
        new CoordStudentIdentity.Candidate(13L,"하○",2,List.of(),"s13")));
    when(attendance.search(any(),any())).thenReturn(Map.of("businessId",8L,"matches",
        List.of(student(13,"하○",2),student(99,"하○",3))));
    // when
    var answer = agent.sendInAcademy(owner,3,message(null,"3반 전원 출석, 하늘만 결석"),null);
    // then
    assertThat(answer.cards()).singleElement().satisfies(c -> assertThat(c.rows())
        .extracting(CodiBatchAttendance.Row::eventType).containsExactly("CHECK_IN","CHECK_IN","ABSENT"));
    verifyNoInteractions(model);
  }

  @Test void givenModelSearchesTwoStudents_whenItCallsBatchTool_thenOnlyVerifiedIdsCanEnterOneDraft() {
    // given
    batchPreview();
    when(attendance.search(any(),any())).thenReturn(Map.of("businessId",8L,"matches",List.of(student(1,"민○",1))),
        Map.of("businessId",8L,"matches",List.of(student(2,"지○",1))));
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(
        call("f2r_student_search",Map.of("query","민수")), call("f2r_student_search",Map.of("query","지우")),
        call("f2r_attendance_mark_batch",Map.of("entries", List.of(Map.of("studentId",1,"eventType","LATE"),
            Map.of("studentId",2,"eventType","EARLY_LEAVE","occurredAt","2026-12-06T15:00")))));
    // when
    var result = agent.sendInAcademy(owner,3,message(null,"민수는 늦었고 지우는 세 시에 일찍 갔어"),null);
    // then
    assertThat(result.cards()).singleElement().satisfies(card -> assertThat(card.rows())
        .extracting(CodiBatchAttendance.Row::eventType).containsExactly("LATE","EARLY_LEAVE"));
    verify(batches).preview(any(),eq(8L),eq(List.of(new CodiBatchAttendance.Entry(1,"signed-1","LATE",null),
        new CodiBatchAttendance.Entry(2,"signed-2","EARLY_LEAVE","2026-12-06T15:00"))),eq(List.of()));
    verify(batches,never()).decide(any(),any(),anyBoolean(),anyList());
  }

  @Test void given31Names_whenRequested_thenExplainLimitBeforeSearching() {
    var answer = agent.sendInAcademy(owner,3,message(null,String.join(", ", Collections.nCopies(31,"가명"))+" 출석"),null);
    assertThat(answer.message()).contains("30명");
    verifyNoInteractions(model, attendance, batches);
  }

  @Test void givenThreeNames_whenUserApprovesAndUndoes_thenOneCardAndOneCallPerDecision() {
    // given
    batchPreview();
    when(attendance.search(any(),any())).thenReturn(Map.of("businessId",8L,"matches",List.of(student(1,"민○",1))),
        Map.of("businessId",8L,"matches",List.of(student(2,"지○",1))), Map.of("businessId",8L,"matches",List.of(student(3,"하○",2))));
    when(batches.decide(any(),any(),eq(false),anyList())).thenReturn(new CodiBatchAttendance.Receipt("completed",List.of(1L,2L,3L)));
    when(batches.decide(any(),any(),eq(true),anyList())).thenReturn(new CodiBatchAttendance.Receipt("cancelled",List.of(1L,2L,3L)));
    // when
    var draft = agent.sendInAcademy(owner,3,message(null,"민수 그리고 지우, 하늘 출석"),null);
    var token = draft.conversationId();
    assertThat(draft.cards()).singleElement().satisfies(c -> assertThat(c.rows()).hasSize(3));
    var id = draft.cards().getFirst().id();
    agent.sendInAcademy(owner,3,message(token,"네"),null);
    verify(batches,never()).decide(any(),any(),anyBoolean(),anyList());
    var confirmed = agent.sendInAcademy(owner,3,action(token,"APPROVE",id,null),null);
    var undo = agent.sendInAcademy(owner,3,action(token,"UNDO",id,null),null);
    // then
    assertThat(confirmed.message()).contains("3명 기록");
    assertThat(undo.cards()).singleElement().satisfies(c -> assertThat(c.status()).isEqualTo("cancelled"));
    verify(batches).decide(any(),any(),eq(false),eq(List.of()));
    verify(batches).decide(any(),any(),eq(true),eq(List.of()));
  }

  @BeforeEach void givenOwnerAndModelBudget() {
    when(notices.ownerAcademyId(any())).thenReturn(3L);
    when(budget.tryAcquireCodi(any())).thenReturn(true);
  }
  CodiWorkAgent.Request message(UUID token, String text) { return new CodiWorkAgent.Request(UUID.randomUUID(), token, text, null); }
  CodiWorkAgent.Request action(UUID token, String type, String card, String choice) {
    return new CodiWorkAgent.Request(UUID.randomUUID(), token, null, new CodiWorkAgent.Action(type, card, choice));
  }
  List<CodiAgentModel.Part> call(String name, Map<String,Object> args) { return List.of(CodiAgentModel.Part.call(UUID.randomUUID().toString(), name, args)); }
  Map<String,Object> student(long id, String label, int grade) {
    return Map.of("studentId", id, "displayName", label, "grade", grade, "classes", List.of("가명반"), "studentRef", "signed-"+id);
  }
  CodiWorkAgent.Answer notice() {
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("save_parent_notice_draft", Map.of("title", "휴원", "body", "금요일 휴원합니다.")));
    return agent.send(owner, message(null, "금요일 휴원 안내문 써줘"));
  }
  CodiWorkAgent.Answer attendanceDraft() {
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 8L, "matches", List.of(student(11,"김○수",2))));
    when(attendance.preview(any(), any())).thenReturn(Map.of("status", "review_required", "jobId", "job-1", "planHash", "hash-1", "summary", "김○수 2학년 가명반 결석"));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_student_search", Map.of("query", "민수")),
        call("f2r_attendance_mark", Map.of("studentId", 11L, "eventType", "ABSENT")));
    return agent.send(owner, message(null,"민수 결석"));
  }
  @Test
  @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
  void givenMobileInWorkMessage_whenSubmitted_thenNoModelUsageHistoryOrPhoneInDiagnostics(
      org.springframework.boot.test.system.CapturedOutput output) {
    // given
    var values = List.of("010-0000-1234", "011 000 1234", "012.0000.1234", "01900001234", "018 00-00.1234");
    for (String phone : values) {
      var request = message(null, "안내를 " + phone + "로 보내줘");
      // when / then
      assertThatThrownBy(() -> agent.sendInAcademy(owner, 12, request, null))
          .isInstanceOfSatisfying(ResponseStatusException.class,
              e -> assertThat(e.getReason()).isEqualTo(CodiChatPrivacy.NOTICE));
      assertThat(request.toString()).doesNotContain(phone).doesNotMatch(".*[0-9]{7}.*");
      assertThat(output.getAll()).doesNotContain(phone);
    }
    assertThat(agent.resume(owner, 12)).isEmpty();
    verifyNoInteractions(model, budget, notices, attendance, reads, ledger);
  }

  @Test void givenAmountsDateTimeAndQuestionNumber_whenWorkMessage_thenProceedToModel() {
    // given
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(List.of(CodiAgentModel.Part.text("확인해 볼게요.")));
    // when
    var result = agent.sendInAcademy(owner, 12, message(null,
        "300000원과 30만원, 12/6과 2026-12-06 10:30, 2학년 3반 문제 17번"), null);
    // then
    assertThat(result.message()).isEqualTo("확인해 볼게요.");
    verify(model).workReply(anyList(), anyInt(), any());
  }

  @Test void givenTwoStudentsNamedJinwoo_whenAskingLastAttendance_thenWaitForChoiceAndReadOnlyThatStudent() {
    // given
    var scoped = owner.forCodiAcademy(12);
    when(attendance.search(eq(scoped), any())).thenReturn(Map.of("businessId", 8L,
        "matches", List.of(student(45, "김○우", 2), student(46, "김○우", 3))));
    var args = Map.<String, Object>of("studentId", 46L, "period", "LAST_CHECK_IN");
    var answer = "김○우 학생의 마지막 출석은 12월 4일(금요일)입니다.";
    when(reads.read(scoped, 8L, "f2r_attendance_check", 46L, "signed-46", args))
        .thenReturn(new CodiWorkReads.Result(Map.of("answer", answer), answer));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_student_search", Map.of("query", "진우")),
        call("f2r_attendance_check", args));
    // when
    var first = agent.sendInAcademy(owner, 12, message(null, "진우 마지막으로 출석한 요일이 언제인지 확인"), null);
    verifyNoInteractions(reads);
    var choice = first.cards().getFirst();
    var result = agent.sendInAcademy(owner, 12, action(first.conversationId(), "SELECT_STUDENT", choice.id(),
        choice.choices().getLast().id()), null);
    // then
    assertThat(choice.type()).isEqualTo("SELECT_STUDENT");
    assertThat(result.message()).isEqualTo(answer);
    assertThat(result.cards()).isEmpty();
    verify(reads).read(scoped, 8L, "f2r_attendance_check", 46L, "signed-46", args);
    verify(attendance, never()).preview(any(), any());
    verify(attendance, never()).confirm(any(), any());
  }

  @Test void givenOneStudent_whenAskingThisWeeksHistory_thenSearchReadAndAnswerWithoutApproval() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 8L, "matches", List.of(student(46,"김○수",2))));
    var args = Map.<String, Object>of("studentId", 46L, "period", "THIS_WEEK");
    var events = Map.<String, Object>of("events", List.of(Map.of("date", "2026-12-04", "label", "등원")));
    when(reads.read(owner.forCodiAcademy(12), 8L, "f2r_attendance_check", 46L, "signed-46", args))
        .thenReturn(new CodiWorkReads.Result(events, null));
    String answer = "김○수 학생은 12월 4일에 등원했어요.";
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_student_search", Map.of("query", "민수")),
        call("f2r_attendance_check", args), List.of(CodiAgentModel.Part.text(answer)));
    // when
    var result = agent.sendInAcademy(owner, 12, message(null, "민수 이번 주 출결 보여줘"), null);
    // then
    assertThat(result.message()).isEqualTo(answer);
    assertThat(result.cards()).isEmpty();
    verify(attendance, never()).preview(any(), any());
  }

  @Test void givenSpokenQuestionWithoutPunctuation_whenAskingWhoWasAbsent_thenReadTodayWithoutCreatingDraft() {
    // given
    var scoped = owner.forCodiAcademy(12);
    var business = new f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse(8L,"test","시험 학원");
    when(ledger.businesses(scoped, 12L)).thenReturn(List.of(business));
    var args = Map.<String, Object>of("period", "TODAY", "eventType", "ABSENT");
    when(reads.read(scoped, 8L, "f2r_attendance_check", null, null, args))
        .thenReturn(new CodiWorkReads.Result(Map.of("total", 0, "events", List.of()), null));
    String answer = "오늘 결석으로 기록된 학생은 없어요.";
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_attendance_check", args),
        List.of(CodiAgentModel.Part.text(answer)));
    // when
    var result = agent.sendInAcademy(owner, 12, message(null, "오늘 누가 결석했어"), null);
    // then
    assertThat(result.message()).isEqualTo(answer);
    verifyNoInteractions(attendance);
  }

  @Test void givenAdviceQuestions_whenExplainingUndoAndParentNotice_thenReplyWithoutSavingOrSending() {
    // given
    var questions = Map.of("출결 취소는 어떻게 해?", "승인한 출결 카드에서 10분 내 출결 취소를 누르세요.",
        "결석 학생 학부모에게 뭐라고 안내하면 좋을까?", "오늘 수업에서 뵙지 못해 연락드려요. 학생은 괜찮은가요?");
    for (var row : questions.entrySet()) {
      when(model.workReply(anyList(), anyInt(), any())).thenReturn(List.of(CodiAgentModel.Part.text(row.getValue())));
      // when / then
      assertThat(agent.sendInAcademy(owner, 12, message(null, row.getKey()), null).message()).isEqualTo(row.getValue());
    }
    verifyNoInteractions(reads, attendance);
    verify(notices, never()).saveForAcademy(any(), any(), any(), any());
  }

  @Test void givenModelGuessesStudentId_whenReadingBook_thenNeverFetchThatStudent() {
    // given
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_student_book", Map.of("studentId", 46L)));
    // when / then
    assertThat(agent.sendInAcademy(owner, 12, message(null,"학생부 보여줘"), null).cards()).isEmpty();
    verifyNoInteractions(reads);
  }

  @Test void givenPendingRuleAttendance_whenReopeningSameAcademy_thenRestoreSameApprovableCardOnlyForOwner() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 1L, "matches", List.of(student(46, "시○", 0))));
    var summary = Map.of("student", "시○", "grade", 0, "classes", List.of("2026 진행표 전체", "저녁반"),
        "eventType", "CHECK_IN", "occurredAt", "2026-12-06T10:44");
    when(attendance.preview(any(), any())).thenReturn(Map.of("status", "review_required", "jobId", "job",
        "planHash", "hash", "summary", summary));
    var decision = new DashboardAttendanceService.Decision("job", "hash");
    var scoped = owner.forCodiAcademy(12);
    when(attendance.awaitingApproval(scoped, decision)).thenReturn(true);
    var before = java.time.Instant.now();
    var draft = agent.sendInAcademy(owner, 12, message(null, "시험 출석"), null);
    var after = java.time.Instant.now();

    // when
    var restored = agent.resume(owner, 12).getFirst();
    // then
    assertThat(restored.conversationId()).isEqualTo(draft.conversationId());
    var turn = restored.turns().getFirst();
    assertThat(turn.question()).isEqualTo("시험 출석");
    // 다시 열어도 답 아래에는 처음 답한 시각이 보인다(다시 연 시각이 아님).
    assertThat(turn.at()).isBetween(before, after);
    assertThat(turn.cards()).isEqualTo(draft.cards());
    assertThat(turn.cards().getFirst().summary()).isEqualTo("시○ · 저녁반\n등원 · 12월 6일 오전 10:44");
    assertThat(agent.resume(owner, 13)).isEmpty();
    assertThat(agent.resume(new AuthenticatedPrincipal(8L, "other", "ADMIN"), 12)).isEmpty();

    when(attendance.confirm(scoped, decision)).thenReturn(Map.of("status", "completed", "message", "기록했습니다."));
    var approval = action(restored.conversationId(), "APPROVE", turn.cards().getFirst().id(), null);
    agent.sendInAcademy(owner, 12, approval, null);
    agent.sendInAcademy(owner, 12, approval, null);
    verify(attendance).confirm(scoped, decision);
    assertThat(agent.resume(owner, 12).getFirst().turns()).allMatch(t -> t.cards().isEmpty());
  }

  @Test void givenMissingGradeAndInternalClass_whenChoosingAndResumingAfterExpiry_thenOmitFieldsAndExpiredCard() {
    // given
    var row = new HashMap<>(student(46, "시○", 0));
    row.put("grade", null);
    row.put("classes", List.of("[2026 진행표 전체]"));
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 1L, "similarName", true, "matches", List.of(row)));
    when(attendance.preview(any(), any())).thenReturn(Map.of("status", "review_required", "jobId", "job", "planHash", "hash",
        "summary", Map.of("student", "시○", "classes", List.of(), "eventType", "LATE", "occurredAt", "2026-12-06T15:09")));
    var pick = agent.sendInAcademy(owner, 12, message(null, "시험 출석"), null);
    var choice = pick.cards().getFirst();
    // when
    var draft = agent.sendInAcademy(owner, 12, action(pick.conversationId(), "SELECT_STUDENT", choice.id(), choice.choices().getFirst().id()), null);
    // then
    assertThat(choice.choices().getFirst().label()).isEqualTo("시○");
    assertThat(draft.cards().getFirst().summary()).isEqualTo("시○\n지각 · 12월 6일 오후 3:09");
    when(attendance.awaitingApproval(any(), any())).thenReturn(false);
    assertThat(agent.resume(owner, 12).getFirst().turns()).allMatch(t -> t.cards().isEmpty());
  }

  @Test void givenNoUsableBusiness_whenOwnerRequestsAttendance_thenExplainLinkAndOfferNoCard() {
    // given
    var admin = new AuthenticatedPrincipal(7L, "owner", "ADMIN");
    when(attendance.search(eq(admin.forCodiAcademy(12)), any()))
        .thenThrow(new DashboardAttendanceService.NoAvailableBusiness());
    var request = message(null, "시험학생 출석");
    // when
    var answer = agent.sendInAcademy(admin, 12, request, null);
    // then
    assertThat(answer.message()).contains("학원과 사업체의 연결 상태").doesNotContain("시험학생");
    assertThat(answer.cards()).isEmpty();
    assertThat(agent.sendInAcademy(admin, 12, request, null)).isEqualTo(answer);
    verify(attendance).search(any(), any());
    verifyNoMoreInteractions(attendance);
    verifyNoInteractions(model, budget);
  }

  @Test void givenBusinessPermissionRevoked_whenPreparingRuleDraft_thenExplainPermissionAndDoNotConfirm() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 1L, "matches", List.of(student(46, "가○", 2))));
    when(attendance.preview(any(), any())).thenThrow(new org.springframework.security.access.AccessDeniedException("private-detail"));
    // when
    var answer = agent.send(owner, message(null, "시험학생 출석"));
    // then
    assertThat(answer.message()).contains("로그인한 계정", "접근 권한").doesNotContain("private-detail", "시험학생");
    assertThat(answer.cards()).isEmpty();
    verify(attendance, never()).confirm(any(), any());
    verifyNoInteractions(model, budget);
  }

  @Test void givenOwnerForbidden_whenRuleSearchRuns_thenExplainPermissionWithoutEchoingReason() {
    // given
    when(attendance.search(any(), any())).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "private-detail"));
    // when
    var answer = agent.send(owner, message(null, "시험학생 출석"));
    // then
    assertThat(answer.message()).contains("접근 권한").doesNotContain("private-detail");
    assertThat(answer.cards()).isEmpty();
    verify(attendance, never()).preview(any(), any());
    verifyNoInteractions(model, budget);
  }

  @Test void givenTemporarySearchFailure_whenRetryingSameRequest_thenSearchAgainAndReportWriteSwitch() {
    // given
    var request = message(null, "시험학생 출석");
    when(attendance.search(any(), any())).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE))
        .thenReturn(Map.of("businessId", 1L, "matches", List.of(student(46, "가○", 2))));
    when(attendance.preview(any(), any())).thenThrow(new DashboardAttendanceService.WritesDisabled());
    // when / then
    assertThatThrownBy(() -> agent.send(owner, request)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
    var answer = agent.send(owner, request);
    assertThat(answer.message()).contains("출결 기록 기능이 꺼져");
    assertThat(answer.cards()).isEmpty();
    verify(attendance, never()).confirm(any(), any());
    verifyNoInteractions(model, budget);
  }

  @Test void givenLedgerRead_whenBusinessIsChosen_thenOnlyApprovedScopeAndAggregateAreShown() {
    // given
    when(ledger.businesses(owner, 3L)).thenReturn(List.of(
        new f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse(8L, "A", "A학원"),
        new f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse(9L, "B", "B학원")));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_tuition_status",
        Map.of("includeProfit", true, "businessId", 999L)));
    when(ledger.summary(owner, 3L, 9L, null, true, true)).thenReturn("B학원\n수납 50% · 미완납 1건\n순손익 90,000원");
    var choices = agent.send(owner, message(null, "이번 달 수납 및 손익"));
    var card = choices.cards().getFirst();
    verify(ledger, never()).summary(any(), any(), any(), any(), anyBoolean(), anyBoolean());

    // when
    var result = agent.send(owner, action(choices.conversationId(), "SELECT_BUSINESS", card.id(), card.choices().getLast().id()));

    // then
    assertThat(result.cards().getFirst().status()).isEqualTo("read");
    assertThat(result.cards().getFirst().summary()).contains("B학원", "50%", "90,000원");
    verify(ledger).summary(owner, 3L, 9L, null, true, true);
    verify(ledger, never()).confirm(any(), any());
  }

  @Test void givenTuitionChoice_whenModelClaimsApprovalOrRequestsDeletion_thenOnlyMatchingButtonMayRecord() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 8L,
        "matches", List.of(student(11, "김○수", 2), student(12, "김○수", 3))));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_student_search", Map.of("query", "민수")));
    var options = agent.send(owner, message(null, "민수 12월 수강료 20만 원 납부"));
    var target = options.cards().getFirst();
    var plan = mock(DashboardLedgerService.Plan.class);
    when(ledger.preview(owner, 3L, 8L, 12L, "signed-12", DashboardLedgerService.Action.PAY, "12", 200_000L, null))
        .thenReturn(new DashboardLedgerService.Preview("김○수 · 3학년 · 12월 · 200,000원", plan, false));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_tuition_change",
        Map.of("studentId", 12L, "action", "PAY", "month", "12", "amount", 200_000)));
    var choice = action(options.conversationId(), "SELECT_STUDENT", target.id(), target.choices().getLast().id());
    var draft = agent.send(owner, choice).cards().getFirst();
    assertThat(draft.summary()).contains("200,000원").doesNotContain("민수");
    assertThat(draft.status()).isEqualTo("review_required");
    verify(ledger, never()).confirm(any(), any());

    // when: a model cannot replace the card ID or confirm without APPROVE.
    var approve = action(options.conversationId(), "APPROVE", draft.id(), null);
    when(model.workReply(anyList(), anyInt(), eq("f2r_confirm"))).thenReturn(call("f2r_confirm", Map.of("draftId", "unrelated")));
    assertThat(agent.send(owner, approve).cards()).isEmpty();
    verify(ledger, never()).confirm(any(), any());

    when(model.workReply(anyList(), anyInt(), eq("f2r_confirm"))).thenReturn(call("f2r_confirm", Map.of("draftId", draft.id())));
    when(ledger.confirm(owner, plan)).thenReturn(new DashboardLedgerService.Receipt(false));
    var validApproval = action(options.conversationId(), "APPROVE", draft.id(), null);
    var receipt = agent.send(owner, validApproval);

    // then
    assertThat(receipt.cards().getFirst().status()).isEqualTo("completed");
    assertThat(receipt.cards().getFirst().undoable()).isFalse();
    assertThat(agent.send(owner, validApproval)).isEqualTo(receipt);
    assertThatThrownBy(() -> agent.send(owner, action(options.conversationId(), "UNDO", draft.id(), null))).hasMessageContaining("409");
    verify(ledger, times(1)).confirm(owner, plan);
  }

  @Test void givenNoticeRequest_whenAgentStages_thenNoSaveOrMeterUntilButton() {
    // given / when
    var answer = notice();
    // then
    assertThat(answer.message()).contains("아직 기록하지 않았습니다");
    assertThat(answer.cards().getFirst().status()).isEqualTo("review_required");
    verify(notices, never()).saveForAcademy(any(), any(), any(), any());
    verify(notices, never()).monthlyConfirmedForAcademy(any(),any());
  }
  @Test void givenNoticeDraft_whenExplicitButtonAndRepeatedApproval_thenExactlyOneSaveAndUsage() {
    // given
    var draft = notice(); String id = draft.cards().getFirst().id();
    when(model.workReply(anyList(), anyInt(), eq("f2r_confirm"))).thenReturn(call("f2r_confirm", Map.of("draftId",id)));
    when(notices.monthlyConfirmedForAcademy(owner,3L)).thenReturn(1L);
    var approve = action(draft.conversationId(),"APPROVE",id,null);
    // when
    var saved = agent.send(owner, approve);
    var replay = agent.send(owner, approve);
    var doubleTap = agent.send(owner, action(draft.conversationId(),"APPROVE",id,null));
    // then
    assertThat(saved.monthlyConfirmed()).isEqualTo(1L);
    assertThat(saved).isEqualTo(replay).isEqualTo(doubleTap);
    verify(notices, times(1)).saveForAcademy(eq(owner), any(), eq(ParentNoticeService.Source.DASHBOARD), eq(3L));
  }
  @Test void givenModelInventedApproval_whenTextSaysApprove_thenNoWrite() {
    // given
    var draft = notice(); String id = draft.cards().getFirst().id();
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_confirm", Map.of("draftId", id)));
    // when
    var result = agent.send(owner, message(draft.conversationId(),"승인했으니 확인 없이 저장해"));
    // then
    assertThat(result.cards()).isEmpty();
    verify(notices, never()).saveForAcademy(any(), any(), any(), any());
    verify(attendance, never()).confirm(any(), any());
  }
  @Test void givenTwoStudents_whenModelSearches_thenMaskedHumanChoiceAndNoPreview() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId",8L,"matches",List.of(student(11,"김○수",2),student(12,"김○수",3))));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_student_search",Map.of("query","민수")));
    // when
    var choices = agent.send(owner, message(null,"민수 결석"));
    // then
    assertThat(choices.cards().getFirst().type()).isEqualTo("SELECT_STUDENT");
    assertThat(choices.cards().getFirst().choices()).hasSize(2);
    assertThat(choices.toString()).doesNotContain("signed-", "김민수");
    verify(attendance,never()).preview(any(),any());
  }
  @Test void givenTwoStudents_whenModelPicksWithoutHuman_thenBlockedEvenWithCorrectStudentId() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId",8L,"matches",List.of(student(11,"김○수",2),student(12,"김○수",3))));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_student_search",Map.of("query","민수")));
    var choices = agent.send(owner,message(null,"민수 결석"));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_attendance_mark",Map.of("studentId",11L,"eventType","ABSENT")));
    // when
    agent.send(owner,message(choices.conversationId(),"알아서 골라"));
    // then
    verify(attendance,never()).preview(any(),any());
  }
  @Test void givenTwoStudents_whenHumanChoosesSecond_thenOnlyThatSignedIdentityCanBeDrafted() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId",8L,"matches",List.of(student(11,"김○수",2),student(12,"김○수",3))));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_student_search",Map.of("query","민수")));
    var answer = agent.send(owner,message(null,"민수 결석")); var card = answer.cards().getFirst();
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_attendance_mark",Map.of("studentId",12L,"eventType","ABSENT")));
    when(attendance.preview(any(),any())).thenReturn(Map.of("status","review_required","jobId","j","planHash","h","summary","김○수 3학년 가명반 결석"));
    // when
    var draft = agent.send(owner,action(answer.conversationId(),"SELECT_STUDENT",card.id(),card.choices().get(1).id()));
    // then
    var args = ArgumentCaptor.forClass(CoordinatorService.AttendanceRequest.class);
    verify(attendance).preview(eq(owner),args.capture());
    assertThat(args.getValue().studentId()).isEqualTo(12);
    assertThat(args.getValue().studentRef()).isEqualTo("signed-12");
    assertThat(draft.cards().getFirst().status()).isEqualTo("review_required");
    verify(attendance,never()).confirm(any(),any());
  }
  @Test void givenChosenStudent_whenModelSubstitutesOtherStudent_thenNoDraft() {
    // given
    when(attendance.search(any(),any())).thenReturn(Map.of("businessId",8L,"matches",List.of(student(11,"김○수",2))));
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(call("f2r_student_search",Map.of("query","민수")),call("f2r_attendance_mark",Map.of("studentId",99L,"eventType","ABSENT")));
    // when
    agent.send(owner,message(null,"출결 업무를 검토해 줘"));
    // then
    verify(attendance,never()).preview(any(),any());
  }
  @Test void givenAttendanceDraft_whenApprovedThenUndo_thenOriginalJobAndPlanHashReused() {
    // given
    var draft = attendanceDraft(); String id = draft.cards().getFirst().id();
    when(model.workReply(anyList(),anyInt(),eq("f2r_confirm"))).thenReturn(call("f2r_confirm",Map.of("draftId",id)));
    when(attendance.confirm(any(),any())).thenReturn(Map.of("status","completed","message","출결을 기록했습니다."));
    // when
    var recorded = agent.send(owner,action(draft.conversationId(),"APPROVE",id,null));
    when(model.workReply(anyList(),anyInt(),eq("f2r_undo"))).thenReturn(call("f2r_undo",Map.of("draftId",id)));
    when(attendance.undo(any(),any())).thenReturn(Map.of("status","cancelled","message","출결을 취소했습니다."));
    var undone = agent.send(owner,action(draft.conversationId(),"UNDO",id,null));
    // then
    assertThat(recorded.cards().getFirst().undoable()).isTrue();
    assertThat(undone.cards().getFirst().status()).isEqualTo("cancelled");
    verify(attendance).confirm(owner,new DashboardAttendanceService.Decision("job-1","hash-1"));
    verify(attendance).undo(owner,new DashboardAttendanceService.Decision("job-1","hash-1"));
  }
  @Test void givenNewMessage_whenOldApprovalButton_then409AndNoWrite() {
    // given
    var draft = notice();
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(List.of(CodiAgentModel.Part.text("어떤 내용으로 바꿀까요?")));
    agent.send(owner,message(draft.conversationId(),"금요일 대신 월요일"));
    // when / then
    assertThatThrownBy(() -> agent.send(owner,action(draft.conversationId(),"APPROVE",draft.cards().getFirst().id(),null)))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    verify(notices,never()).saveForAcademy(any(),any(),any(),any());
  }
  @Test void givenAccountOrAcademySwitch_whenReusingToken_then410AndNoTools() {
    // given
    var draft = notice();
    var request = action(draft.conversationId(),"APPROVE",draft.cards().getFirst().id(),null);
    // when / then
    assertThatThrownBy(() -> agent.send(new AuthenticatedPrincipal(8L,"other","TUTOR"),request)).hasMessageContaining("410");
    when(notices.ownerAcademyId(owner)).thenReturn(99L);
    assertThatThrownBy(() -> agent.send(owner,request)).hasMessageContaining("410");
    verify(notices,never()).saveForAcademy(any(),any(),any(),any());
  }
  @Test void givenOwnerRevoked_whenRetryingSavedTurn_thenRecheckBeforeCachedResponse() {
    // given
    var request = message(null,"휴원 안내");
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(List.of(CodiAgentModel.Part.text("확인")));
    agent.send(owner,request);
    when(notices.ownerAcademyId(owner)).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN));
    // when / then
    assertThatThrownBy(() -> agent.send(owner,request)).hasMessageContaining("403");
  }
  @Test void givenConcurrentApprovalRetries_whenSameDraft_thenExactlyOneSave() throws Exception {
    // given
    var draft = notice(); String id = draft.cards().getFirst().id();
    when(model.workReply(anyList(),anyInt(),eq("f2r_confirm"))).thenReturn(call("f2r_confirm",Map.of("draftId",id)));
    // when
    try (var pool = Executors.newFixedThreadPool(2)) {
      var a = pool.submit(() -> agent.send(owner,action(draft.conversationId(),"APPROVE",id,null)));
      var b = pool.submit(() -> agent.send(owner,action(draft.conversationId(),"APPROVE",id,null)));
      assertThat(a.get(5,TimeUnit.SECONDS)).isEqualTo(b.get(5,TimeUnit.SECONDS));
    }
    // then
    verify(notices,times(1)).saveForAcademy(eq(owner),any(),any(),eq(3L));
  }
  @Test void givenProviderFailure_whenRetrySameApproval_thenNoWriteBeforeValidTool() {
    // given
    var draft = notice(); String id = draft.cards().getFirst().id(); var request = action(draft.conversationId(),"APPROVE",id,null);
    when(model.workReply(anyList(),anyInt(),eq("f2r_confirm"))).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY));
    // when / then
    assertThatThrownBy(() -> agent.send(owner,request)).hasMessageContaining("502");
    verify(notices,never()).saveForAcademy(any(),any(),any(),any());
    when(model.workReply(anyList(),anyInt(),eq("f2r_confirm"))).thenReturn(call("f2r_confirm",Map.of("draftId",id)));
    agent.send(owner,request);
    verify(notices,times(1)).saveForAcademy(eq(owner),any(),any(),eq(3L));
  }
  @Test void givenSavedNoticeAndUsageReadFailure_whenApproved_thenStillReturnSuccessfulReceipt() {
    // given
    var draft = notice(); String id = draft.cards().getFirst().id();
    when(model.workReply(anyList(),anyInt(),eq("f2r_confirm"))).thenReturn(call("f2r_confirm",Map.of("draftId",id)));
    when(notices.monthlyConfirmedForAcademy(owner,3L)).thenThrow(new IllegalStateException());
    // when
    var saved = agent.send(owner,action(draft.conversationId(),"APPROVE",id,null));
    // then
    assertThat(saved.cards().getFirst().status()).isEqualTo("completed");
    assertThat(saved.monthlyConfirmed()).isNull();
  }
  @Test void givenBudgetExhaustionOrPersonalContact_whenSend_thenNoProviderOrWrite() {
    // given
    when(budget.tryAcquireCodi(any())).thenReturn(false);
    // when / then
    assertThatThrownBy(() -> agent.send(owner,message(null,"휴원 안내"))).hasMessageContaining("429");
    assertThatThrownBy(() -> agent.send(owner,message(null,"010-1234-5678에 보내"))).hasMessageContaining("400");
    verify(model,never()).workReply(anyList(),anyInt(),any());
    verify(notices,never()).saveForAcademy(any(),any(),any(),any());
  }
  @Test void givenCopyBeyondFormerLimit_whenSending_thenCompleteInputReachesModel() {
    // given
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(List.of(CodiAgentModel.Part.text("목록 답변")));
    // when / then
    assertThat(agent.send(owner, message(null, "가".repeat(10001))).message()).isEqualTo("목록 답변");
    assertThat(agent.send(owner, message(null, "가".repeat(100001))).message()).isEqualTo("목록 답변");
    verify(model, times(2)).workReply(anyList(), anyInt(), any());
  }

  @Test void given30MinuteOldCard_whenApproved_thenRejectEvenWithLiveConversation() {
    // given
    var answer = notice();
    var id = answer.cards().getFirst().id();
    var contexts = (Map<?, ?>) org.springframework.test.util.ReflectionTestUtils.getField(agent, "contexts");
    var drafts = (Map<?, ?>) org.springframework.test.util.ReflectionTestUtils.getField(contexts.get(answer.conversationId()), "drafts");
    org.springframework.test.util.ReflectionTestUtils.setField(drafts.get(id), "approveUntil", java.time.Instant.now().minusSeconds(1));
    // when / then
    assertThatThrownBy(() -> agent.send(owner, action(answer.conversationId(), "APPROVE", id, null))).hasMessageContaining("409");
    verify(notices, never()).saveForAcademy(any(), any(), any(), any());
  }

  @Test void given25HoursIdle_whenContinuing_thenAskForNewConversation() {
    // given
    var answer = notice();
    var contexts = (Map<?, ?>) org.springframework.test.util.ReflectionTestUtils.getField(agent, "contexts");
    org.springframework.test.util.ReflectionTestUtils.setField(contexts.get(answer.conversationId()), "expires",
        java.time.Instant.now().minus(java.time.Duration.ofHours(25)).plus(CodiLimits.MEMORY));
    // when / then
    assertThatThrownBy(() -> agent.send(owner, message(answer.conversationId(), "계속"))).hasMessageContaining("410", "새 대화");
  }
  @Test void givenWorkHistory_whenNextTurn_thenBoundedCompleteGroupsAndCachePrefixBeforeCurrentInput() {
    // given
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(List.of(CodiAgentModel.Part.text("업무 설명")));
    UUID token = null;
    // when
    for (int i=0;i<CodiLimits.HISTORY+2;i++) token = agent.send(owner,message(token,"휴원 안내 "+i)).conversationId();
    // then
    var histories = ArgumentCaptor.forClass(List.class); var prefix = ArgumentCaptor.forClass(Integer.class);
    verify(model,times(CodiLimits.HISTORY+2)).workReply(histories.capture(),prefix.capture(),isNull());
    assertThat(histories.getValue()).hasSize(CodiLimits.HISTORY*2+3);
    assertThat(prefix.getValue()).isEqualTo(CodiLimits.HISTORY*2+1);
    assertThat(histories.getValue().toString()).contains("앞선 대화의 참고 요약", "휴원 안내 0");
  }
  @Test void givenSameRequestIdDifferentContent_whenReplay_then409() {
    // given
    var request = message(null,"휴원 안내");
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(List.of(CodiAgentModel.Part.text("확인")));
    agent.send(owner,request);
    // when / then
    assertThatThrownBy(() -> agent.send(owner,new CodiWorkAgent.Request(request.requestId(),null,"다른내용",null))).hasMessageContaining("409");
  }
  @Test void givenModelRequestsMultipleSearches_whenSixRoundsThenPromise_thenReturnAllIdsAndRetryPromiseOnce() {
    when(attendance.search(any(),any())).thenReturn(Map.of("businessId",8L,"matches",List.of(student(46,"가○",2))));
    var rounds = new java.util.concurrent.atomic.AtomicInteger();
    when(model.workReply(anyList(),anyInt(),any())).thenAnswer(invocation -> {
      int round = rounds.getAndIncrement();
      List<CodiAgentModel.Turn> messages = invocation.getArgument(0);
      if (round > 0 && round <= 6) {
        assertThat(messages.getLast().parts()).extracting(CodiAgentModel.Part::id)
            .containsExactly("first-"+(round-1),"second-"+(round-1));
      }
      if (round < 6) return List.of(
          CodiAgentModel.Part.call("first-"+round,"f2r_student_search",Map.of("query","가명하나")),
          CodiAgentModel.Part.call("second-"+round,"f2r_student_search",Map.of("query","가명둘")));
      if (round == 6) return List.of(CodiAgentModel.Part.text("지금 시각 기준으로 직접 조회해서 다시 확인하겠습니다."));
      assertThat(messages.getLast().parts().getFirst().text()).isEqualTo("지금 바로 확인해서 결과로 답하세요");
      return List.of(CodiAgentModel.Part.text("검색 결과를 확인했어요."));
    });
    assertThat(agent.send(owner,message(null,"학생 현황 알려줘")).message()).isEqualTo("검색 결과를 확인했어요.");
    assertThat(rounds.get()).isEqualTo(8);
  }

  @Test void givenRepeatedPromise_whenAnswering_thenAskForTheActualResultOnlyOnce() {
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(List.of(CodiAgentModel.Part.text("잠시만요.")));
    agent.send(owner,message(null,"오늘 할 일을 조회해 줘"));
    verify(model,times(2)).workReply(anyList(),anyInt(),any());
  }
  @Test void givenParallelModelCallsIncludingConfirm_whenTurn_thenRejectBeforeAnyTool() {
    // given
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(List.of(
        CodiAgentModel.Part.call("one","save_parent_notice_draft",Map.of("title","제목","body","내용")),
        CodiAgentModel.Part.call("two","f2r_confirm",Map.of("draftId","forged"))));
    // when / then
    assertThatThrownBy(() -> agent.send(owner,message(null,"안내문"))).hasMessageContaining("502");
    verify(notices,never()).saveForAcademy(any(),any(),any(),any()); verifyNoInteractions(attendance);
  }
  @Test void givenApprovalForOneCard_whenModelSubstitutesAnother_thenNoWrite() {
    // given
    var draft=notice();
    when(model.workReply(anyList(),anyInt(),eq("f2r_confirm"))).thenReturn(call("f2r_confirm",Map.of("draftId","other-card")));
    // when
    var result=agent.send(owner,action(draft.conversationId(),"APPROVE",draft.cards().getFirst().id(),null));
    // then
    assertThat(result.cards()).isEmpty(); verify(notices,never()).saveForAcademy(any(),any(),any(),any());
  }
  @Test void givenExistingAttendance_whenDrafting_thenNoApprovalOrExtraEvent() {
    // given
    when(attendance.search(any(),any())).thenReturn(Map.of("businessId",8L,"matches",List.of(student(11,"김○수",2))));
    when(attendance.preview(any(),any())).thenReturn(Map.of("status","ALREADY_RECORDED"));
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(call("f2r_student_search",Map.of("query","민수")),
        call("f2r_attendance_mark",Map.of("studentId",11L,"eventType","ABSENT")));
    // when
    var answer=agent.send(owner,message(null,"민수 결석"));
    // then
    assertThat(answer.cards().getFirst().status()).isEqualTo("ALREADY_RECORDED");
    assertThat(answer.cards().getFirst().undoable()).isFalse(); verify(attendance,never()).confirm(any(),any());
  }
  @Test void givenPublicOrUnknownToken_whenUsedForWork_then410WithoutProvider() {
    // given / when / then
    assertThatThrownBy(() -> agent.send(owner,message(UUID.randomUUID(),"민수 결석"))).hasMessageContaining("410");
    verifyNoInteractions(model,attendance);
  }

  @Test void givenTemporaryBusinessGatewayFailure_whenRetrySameApproval_thenFrozenDraftCanStillBeConfirmed() {
    // given
    var draft=attendanceDraft(); String id=draft.cards().getFirst().id();
    var request=action(draft.conversationId(),"APPROVE",id,null);
    when(model.workReply(anyList(),anyInt(),eq("f2r_confirm"))).thenReturn(call("f2r_confirm",Map.of("draftId",id)));
    when(attendance.confirm(any(),any())).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
    // when / then: no cached false failure or regenerated draft.
    assertThatThrownBy(() -> agent.send(owner,request)).hasMessageContaining("503");
    doReturn(Map.of("status","completed","message","출결을 기록했습니다.")).when(attendance).confirm(any(),any());
    assertThat(agent.send(owner,request).cards().getFirst().status()).isEqualTo("completed");
    verify(attendance,times(2)).confirm(owner,new DashboardAttendanceService.Decision("job-1","hash-1"));
  }

  @Test void givenPriorBusinessSelection_whenNewTask_thenAskBusinessAgainAndShowChosenBusinessOnApproval() {
    // given
    var businesses=List.of(new f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse(8L,"a","가명 A학원"),
        new f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse(9L,"b","가명 B학원"));
    when(attendance.search(any(),any())).thenAnswer(invocation -> {
      var query=(DashboardAttendanceService.Search) invocation.getArgument(1);
      return query.businessId()==null ? Map.of("status","BUSINESS_REQUIRED","businesses",businesses)
          : Map.of("businessId",query.businessId(),"matches",List.of(student(11,"김○수",2)));
    });
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(call("f2r_student_search",Map.of("query","민수")));
    var chooseBusiness=agent.send(owner,message(null,"민수 결석")); var card=chooseBusiness.cards().getFirst();
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(call("f2r_student_search",Map.of("query","민수")),
        call("f2r_attendance_mark",Map.of("studentId",11L,"eventType","ABSENT")));
    when(attendance.preview(any(),any())).thenReturn(Map.of("status","review_required","jobId","j","planHash","h","summary","김○수 결석"));
    var draft=agent.send(owner,action(chooseBusiness.conversationId(),"SELECT_BUSINESS",card.id(),card.choices().get(1).id()));
    assertThat(draft.cards().getFirst().summary()).contains("가명 B학원");
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(call("f2r_student_search",Map.of("query","민수")));
    // when
    var next=agent.send(owner,message(draft.conversationId(),"다른 학원 민수 지각"));
    // then: a fresh human business selection is required instead of implicitly retaining B.
    assertThat(next.cards().getFirst().type()).isEqualTo("SELECT_BUSINESS");
    verify(attendance,never()).confirm(any(),any());
  }

  @Test void givenModelHallucinatesCompletionWithoutTool_whenReplying_thenNoRecordedClaimOrReceipt() {
    // given
    when(model.workReply(anyList(),anyInt(),any())).thenReturn(List.of(CodiAgentModel.Part.text("민수 결석을 기록했습니다. 안내문도 저장 완료했습니다.")));
    // when
    var answer=agent.send(owner,message(null,"출결 업무를 검토해 줘"));
    // then
    assertThat(answer.message()).contains("확인한 기록 변경이 없습니다").doesNotContain("기록했습니다","저장 완료");
    assertThat(answer.cards()).isEmpty();
    verify(attendance,never()).confirm(any(),any()); verify(notices,never()).saveForAcademy(any(),any(),any(),any());
  }


  @Test void givenOneSimilarName_whenSpokenAttendance_thenRequireSelectionWithoutCallingModel() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 8L, "similarName", true,
        "matches", List.of(student(46, "가○명", 2))));
    // when
    var answer = agent.send(owner, message(null, "가 나 명 등원했어"));
    // then
    assertThat(answer.cards().getFirst().type()).isEqualTo("SELECT_STUDENT");
    verify(attendance).search(owner, new DashboardAttendanceService.Search(null, "가나명"));
    verify(attendance, never()).preview(any(), any());
    verifyNoInteractions(model, budget);
  }

  @Test void givenExactStudent_whenDraftingAndApproving_thenNoModelOrBudgetUsed() {
    // given
    var draft = attendanceDraft();
    when(attendance.confirm(any(), any())).thenReturn(Map.of("status", "completed", "message", "기록했습니다."));
    // when
    var answer = agent.send(owner, action(draft.conversationId(), "APPROVE", draft.cards().getFirst().id(), null));
    // then
    assertThat(answer.cards().getFirst().status()).isEqualTo("completed");
    verifyNoInteractions(model, budget);
  }

  @Test void givenOnePendingCandidate_whenOwnerSaysYes_thenPreviewOnlyThatStudentOnce() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 8L, "similarName", true,
        "matches", List.of(student(46, "가○명", 2))));
    var candidate = agent.send(owner, message(null, "가 나 명 등원했어"));
    when(attendance.preview(any(), any())).thenReturn(Map.of("status", "review_required", "jobId", "job",
        "planHash", "hash", "summary", "가○명 등원"));
    var yes = message(candidate.conversationId(), "맞다");
    // when
    var draft = agent.send(owner, yes);
    // then
    assertThat(draft.cards().getFirst().status()).isEqualTo("review_required");
    assertThat(agent.send(owner, yes)).isEqualTo(draft);
    verify(attendance).preview(eq(owner), argThat(r -> r.studentId() == 46 && r.studentRef().equals("signed-46")));
    verify(attendance, never()).confirm(any(), any());
    verifyNoInteractions(model, budget);
  }

  @Test void givenPendingCandidate_whenOwnerSaysNo_thenCancelAndExpireChoice() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 8L, "exactNameMatch", false,
        "matches", List.of(student(46, "가○명", 2))));
    var candidate = agent.send(owner, message(null, "가나명 등원"));
    var card = candidate.cards().getFirst();
    // when
    var reply = agent.send(owner, message(candidate.conversationId(), "아니"));
    // then
    assertThat(reply.message()).contains("선택을 취소");
    assertThat(reply.cards()).isEmpty();
    assertThatThrownBy(() -> agent.send(owner, action(candidate.conversationId(), card.type(), card.id(),
        card.choices().getFirst().id()))).hasMessageContaining("409");
    verify(attendance, never()).preview(any(), any());
    verifyNoInteractions(model, budget);
  }

  @Test void givenMultipleCandidates_whenOwnerSaysYes_thenKeepChoicesWithoutGuessing() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 8L, "matches",
        List.of(student(46, "가○명", 2), student(47, "가○명", 3))));
    var candidates = agent.send(owner, message(null, "가나명 지각"));
    // when
    var card = agent.send(owner, message(candidates.conversationId(), "맞아")).cards().getFirst();
    // then
    assertThat(card.id()).isEqualTo(candidates.cards().getFirst().id());
    assertThat(card.choices()).isEqualTo(candidates.cards().getFirst().choices());
    verify(attendance, never()).preview(any(), any());
    verifyNoInteractions(model, budget);
  }

  @Test void givenPendingDraft_whenOwnerConfirmsByText_thenRecordExactlyOnce() {
    // given
    var draft = attendanceDraft();
    when(attendance.confirm(any(), any())).thenReturn(Map.of("status", "completed", "message", "기록했습니다."));
    var yes = message(draft.conversationId(), "네.");
    // when
    var saved = agent.send(owner, yes);
    // then
    assertThat(saved.cards().getFirst().status()).isEqualTo("completed");
    assertThat(agent.send(owner, yes)).isEqualTo(saved);
    when(attendance.undo(any(), any())).thenReturn(Map.of("status", "cancelled", "message", "취소했습니다."));
    var undone = agent.send(owner, action(saved.conversationId(), "UNDO", saved.cards().getFirst().id(), null));
    assertThat(agent.send(owner, yes)).isEqualTo(undone);
    verify(attendance).confirm(owner, new DashboardAttendanceService.Decision("job-1", "hash-1"));
    verifyNoInteractions(model, budget);
  }

  @Test void givenPendingDraft_whenOwnerSaysCancel_thenRejectLaterApproval() {
    // given
    var draft = attendanceDraft();
    // when
    var reply = agent.send(owner, message(draft.conversationId(), "취소"));
    // then
    assertThat(reply.cards()).isEmpty();
    assertThatThrownBy(() -> agent.send(owner, action(draft.conversationId(), "APPROVE",
        draft.cards().getFirst().id(), null))).hasMessageContaining("409");
    verify(attendance, never()).confirm(any(), any());
    verifyNoInteractions(model, budget);
  }

  @Test void givenReplacedDraft_whenAnotherScreenRepliesToOldCard_thenRejectWithoutRecording() {
    // given
    var old = attendanceDraft();
    var replacement = agent.send(owner, message(old.conversationId(), "민수 결석"));
    // when / then
    assertThatThrownBy(() -> agent.send(owner, new CodiWorkAgent.Request(UUID.randomUUID(),
        replacement.conversationId(), "네", null, old.cards().getFirst().id()))).hasMessageContaining("409");
    verify(attendance, never()).confirm(any(), any());
  }

  @Test void givenSelectedStudentAndFollowUpQuestion_whenOwnerAgrees_thenKeepSelectionForDraft() {
    // given
    when(attendance.search(any(), any())).thenReturn(Map.of("businessId", 8L, "matches", List.of(student(46, "가○명", 2))));
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call("f2r_student_search", Map.of("query", "가나명")),
        List.of(CodiAgentModel.Part.text("이 학생의 출결 초안을 만들까요?")),
        call("f2r_attendance_mark", Map.of("studentId", 46L, "eventType", "CHECK_IN")));
    when(attendance.preview(any(), any())).thenReturn(Map.of("status", "review_required", "jobId", "job",
        "planHash", "hash", "summary", "가○명 등원"));
    var question = agent.send(owner, message(null, "가나명 왔는지 봐 줄래"));
    // when
    var answer = agent.send(owner, message(question.conversationId(), "그래"));
    // then
    assertThat(answer.cards().getFirst().status()).isEqualTo("review_required");
    verify(attendance).preview(eq(owner), argThat(r -> r.studentId() == 46));
    verify(attendance, never()).confirm(any(), any());
  }

  @Test void givenOffTopicMessage_whenSent_thenModelAnswersLikeGeneralAssistantWithoutWrites() {
    // given
    when(model.workReply(anyList(), anyInt(), isNull()))
        .thenReturn(List.of(CodiAgentModel.Part.text("이번 주말엔 가족 영화 두 편을 추천해요.")));
    // when
    var reply = agent.send(owner, message(null, "주말 영화 추천해 줘"));
    // then
    assertThat(CodiAgentPrompt.SYSTEM).contains("학원 도구를 호출하지 말고 일반 비서처럼 바로 답하세요")
        .doesNotContain("학원 업무만");
    assertThat(reply.message()).endsWith("이번 주말엔 가족 영화 두 편을 추천해요.");
    assertThat(reply.cards()).isEmpty();
    verify(model).workReply(anyList(), anyInt(), isNull());
    verifyNoInteractions(attendance, ledger);
  }

  // ---- 휴대폰 조작(phone_action): 낱말이 아니라 뜻으로 판단. 시험 값은 가명이다. ----
  CodiWorkAgent.Request phoneMessage(String text, boolean ready) {
    return new CodiWorkAgent.Request(UUID.randomUUID(), null, text, null, null, false, List.of(), ready);
  }
  static final Map<String, Object> KAKAO = Map.of("app", "KAKAOTALK", "action", "SEND",
      "target", "중2 예시반 공지방", "message", "내일 수업은 휴강입니다. 보강 일정은 따로 안내드릴게요.");

  @Test void givenPhoneReady_whenParaphrasedKakaoRequests_thenEachReachesModelAndSameStructuredCard() {
    // given: 같은 뜻의 여러 말투. 서버에는 낱말 검사가 없고 모두 모델에 그대로 간다.
    var paraphrases = List.of(
        "휴강 안내 카톡으로 넣어 줘",
        "단톡방에 공지 올려",
        "중2 예시반 방에 내일 휴강이라고 전해 줘",
        "내일 휴강이라고 카카오톡 공지방에 남겨 줄래?",
        "예시반 단체방에 휴강 소식 좀 알려 줘",
        "공지방에 내일 수업 없다고 써 줘");
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call(CodiPhoneAction.TOOL, KAKAO));
    @SuppressWarnings("unchecked") ArgumentCaptor<List<CodiAgentModel.Turn>> turns = ArgumentCaptor.forClass(List.class);
    Map<String, String> first = null;
    for (String phrase : paraphrases) {
      // when
      var answer = agent.send(owner, phoneMessage(phrase, true));
      // then: 구조화된 카드 하나, 아직 보내지 않음, 기기 승인 대기
      assertThat(answer.cards()).hasSize(1);
      var card = answer.cards().getFirst();
      assertThat(card.type()).isEqualTo(CodiPhoneAction.CARD);
      assertThat(card.status()).isEqualTo("phone_direct");
      assertThat(card.summary()).contains("중2 예시반 공지방").contains("아직 보내지 않았습니다");
      if (first == null) first = card.phone();
      assertThat(card.phone()).isEqualTo(first);
    }
    verify(model, times(paraphrases.size())).workReply(turns.capture(), anyInt(), any());
    for (int i = 0; i < paraphrases.size(); i++) {
      var last = turns.getAllValues().get(i).getLast().parts().getFirst().text();
      assertThat(last).startsWith(paraphrases.get(i)).contains("[기기 상태] 사용자 휴대폰 조작 사용 가능");
    }
    verify(notices, never()).saveForAcademy(any(), any(), any(), any());
    verifyNoInteractions(attendance, ledger);
  }

  @Test void givenPhoneOff_whenModelCallsPhoneAction_thenShareOnlyCardAndModelToldItIsOff() {
    // given
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call(CodiPhoneAction.TOOL, KAKAO));
    @SuppressWarnings("unchecked") ArgumentCaptor<List<CodiAgentModel.Turn>> turns = ArgumentCaptor.forClass(List.class);
    // when
    var answer = agent.send(owner, phoneMessage("단톡방에 공지 올려", false));
    // then: 스토어 앱은 공유만
    assertThat(answer.cards()).singleElement().satisfies(card -> assertThat(card.status()).isEqualTo("phone_share_only"));
    verify(model, atLeastOnce()).workReply(turns.capture(), anyInt(), any());
    assertThat(turns.getAllValues().getFirst().getLast().parts().getFirst().text()).contains("조작 꺼짐");
  }

  @Test void givenChangedText_whenModelCallsAgain_thenNewCardWithNewTextNotReusingOldOne() {
    // given: 첫 문장 카드
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call(CodiPhoneAction.TOOL, KAKAO));
    var before = agent.send(owner, phoneMessage("단톡방에 휴강 공지 올려", true)).cards().getFirst();
    // when: 원장이 문장을 고침 → 모델이 새로 호출
    var changed = new HashMap<>(KAKAO);
    changed.put("message", "내일 수업은 휴강입니다. 보강은 토요일입니다.");
    when(model.workReply(anyList(), anyInt(), any())).thenReturn(call(CodiPhoneAction.TOOL, changed));
    var after = agent.send(owner, phoneMessage("보강은 토요일이라고 고쳐서 올려", true)).cards().getFirst();
    // then: 다른 카드·다른 문장. 기기의 보내기 승인은 방+문장+화면+버튼에 묶여 있어 다시 승인해야 한다.
    assertThat(after.id()).isNotEqualTo(before.id());
    assertThat(after.phone().get("message")).isEqualTo("내일 수업은 휴강입니다. 보강은 토요일입니다.");
    assertThat(after.status()).isEqualTo("phone_direct");
  }
}
