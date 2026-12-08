package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiWorkAgent;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAgentModel;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.AssistantModelBudget;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAttendanceEvent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** V1123 코디네이터 테이블과 출결 초안 → 승인 → 기록을 실제 MySQL에서 확인한다(롤백). 학생은 가짜 이름. */
@SpringBootTest
@Transactional
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false",
    "buildit.unified-assistant.write-enabled=true"
})
@DisplayName("AI 코디네이터 MySQL — 출결 초안·승인·중복 방지")
class CoordinatorMySqlTest {

  @Autowired CoordinatorService service;
  @Autowired CodiWorkReads reads;
  @Autowired EasyAttendanceEventRepository attendanceEvents;
  @Autowired CoordIdentityRepository roster;
  @Autowired DashboardAttendanceService dashboard;
  @Autowired DashboardGradingService grading;
  @Autowired DashboardLedgerService ledger;
  @Autowired ParentNoticeService notices;
  @Autowired CoordJobRepository jobs;
  @Autowired EasyStudentRepository students;
  @Autowired EasyBusinessRepository businesses;
  @Autowired JdbcTemplate jdbc;
  @Autowired jakarta.persistence.EntityManager entityManager;

  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "owner", "ADMIN");

  @Test
  void givenAnExpiredCloudLeaseAndANewApproval_whenSweepingThenClaiming_thenOnlyTheNewJobCanRun() {
    // given
    var now = java.time.LocalDateTime.of(2026, 12, 8, 15, 0);
    Long business = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    long academy = 9_999_991L;
    String plan = """
        {"task":"CARD_SALES","academyId":9999991,"preferredWorker":"CLOUD_BROWSER"}
        """;
    var stale = new CoordJob(UUID.randomUUID().toString(), ADMIN.userId(), business, UUID.randomUUID().toString(),
        CodiCloudJobs.KIND, CodiCloudJobs.SOURCE, "시험", plan, CoordinatorService.sha256(plan),
        now.minusMinutes(22), now.plusMinutes(3));
    stale.bindCloudWorker("a".repeat(64));
    stale.moveTo(CoordJob.RUNNING, now.minusMinutes(21));
    var next = new CoordJob(UUID.randomUUID().toString(), ADMIN.userId(), business, UUID.randomUUID().toString(),
        CodiCloudJobs.KIND, CodiCloudJobs.SOURCE, "시험", plan, CoordinatorService.sha256(plan),
        now, now.plusMinutes(25));
    next.moveTo(CoordJob.APPROVED, now);
    jobs.saveAllAndFlush(List.of(stale, next));

    // when
    int closed = jobs.failStaleCloudJobs(academy, now, now.minusMinutes(20));
    entityManager.clear();
    var claimed = jobs.nextCloudJob(academy, now).orElseThrow();
    var closedJob = jobs.findById(stale.getJobId()).orElseThrow();

    // then
    assertThat(closed).isEqualTo(1);
    assertThat(claimed.getJobId()).isEqualTo(next.getJobId());
    assertThat(closedJob.getStatus()).isEqualTo(CoordJob.FAILED);
    assertThat(closedJob.getCloudWorkerClaimHash()).isNull();
    assertThat(closedJob.getResultJson()).contains("FAILED");
  }

  private Long student(String name) {
    return students.save(EasyStudent.builder().name(name).grade((byte) 2).status(EasyStudentStatus.ENROLLED).build())
        .getStudentId();
  }

  private Map<String, Object> mark(Long bid, Long sid, String requestId) {
    return mark(bid, sid, requestId, null);
  }

  private Map<String, Object> mark(Long bid, Long sid, String requestId, String studentRef) {
    return service.requestAttendance(ADMIN, "MCP", "grant", new CoordinatorService.AttendanceRequest(
        requestId, bid, sid, "CHECK_IN", null, null, studentRef, null, null), "https://f2r.test");
  }

  @Test
  void givenNewerCancelledAbsentAndOtherBusinessEvents_whenAskingLastAttendance_thenUseOnlyCurrentCheckInAtSelectedAcademy() {
    // given
    var active = businesses.findAllByActiveTrueOrderBySortOrderAsc();
    var business = active.getFirst();
    var other = active.get(1);
    var student = students.findById(student("시연검증학생")).orElseThrow();
    var day = LocalDate.of(2026, 12, 4);
    attendanceEvents.save(EasyAttendanceEvent.builder().business(business).student(student)
        .occurredAt(day.atTime(13, 0)).eventType(EasyAttendanceEvent.Type.CHECK_IN).build());
    var cancelled = EasyAttendanceEvent.builder().business(business).student(student)
        .occurredAt(day.plusDays(1).atTime(14, 0)).eventType(EasyAttendanceEvent.Type.CHECK_IN).build();
    cancelled.supersede();
    attendanceEvents.save(cancelled);
    attendanceEvents.save(EasyAttendanceEvent.builder().business(business).student(student)
        .occurredAt(day.plusDays(2).atTime(14, 0)).eventType(EasyAttendanceEvent.Type.ABSENT).build());
    attendanceEvents.save(EasyAttendanceEvent.builder().business(other).student(student)
        .occurredAt(day.plusDays(3).atTime(14, 0)).eventType(EasyAttendanceEvent.Type.CHECK_IN).build());
    entityManager.flush();
    var selected = new CoordStudentIdentity.Candidate(student.getStudentId(), "시○○○○생", null, List.of(), "test-ref");
    // when
    var last = reads.attendance(business.getBusinessId(), selected, Map.of("period", "LAST_CHECK_IN"), day.plusDays(4));
    // then
    assertThat(last.answer()).isEqualTo("시○○○○생 학생의 마지막 출석은 12월 4일(금요일)입니다.");
    assertThat(roster.linkedNames(business.getBusinessId())).contains(student.getName());
  }

  @Test
  void givenMaskedGradingDraft_whenApprovedTwiceAndSameEventIsSubmitted_thenAttributionAndWeaknessAreWrittenOnce() {
    // given
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    Long sid = student("시연채점김민수");
    var candidate = (Map<?, ?>) ((List<?>) dashboard.search(ADMIN,
        new DashboardAttendanceService.Search(bid, "시연채점김민수")).get("matches")).getFirst();
    String ref = (String) candidate.get("studentRef");
    Long academy = notices.ownerAcademyId(ADMIN);
    var analysis = new DashboardGradingService.Analysis("영어", 5, 4,
        List.of(new f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem(
            "2", "주어·동사 일치", "복수 주어에 단수 동사를 사용했습니다.")), "첨부 정답지", null, null);

    // when
    var plan = grading.preview(ADMIN, academy, bid, sid, ref, UUID.randomUUID(), analysis);
    assertThat(plan.summary()).contains("영어", "2번").doesNotContain("시연채점김민수");
    entityManager.flush();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_grading_records WHERE student_id=?", Integer.class, sid)).isZero();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_student_weakness_notes WHERE student_id=?", Integer.class, sid)).isZero();
    var receipt = grading.confirm(ADMIN, plan);
    var replay = grading.confirm(ADMIN, plan);
    var duplicate = grading.confirm(ADMIN, grading.preview(ADMIN, academy, bid, sid, ref, UUID.randomUUID(), analysis));

    // then
    assertThat(replay).isEqualTo(receipt);
    assertThat(duplicate.gradingId()).isEqualTo(receipt.gradingId());
    assertThat(duplicate.reused()).isTrue();
    entityManager.flush();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_grading_records WHERE student_id=? AND business_id=? AND source='DASHBOARD'",
        Integer.class, sid, bid)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_student_weakness_notes WHERE student_id=? AND business_id=?",
        Integer.class, sid, bid)).isEqualTo(1);
  }

  @Test
  void givenWorkAgentAndRealMysql_whenHumanChoosesApprovesRetriesUndoes_thenExactOneRowAndPreservedHistory() {
    // given: only Claude intent/tool selection is mocked; ownership services and transactional F2R execution are real.
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    Long first = student("에이전트동명이인"), second = student("에이전트동명이인");
    var model = org.mockito.Mockito.mock(CodiAgentModel.class);
    var budget = new AssistantModelBudget(20,20,3);
    var agent = new CodiWorkAgent(notices,dashboard,model,budget, null, null, null, null, null);
    var firstResponse = dashboard.search(ADMIN,new DashboardAttendanceService.Search(null,"에이전트동명이인"));
    // Local ADMIN sees multiple businesses: the agent must first require an explicit business choice.
    org.mockito.Mockito.when(model.workReply(org.mockito.ArgumentMatchers.anyList(),org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.any()))
        .thenReturn(List.of(CodiAgentModel.Part.call("search-1","f2r_student_search",Map.of("query","에이전트동명이인"))));
    var answer = agent.send(ADMIN,new CodiWorkAgent.Request(UUID.randomUUID(),null,"에이전트동명이인 결석",null));
    UUID token = answer.conversationId();
    if ("BUSINESS_REQUIRED".equals(firstResponse.get("status"))) {
      var card = answer.cards().getFirst();
      int index = ((List<EasyBusinessResponse>) firstResponse.get("businesses"))
          .stream().map(EasyBusinessResponse::businessId).toList().indexOf(bid);
      answer = agent.send(ADMIN,new CodiWorkAgent.Request(UUID.randomUUID(),token,null,
          new CodiWorkAgent.Action("SELECT_BUSINESS",card.id(),card.choices().get(index).id())));
    }
    var choice = answer.cards().getFirst();
    var actual = (List<Map<String,Object>>) dashboard.search(ADMIN,new DashboardAttendanceService.Search(bid,"에이전트동명이인")).get("matches");
    int studentIndex = actual.stream().map(row -> row.get("studentId")).toList().indexOf(second);
    org.mockito.Mockito.when(model.workReply(org.mockito.ArgumentMatchers.anyList(),org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.any()))
        .thenReturn(List.of(CodiAgentModel.Part.call("mark-1","f2r_attendance_mark",Map.of("studentId",second,"eventType","ABSENT"))));
    // when: human selects a masked candidate; preview must have zero attendance rows.
    var draft = agent.send(ADMIN,new CodiWorkAgent.Request(UUID.randomUUID(),token,null,
        new CodiWorkAgent.Action("SELECT_STUDENT",choice.id(),choice.choices().get(studentIndex).id())));
    entityManager.flush();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id IN (?,?)",Integer.class,first,second)).isZero();
    String id = draft.cards().getFirst().id();
    org.mockito.Mockito.when(model.workReply(org.mockito.ArgumentMatchers.anyList(),org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.eq("f2r_confirm")))
        .thenReturn(List.of(CodiAgentModel.Part.call("confirm-1","f2r_confirm",Map.of("draftId",id))));
    var approve = new CodiWorkAgent.Request(UUID.randomUUID(),token,null,
        new CodiWorkAgent.Action("APPROVE",id,null));
    agent.send(ADMIN,approve); agent.send(ADMIN,approve); entityManager.flush();
    // then: exactly the chosen student, preserving the P1-A signed-ref and planHash path.
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?",Integer.class,second)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?",Integer.class,first)).isZero();
    org.mockito.Mockito.when(model.workReply(org.mockito.ArgumentMatchers.anyList(),org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.eq("f2r_undo")))
        .thenReturn(List.of(CodiAgentModel.Part.call("undo-1","f2r_undo",Map.of("draftId",id))));
    var undo = agent.send(ADMIN,new CodiWorkAgent.Request(UUID.randomUUID(),token,null,
        new CodiWorkAgent.Action("UNDO",id,null)));
    entityManager.flush();
    assertThat(undo.cards().getFirst().status()).isEqualTo("cancelled");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?",Integer.class,second)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT superseded FROM easy_attendance_events WHERE student_id=?",Boolean.class,second)).isTrue();
  }

  @Test
  void givenDashboardNames_whenSelectedAndApprovedThenRetried_thenOneMaskedRecordAndUndo() {
    // given
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    Long sid = student("가명출결민수");
    Long other = student("가명출결민수");
    var found = dashboard.search(ADMIN, new DashboardAttendanceService.Search(bid, "가명출결민수"));
    var chosen = ((List<?>) found.get("matches")).stream().map(row -> (Map<?, ?>) row)
        .filter(row -> sid.equals(row.get("studentId"))).findFirst().orElseThrow();
    String ref = (String) chosen.get("studentRef");
    String request = UUID.randomUUID().toString();
    // when
    var preview = dashboard.preview(ADMIN, new CoordinatorService.AttendanceRequest(request, bid, sid, "ABSENT", null, null, ref, null, null));
    entityManager.flush();
    // then: the preview is private, masked and has no attendance write.
    assertThat(preview.get("status")).isEqualTo("review_required");
    assertThat(preview.toString()).doesNotContain("가명출결민수");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id IN (?,?)", Integer.class, sid, other)).isZero();
    String jobId = (String) preview.get("jobId");
    String plan = jdbc.queryForObject("SELECT plan_json FROM coord_jobs WHERE job_id=?", String.class, jobId);
    assertThat(plan).doesNotContain("가명출결민수", "school");
    var decision = new DashboardAttendanceService.Decision(jobId, (String) preview.get("planHash"));
    // when: the response can be requested again with the same frozen approval.
    var saved = dashboard.confirm(ADMIN, decision);
    var replay = dashboard.confirm(ADMIN, decision);
    entityManager.flush();
    // then
    assertThat(saved.get("status")).isEqualTo("completed");
    assertThat(replay.get("result")).isEqualTo(saved.get("result"));
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, sid)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, other)).isZero();
    assertThat(dashboard.preview(ADMIN, new CoordinatorService.AttendanceRequest(UUID.randomUUID().toString(), bid, sid, "ABSENT", null, null, ref, null, null))
        .get("status")).isEqualTo("ALREADY_RECORDED");
    assertThat(dashboard.undo(ADMIN, decision).get("status")).isEqualTo("cancelled");
    assertThat(dashboard.undo(ADMIN, decision).get("status")).isEqualTo("cancelled");
    entityManager.flush();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, sid)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT superseded FROM easy_attendance_events WHERE student_id=?", Boolean.class, sid)).isTrue();
  }

  @Test
  void givenDashboardAmbiguity_whenMissingOrWrongEvidence_thenNoDraftOrAttendance() {
    // given
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    Long sid = student("가명동명출결"), other = student("가명동명출결");
    // when / then
    for (String ref : java.util.Arrays.asList(null, "wrong-reference")) {
      assertThatThrownBy(() -> dashboard.preview(ADMIN, new CoordinatorService.AttendanceRequest(
          UUID.randomUUID().toString(), bid, sid, "ABSENT", null, null, ref, null, null)))
          .isInstanceOf(CoordStudentIdentity.AmbiguousStudent.class);
    }
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id IN (?,?)", Integer.class, sid, other)).isZero();
  }

  @Test
  void givenDashboardSingleStudent_whenApprovedButPastUndoWindow_thenPreserveAttendance() {
    // given
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    Long sid = student("가명단일출결");
    var draft = dashboard.preview(ADMIN, new CoordinatorService.AttendanceRequest(
        UUID.randomUUID().toString(), bid, sid, "CHECK_IN", null, null));
    var decision = new DashboardAttendanceService.Decision((String) draft.get("jobId"), (String) draft.get("planHash"));
    // when
    dashboard.confirm(ADMIN, decision);
    var job = jobs.findById(decision.jobId()).orElseThrow();
    org.springframework.test.util.ReflectionTestUtils.setField(job, "updatedAt", job.getUpdatedAt().minusMinutes(11));
    // then
    assertThatThrownBy(() -> dashboard.undo(ADMIN, decision)).isInstanceOf(IllegalStateException.class);
    entityManager.flush();
    assertThat(jdbc.queryForObject("SELECT superseded FROM easy_attendance_events WHERE student_id=?", Boolean.class, sid)).isFalse();
  }

  @Test
  @DisplayName("given 가짜 학생 when 검색·초안·승인 then 출결 1행, 같은 날 다시 요청하면 ALREADY_RECORDED")
  void draftApproveRecordThenDuplicateBlocked() {
    // given
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().get(0).getBusinessId();
    Long sid = student("코디시험민수");
    student("코디시험민수");

    // when
    Map<String, Object> found = service.searchStudents(ADMIN, bid, "코디시험민수");
    var candidates = (List<?>) found.get("matches");
    var selected = candidates.stream().map(item -> (Map<?,?>) item)
        .filter(item -> sid.equals(item.get("studentId"))).findFirst().orElseThrow();
    String ref = (String) selected.get("studentRef");
    Map<String, Object> draft = mark(bid, sid, UUID.randomUUID().toString(), ref);
    String jobId = (String) draft.get("jobId");
    Integer before = jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, sid);
    String hash = (String) service.get(ADMIN, jobId, "", true).get("planHash");
    Map<String, Object> done = service.approve(ADMIN, jobId, hash, "");
    entityManager.flush();

    // then
    assertThat(found.get("duplicateName")).isEqualTo(true);
    assertThat(draft.get("status")).isEqualTo("review_required");
    assertThat(before).isZero();
    assertThat(done.get("status")).isEqualTo("completed");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=? AND event_type='CHECK_IN'",
        Integer.class, sid)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT status FROM coord_jobs WHERE job_id=?", String.class, jobId)).isEqualTo("completed");
    assertThat(jdbc.queryForList("SELECT to_status FROM coord_job_events WHERE job_id=? ORDER BY event_id", String.class, jobId))
        .containsExactly("review_required", "approved", "completed");
    assertThat(mark(bid, sid, UUID.randomUUID().toString(), ref).get("status")).isEqualTo("ALREADY_RECORDED");
  }

  @Test
  void givenSharedNamesAcrossBusinesses_whenSearching_thenShowLocalAndUnassignedOnly() {
    var active = businesses.findAllByActiveTrueOrderBySortOrderAsc();
    var mine = active.get(0);
    var other = active.get(1);
    String name = "사업체귀속가명";
    Long local = student(name), away = student(name), unassigned = student(name);
    for (var pair : Map.of(local, mine, away, other).entrySet()) {
      entityManager.persist(new f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentWeekdaySchedule(
          pair.getValue(), students.findById(pair.getKey()).orElseThrow()));
    }
    entityManager.flush();
    var result = service.searchStudents(ADMIN, mine.getBusinessId(), name);
    var candidates = (List<?>) result.get("matches");
    assertThat(candidates.stream().map(item -> (Long) ((Map<?,?>) item).get("studentId")).toList())
        .containsExactlyInAnyOrder(local, unassigned);
    // The dashboard's TUTOR mode must not expose even an unassigned shared-master student.
    var strict = (List<?>) service.searchStudents(mine.getBusinessId(), name, true).get("matches");
    assertThat(strict.stream().map(item -> (Long) ((Map<?, ?>) item).get("studentId")).toList())
        .containsExactly(local);
    assertThatThrownBy(() -> mark(mine.getBusinessId(), local, UUID.randomUUID().toString()))
        .isInstanceOfSatisfying(CoordStudentIdentity.AmbiguousStudent.class, e -> {
          assertThat(e.getStatusCode().value()).isEqualTo(409);
          assertThat((List<?>) e.details().get("candidates")).hasSize(2);
        });
  }

  @Test
  @DisplayName("given 같은 requestId when 두 번 초안 then coord_jobs 1행, 거절하면 기록 없음")
  void sameRequestIdAndReject() {
    // given
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().get(0).getBusinessId();
    Long sid = student("코디거절학생");
    String req = UUID.randomUUID().toString();

    // when
    Object a = mark(bid, sid, req).get("jobId");
    Object b = mark(bid, sid, req).get("jobId");
    service.reject(ADMIN, (String) a, "");
    entityManager.flush();

    // then
    assertThat(b).isEqualTo(a);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coord_jobs WHERE user_id=? AND request_id=?", Integer.class, 1L, req)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, sid)).isZero();
    assertThatThrownBy(() -> service.get(new AuthenticatedPrincipal(99L, "x", "ADMIN"), (String) a, "", true))
        .isInstanceOf(AccessDeniedException.class);
  }
  @Test
  @DisplayName("given 초안 when 대화창 확인 후 취소 then 출결 행은 남되 superseded, 같은 날 다시 초안을 만들 수 있다")
  void chatConfirmThenUndo() {
    // given
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().get(0).getBusinessId();
    Long sid = student("코디대화학생");
    Map<String, Object> draft = mark(bid, sid, UUID.randomUUID().toString());
    String jobId = (String) draft.get("jobId");

    // when
    Map<String, Object> done = service.confirmFromChat(ADMIN, jobId, (String) draft.get("planHash"), "");
    entityManager.flush();
    Map<String, Object> undone = service.undoFromChat(ADMIN, jobId, "다른 학생", "");
    entityManager.flush();

    // then
    assertThat(done.get("status")).isEqualTo("completed");
    assertThat(undone.get("status")).isEqualTo("cancelled");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, sid)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT superseded FROM easy_attendance_events WHERE student_id=?", Boolean.class, sid)).isTrue();
    assertThat(jdbc.queryForList("SELECT to_status FROM coord_job_events WHERE job_id=? ORDER BY event_id", String.class, jobId))
        .containsExactly("review_required", "approved", "completed", "cancelled");
    assertThat(mark(bid, sid, UUID.randomUUID().toString()).get("status")).isEqualTo("review_required");
  }
  private Map<String, Object> change(String area, Long bid, String action, tools.jackson.databind.JsonNode args) {
    return service.requestChange(ADMIN, "MCP", "grant", area, UUID.randomUUID().toString(), bid, action, args, "");
  }

  private Map<String, Object> confirm(Map<String, Object> draft) {
    Map<String, Object> done = service.confirmFromChat(ADMIN, (String) draft.get("jobId"), (String) draft.get("planHash"), "");
    entityManager.flush();
    return done;
  }

  @Test
  @DisplayName("given 말 명령 when 반 만들기·배정·이동 확인 후 이동 되돌리기 then 반은 남고 학생은 원래 반으로 돌아온다")
  void classCreateAssignMoveUndo() {
    // given
    var json = tools.jackson.databind.json.JsonMapper.builder().build();
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().get(0).getBusinessId();
    Long sid = student("코디반학생");

    // when
    Map<String, Object> a = confirm(change("CLASS", bid, "CREATE", json.createObjectNode().put("name", "코디시험A반")
        .set("weekdays", json.createArrayNode().add("TUE").add("THU"))));
    Map<String, Object> b = confirm(change("CLASS", bid, "CREATE", json.createObjectNode().put("name", "코디시험B반")));
    Long classA = jdbc.queryForObject("SELECT class_id FROM easy_classes WHERE name='코디시험A반'", Long.class);
    Long classB = jdbc.queryForObject("SELECT class_id FROM easy_classes WHERE name='코디시험B반'", Long.class);
    Map<String, Object> assign = confirm(change("CLASS", bid, "ASSIGN", json.createObjectNode().put("classId", classA).put("studentId", sid)));
    Map<String, Object> move = confirm(change("CLASS", bid, "MOVE", json.createObjectNode().put("classId", classA)
        .put("targetClassId", classB).put("studentId", sid)));
    Integer inBBeforeUndo = jdbc.queryForObject("SELECT COUNT(*) FROM easy_class_members WHERE class_id=? AND student_id=? AND released_on IS NULL",
        Integer.class, classB, sid);
    service.undoFromChat(ADMIN, (String) move.get("jobId"), null, "");
    entityManager.flush();

    // then
    assertThat(a.get("status")).isEqualTo("completed");
    assertThat(b.get("status")).isEqualTo("completed");
    assertThat(assign.get("status")).isEqualTo("completed");
    assertThat(move.get("status")).isEqualTo("completed");
    assertThat(((Map<?, ?>) assign.get("summary")).get("title").toString()).contains("코○○○생").doesNotContain("코디반학생");
    assertThat(inBBeforeUndo).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_class_members WHERE class_id=? AND student_id=? AND released_on IS NULL",
        Integer.class, classA, sid)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_class_members WHERE class_id=? AND student_id=? AND released_on IS NULL",
        Integer.class, classB, sid)).isZero();
    assertThat(jdbc.queryForObject("SELECT weekdays FROM easy_classes WHERE class_id=?", String.class, classA)).contains("TUE");
  }

  @Test
  @DisplayName("given 말 명령 when 학생 등록·수정 확인 후 각각 되돌리기 then 등록은 퇴원 처리, 수정은 이전 값으로 돌아온다")
  void studentCreateUpdateUndo() {
    // given
    var json = tools.jackson.databind.json.JsonMapper.builder().build();
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().get(0).getBusinessId();
    Long sid = students.save(EasyStudent.builder().name("코디수정학생").school("가짜중").grade((byte) 2)
        .parentPhone("010-0000-0000").status(EasyStudentStatus.ENROLLED).build()).getStudentId();

    // when
    Map<String, Object> created = confirm(change("STUDENT", bid, "CREATE", json.createObjectNode().put("name", "코디새학생").put("grade", 1)));
    Map<String, Object> updated = confirm(change("STUDENT", bid, "UPDATE", json.createObjectNode().put("studentId", sid).put("grade", 3)
        .put("status", "WITHDRAWN")));
    String statusAfterUpdate = jdbc.queryForObject("SELECT status FROM easy_students WHERE student_id=?", String.class, sid);
    service.undoFromChat(ADMIN, (String) created.get("jobId"), null, "");
    service.undoFromChat(ADMIN, (String) updated.get("jobId"), null, "");
    entityManager.flush();

    // then
    assertThat(statusAfterUpdate).isEqualTo("WITHDRAWN");
    assertThat(jdbc.queryForObject("SELECT status FROM easy_students WHERE name='코디새학생'", String.class)).isEqualTo("WITHDRAWN");
    assertThat(jdbc.queryForObject("SELECT memo FROM easy_students WHERE name='코디새학생'", String.class)).contains("AI 등록 취소");
    assertThat(jdbc.queryForMap("SELECT status, grade, parent_phone FROM easy_students WHERE student_id=?", sid))
        .containsEntry("status", "ENROLLED").containsEntry("parent_phone", "010-0000-0000");
    assertThat(((Number) jdbc.queryForObject("SELECT grade FROM easy_students WHERE student_id=?", Integer.class, sid)).intValue()).isEqualTo(2);
  }
  @Test
  void givenLedgerDrafts_whenApprovedAndRetried_thenExactAmountsOnlyOnceAndNoAppDeletion() {
    // given
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    Long sid = student("가명장부민수");
    Long other = student("가명장부민수");
    String month = "2032-12";
    String name = "가명장부민수";
    var candidate = ((List<?>) dashboard.search(ADMIN, new DashboardAttendanceService.Search(bid, name)).get("matches"))
        .stream().map(row -> (Map<?, ?>) row).filter(row -> sid.equals(row.get("studentId"))).findFirst().orElseThrow();
    String ref = (String) candidate.get("studentRef");
    assertThatThrownBy(() -> ledger.preview(ADMIN, null, bid, other, ref, DashboardLedgerService.Action.BILL,
        month, 300_000L, null)).isInstanceOf(IllegalArgumentException.class);
    var draft = ledger.preview(ADMIN, null, bid, sid, ref, DashboardLedgerService.Action.BILL, month, 300_000L, null);
    assertThat(draft.summary()).contains(month, "300,000원", "수강료 청구").doesNotContain(name);
    entityManager.flush();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_tuition_payments WHERE student_id=?", Integer.class, sid)).isZero();

    // when
    assertThat(ledger.confirm(ADMIN, draft.plan()).alreadyRecorded()).isFalse();
    assertThat(ledger.confirm(ADMIN, draft.plan()).alreadyRecorded()).isTrue();
    var pay = ledger.preview(ADMIN, null, bid, sid, ref, DashboardLedgerService.Action.PAY, month, 100_000L, "2032-12-03");
    var stale = ledger.preview(ADMIN, null, bid, sid, ref, DashboardLedgerService.Action.PAY, month, 200_000L, "2032-12-03");
    entityManager.flush();
    assertThat(pay.summary()).contains("100,000원", "2032-12-03").doesNotContain(name);
    assertThat(jdbc.queryForObject("SELECT paid_amount FROM easy_tuition_payments WHERE student_id=?", Long.class, sid)).isZero();
    assertThat(ledger.confirm(ADMIN, pay.plan()).alreadyRecorded()).isFalse();

    // then
    assertThat(ledger.confirm(ADMIN, pay.plan()).alreadyRecorded()).isTrue();
    assertThat(ledger.preview(ADMIN, null, bid, sid, ref, DashboardLedgerService.Action.PAY,
        month, 100_000L, "2032-12-03").alreadyRecorded()).isTrue();
    assertThatThrownBy(() -> ledger.confirm(ADMIN, stale.plan())).hasMessageContaining("409");
    var balance = ledger.preview(ADMIN, null, bid, sid, ref, DashboardLedgerService.Action.PAY, month, null, "2032-12-04");
    assertThat(balance.summary()).contains("납부 200,000원");
    entityManager.flush();
    assertThat(jdbc.queryForObject("SELECT paid_amount FROM easy_tuition_payments WHERE student_id=?", Long.class, sid)).isEqualTo(100_000L);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_tuition_payments WHERE student_id=?", Integer.class, other)).isZero();
    assertThat(ledger.summary(ADMIN, null, bid, month, true, true))
        .contains("33%", "미완납 1건", "300,000원", "100,000원", "200,000원", "순손익").doesNotContain(name);
    var job = jdbc.queryForMap("""
        SELECT job_id, plan_json FROM coord_jobs
        WHERE business_id=? AND source='DASHBOARD' AND kind='TUITION_BILL' AND status='completed'
        ORDER BY created_at DESC LIMIT 1
        """, bid);
    assertThat(job.get("plan_json").toString()).doesNotContain(name);
    assertThatThrownBy(() -> service.undoFromChat(ADMIN, (String) job.get("job_id"), null, ""))
        .hasMessageContaining("수납 화면");
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void givenSamePartialPaymentInTwoDrafts_whenBothApprovalsRace_thenOnePaymentIsRecorded() throws Exception {
    // given: a committed bill and two independent previews, using separate approval transactions.
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    String name = "가명장부동시" + UUID.randomUUID().toString().substring(0, 8);
    Long sid = student(name);
    String ref = (String) ((Map<?, ?>) ((List<?>) dashboard.search(ADMIN,
        new DashboardAttendanceService.Search(bid, name)).get("matches")).getFirst()).get("studentRef");
    var bill = ledger.preview(ADMIN, null, bid, sid, ref, DashboardLedgerService.Action.BILL, "2032-12", 300_000L, null);
    try {
      ledger.confirm(ADMIN, bill.plan());
      var a = ledger.preview(ADMIN, null, bid, sid, ref, DashboardLedgerService.Action.PAY, "2032-12", 120_000L, "2032-12-03");
      var b = ledger.preview(ADMIN, null, bid, sid, ref, DashboardLedgerService.Action.PAY, "2032-12", 120_000L, "2032-12-03");
      var start = new CountDownLatch(1);
      // when
      try (var pool = Executors.newFixedThreadPool(2)) {
        var first = pool.submit(() -> { awaitLatch(start); return ledger.confirm(ADMIN, a.plan()); });
        var second = pool.submit(() -> { awaitLatch(start); return ledger.confirm(ADMIN, b.plan()); });
        start.countDown();
        // then
        assertThat(List.of(first.get(15, TimeUnit.SECONDS).alreadyRecorded(), second.get(15, TimeUnit.SECONDS).alreadyRecorded()))
            .containsExactlyInAnyOrder(true, false);
      }
      assertThat(jdbc.queryForObject("SELECT paid_amount FROM easy_tuition_payments WHERE student_id=?", Long.class, sid)).isEqualTo(120_000L);
    } finally {
      String criterion = "source='DASHBOARD' AND kind IN ('TUITION_BILL','TUITION_PAY') AND JSON_EXTRACT(plan_json,'$.studentId')=?";
      jdbc.update("DELETE FROM coord_job_events WHERE job_id IN (SELECT job_id FROM coord_jobs WHERE " + criterion + ")", sid);
      jdbc.update("DELETE FROM coord_jobs WHERE " + criterion, sid);
      jdbc.update("DELETE FROM easy_tuition_payments WHERE student_id=?", sid);
      students.deleteById(sid);
    }
  }

  @Test
  @DisplayName("given 말 명령 when 수강료 청구·납부 확인 후 납부 되돌리기 then 납부액이 이전으로, 청구 되돌리기는 그 청구 삭제")
  void tuitionBillPayUndo() {
    // given
    var json = tools.jackson.databind.json.JsonMapper.builder().build();
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().get(0).getBusinessId();
    Long sid = student("코디수납학생");

    // when
    Map<String, Object> bill = confirm(change("TUITION", bid, "BILL", json.createObjectNode().put("studentId", sid)
        .put("month", "2031-01").put("billedAmount", 300000)));
    Map<String, Object> pay = confirm(change("TUITION", bid, "PAY", json.createObjectNode().put("studentId", sid)
        .put("month", "2031-01").put("amount", 300000).put("payMethod", "계좌")));
    Long paidAfterPay = jdbc.queryForObject("SELECT paid_amount FROM easy_tuition_payments WHERE student_id=?", Long.class, sid);
    Map<String, Object> status = service.tuitionStatus(ADMIN, bid, "2031-01", null);
    service.undoFromChat(ADMIN, (String) pay.get("jobId"), null, "");
    entityManager.flush();
    Long paidAfterUndo = jdbc.queryForObject("SELECT paid_amount FROM easy_tuition_payments WHERE student_id=?", Long.class, sid);
    service.undoFromChat(ADMIN, (String) bill.get("jobId"), null, "");
    entityManager.flush();

    // then
    assertThat(bill.get("status")).isEqualTo("completed");
    assertThat(pay.get("status")).isEqualTo("completed");
    assertThat(paidAfterPay).isEqualTo(300000L);
    assertThat(status.toString()).contains("코○○○○생").doesNotContain("코디수납학생");
    assertThat(paidAfterUndo).isZero();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_tuition_payments WHERE student_id=?", Integer.class, sid)).isZero();
  }
  @Test
  @DisplayName("given 말 명령 when 수업 기록·채점 기록 확인 then 학생부에 남고 채점은 사진 올리기 링크, 되돌리면 삭제")
  void lessonAndGradingByVoice() {
    // given
    var json = tools.jackson.databind.json.JsonMapper.builder().build();
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().get(0).getBusinessId();
    Long sid = student("코디학생부학생");
    var gradingArgs = json.createObjectNode().put("studentId", sid).put("gradedOn", "2026-11-20").put("totalCount", 10);
    gradingArgs.putArray("wrongItems").add(json.createObjectNode().put("no", "2").put("topic", "시제"));

    // when
    Map<String, Object> lesson = confirm(change("RECORD", bid, "LESSON", json.createObjectNode().put("studentId", sid)
        .put("lessonDate", "2026-11-20").put("lessonRange", "능률 3과")));
    Map<String, Object> grading = confirm(change("RECORD", bid, "GRADING", gradingArgs));
    Map<String, Object> book = service.studentBook(ADMIN, bid, sid, "https://f2r.test");
    service.undoFromChat(ADMIN, (String) grading.get("jobId"), null, "");
    entityManager.flush();

    // then
    assertThat(lesson.get("status")).isEqualTo("completed");
    assertThat(grading.get("status")).isEqualTo("completed");
    assertThat(((Map<?, ?>) grading.get("result")).get("linkUrl").toString()).contains("/easy/records?businessId=" + bid);
    assertThat(book.toString()).contains("코○○○○○생", "시제").doesNotContain("코디학생부학생");
    assertThat(book.get("bookUrl")).isEqualTo("https://f2r.test/easy/records?businessId=" + bid + "&studentId=" + sid);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_lesson_records WHERE student_id=?", Integer.class, sid)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_grading_records WHERE student_id=?", Integer.class, sid)).isZero();
  }

  @Test
  @DisplayName("같은 시험을 다른 반·수업 기록으로 다시 승인해도 결과와 실행 감사는 실제 첫 채점의 반·수업을 가리킨다")
  void reusedExamRemainsBoundToOriginalClassAndLesson() {
    // given
    long business = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    long sid = student("시연원귀속학생");
    long[] lesson = new long[2];
    long[] cls = new long[2];
    for (int i = 0; i < 2; i++) {
      jdbc.update("INSERT INTO easy_classes(business_id,name) VALUES (?,?)", business, "시연반" + i);
      cls[i] = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
      jdbc.update("INSERT INTO easy_lesson_records(business_id,student_id,class_id,lesson_date) VALUES (?,?,?,?)",
          business, sid, cls[i], i == 0 ? "2026-10-11" : "2026-10-12");
      lesson[i] = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
    var args = tools.jackson.databind.json.JsonMapper.builder().build().createObjectNode()
        .put("studentId", sid).put("examRef", "autumn").put("totalCount", 10);
    // when
    var original = confirm(change("RECORD", business, "GRADING", args.deepCopy().put("lessonRecordId", lesson[0]).put("subjectArea", "독해")));
    var duplicate = change("RECORD", business, "GRADING", args.deepCopy().put("lessonRecordId", lesson[1]).put("subjectArea", "문법"));
    assertThat(((Map<?, ?>) duplicate.get("summary")).get("title").toString()).contains("기존 채점", "시연반0", "독해")
        .doesNotContain("시연반1", "문법");
    var replay = confirm(duplicate);
    // then
    assertThat(((Map<?,?>) replay.get("result")).get("gradingId")).isEqualTo(((Map<?,?>) original.get("result")).get("gradingId"));
    var summary = (Map<?, ?>) replay.get("summary");
    assertThat(summary.get("title").toString()).contains("시연반0", "독해", "2026-10-11").doesNotContain("시연반1", "문법");
    var target = (Map<?, ?>) summary.get("target");
    assertThat(target.get("classId")).isEqualTo(cls[0]);
    assertThat(target.get("lessonRecordId")).isEqualTo(lesson[0]);
    String event = jdbc.queryForObject("SELECT message FROM coord_job_events WHERE job_id=? AND to_status='COMPLETED'",
        String.class, replay.get("jobId"));
    assertThat(event).contains("\"classId\":" + cls[0], "\"lessonRecordId\":" + lesson[0]);

    // A reviewed existing grading cannot silently become a new grading after another user deletes it.
    var stale = change("RECORD", business, "GRADING", args.deepCopy().put("lessonRecordId", lesson[1]));
    long savedId = ((Number) ((Map<?, ?>) original.get("result")).get("gradingId")).longValue();
    records.deleteGrading(business, savedId);
    entityManager.flush();
    assertThat(confirm(stale).get("status")).isEqualTo("failed");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_grading_records WHERE student_id=?", Long.class, sid)).isZero();
  }

  @Autowired PlatformTransactionManager transactions;

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void givenSameDashboardApproval_whenConcurrentRetries_thenOneAttendanceEvent() throws Exception {
    // given: a real committed draft, with each request opening a separate transaction.
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    Long sid = student("가명동시" + UUID.randomUUID().toString().substring(0, 8));
    var draft = dashboard.preview(ADMIN, new CoordinatorService.AttendanceRequest(
        UUID.randomUUID().toString(), bid, sid, "ABSENT", null, null));
    var decision = new DashboardAttendanceService.Decision((String) draft.get("jobId"), (String) draft.get("planHash"));
    var start = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(2)) {
      // when
      var first = pool.submit(() -> { awaitLatch(start); return dashboard.confirm(ADMIN, decision); });
      var second = pool.submit(() -> { awaitLatch(start); return dashboard.confirm(ADMIN, decision); });
      start.countDown();
      var a = first.get(15, TimeUnit.SECONDS);
      var b = second.get(15, TimeUnit.SECONDS);
      // then
      assertThat(a.get("status")).isEqualTo("completed");
      assertThat(b.get("status")).isEqualTo("completed");
      assertThat(a.get("result")).isEqualTo(b.get("result"));
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, sid)).isOne();
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coord_job_events WHERE job_id=? AND to_status='completed'", Integer.class, decision.jobId())).isOne();
    } finally {
      jdbc.update("DELETE FROM coord_job_events WHERE job_id=?", decision.jobId());
      jdbc.update("DELETE FROM coord_jobs WHERE job_id=?", decision.jobId());
      jdbc.update("DELETE FROM easy_attendance_events WHERE student_id=?", sid);
      students.deleteById(sid);
    }
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  @DisplayName("서로 다른 두 요청이 같은 시험을 동시에 승인해도 한 채점 ID에 귀속되고 재사용한 요청의 되돌리기는 원본을 보존한다")
  void concurrentGradingApprovalsShareOneEvent() throws Exception {
    // given: separate jobs and transactions, one stable exam identifier across different grading dates.
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().getFirst().getBusinessId();
    Long sid = student("검수" + UUID.randomUUID().toString().substring(0, 8));
    var args = tools.jackson.databind.json.JsonMapper.builder().build().createObjectNode()
        .put("studentId", sid).put("gradedOn", "2026-11-18").put("subjectArea", "독해").put("examRef", "nov-english-03").put("totalCount", 10);
    var cleanJobs = new java.util.ArrayList<String>();
    var tx = new TransactionTemplate(transactions);
    var created = new CountDownLatch(1);
    var competing = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(2)) {
      var first = change("RECORD", bid, "GRADING", args);
      cleanJobs.add((String) first.get("jobId"));
      var second = change("RECORD", bid, "GRADING", args.deepCopy().put("gradedOn", "2026-11-19").put("subjectArea", "어휘"));
      cleanJobs.add((String) second.get("jobId"));

      // when: first insert remains uncommitted while the second transaction has already opened its snapshot.
      var winner = pool.submit(() -> tx.execute(status -> {
        var done = confirm(first);
        created.countDown();
        awaitLatch(release);
        return done;
      }));
      try {
        awaitLatch(created);
        var replay = pool.submit(() -> tx.execute(status -> {
          assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_grading_records WHERE student_id=?", Long.class, sid)).isZero();
          competing.countDown();
          return confirm(second);
        }));
        awaitLatch(competing);
        assertThatThrownBy(() -> replay.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
        release.countDown();
        // then
        var original = winner.get(15, TimeUnit.SECONDS);
        var reused = replay.get(15, TimeUnit.SECONDS);
        assertThat(original.get("status")).isEqualTo("completed");
        assertThat(reused.get("status")).isEqualTo("completed");
        assertThat(((Map<?, ?>) reused.get("result")).get("linkUrl"))
            .isEqualTo(((Map<?, ?>) original.get("result")).get("linkUrl"));
        var existing = (Map<?, ?>) reused.get("result");
        assertThat(existing.get("gradingId")).isEqualTo(((Map<?, ?>) original.get("result")).get("gradingId"));
        assertThat(existing.get("reused")).isEqualTo(true);
        assertThat(existing.get("label")).isEqualTo("기존 채점 기록");
        assertThat(((Map<?, ?>) reused.get("summary")).get("title").toString()).contains("독해", "2026-11-18")
            .doesNotContain("어휘", "2026-11-19");
        service.undoFromChat(ADMIN, (String) second.get("jobId"), null, "");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_grading_records WHERE student_id=?", Long.class, sid)).isOne();
        service.undoFromChat(ADMIN, (String) first.get("jobId"), null, "");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coord_grading_events WHERE event_key=?", Long.class,
            CoordGradingEvents.key(bid, sid, "2026-11-18", "nov-english-03"))).isZero();
      } finally {
        release.countDown();
      }
    } finally {
      // This test commits on two threads; usual rollback-based test cleanup cannot reach those transactions.
      for (String job : cleanJobs) {
        jdbc.update("DELETE FROM coord_job_events WHERE job_id=?", job);
        jdbc.update("DELETE FROM coord_jobs WHERE job_id=?", job);
      }
      jdbc.update("DELETE FROM easy_grading_records WHERE student_id=?", sid);
      students.deleteById(sid);
    }
  }

  private static void awaitLatch(CountDownLatch latch) {
    try {
      assertThat(latch.await(15, TimeUnit.SECONDS)).isTrue();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
  }

  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService records;

  @Test
  @DisplayName("given 채점 준비 + 문제지·학생 답안 사진 when Claude가 사진 받고 결과·약점 저장 then 채점 완료·약점 정리가 학생부에")
  void pendingGradingByClaude() throws Exception {
    // given
    var json = tools.jackson.databind.json.JsonMapper.builder().build();
    Long bid = businesses.findAllByActiveTrueOrderBySortOrderAsc().get(0).getBusinessId();
    Long sid = student("코디채점학생");
    var g = records.createGrading(bid, sid, new f2r.tutor_solution.private_tutor_solution_back.domain.easy.service
        .EasyLessonRecordService.GradingForm(null, "2026-11-20", "문법", "3과", null, null, java.util.List.of(), null, "PENDING"), "WEB");
    var img = new java.awt.image.BufferedImage(100, 60, java.awt.image.BufferedImage.TYPE_INT_RGB);
    var buf = new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(img, "png", buf);
    records.addPhoto(bid, g.gradingId(), buf.toByteArray(), "STUDENT", 1L);
    records.addPhoto(bid, g.gradingId(), buf.toByteArray(), "QUESTION", 1L);
    entityManager.flush();

    // when
    Map<String, Object> pending = service.gradingPending(ADMIN, bid, sid);
    var bundle = service.gradingPhotos(ADMIN, bid, g.gradingId());
    var result = json.createObjectNode().put("totalCount", 10).put("feedback", "관계대명사 복습");
    result.putArray("wrongItems").add(json.createObjectNode().put("no", "3").put("topic", "관계대명사").put("reason", "what/that"));
    var draft = service.gradingSave(ADMIN, bid, g.gradingId(), result, "https://f2r.test");
    assertThat(draft).containsEntry("status", CoordJob.REVIEW_REQUIRED).doesNotContainKey("saved");
    assertThat(draft.get("summary").toString()).contains("코○○○○생", "학년", "반", "2026-11-20").doesNotContain("코디채점학생");
    assertThat(records.grading(bid, g.gradingId()).status()).isEqualTo("PENDING");
    var confirmed = service.confirmFromChat(ADMIN, (String) draft.get("jobId"), (String) draft.get("planHash"), "https://f2r.test");
    assertThat(confirmed).containsEntry("status", CoordJob.COMPLETED);
    assertThat(confirmed.get("result").toString()).contains("score=9/10", "unchanged=false");
    entityManager.flush();
    Integer eventCount = jdbc.queryForObject("SELECT COUNT(*) FROM coord_job_events", Integer.class);
    Map<String, Object> saved = service.gradingSave(ADMIN, bid, g.gradingId(), result, "https://f2r.test");
    entityManager.flush();
    assertThat(saved).containsEntry("unchanged", true).doesNotContainKey("jobId");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coord_job_events", Integer.class)).isEqualTo(eventCount);
    var weak = json.createObjectNode().put("studentId", sid).put("summary", "관계대명사 what/that 구분이 약함");
    weak.putArray("topics").add(json.createObjectNode().put("topic", "관계대명사").put("level", "HIGH").put("evidence", "11/20 3번"));
    var weakResult = service.weaknessSave(ADMIN, bid, weak, "https://f2r.test");
    entityManager.flush();
    String audit = jdbc.queryForObject("""
        SELECT e.message FROM coord_job_events e JOIN coord_jobs j ON e.job_id=j.job_id
        WHERE j.kind='WEAKNESS_SAVE' AND j.business_id=? ORDER BY e.event_id DESC LIMIT 1
        """, String.class, bid);
    var target = json.readTree(audit.split(" · ", 2)[0]);
    assertThat(target.path("studentId").asLong()).isEqualTo(sid);
    assertThat(target.path("noteId").asLong()).isEqualTo(((Number) weakResult.get("noteId")).longValue());
    assertThat(target.path("displayName").asText()).isEqualTo("코○○○○생");
    assertThat(audit).doesNotContain("코디채점학생", "what/that", "11/20 3번");

    // then
    assertThat(pending.toString()).contains("코○○○○생", "학생 답안=1", "문제지=1").doesNotContain("코디채점학생");
    assertThat(bundle.labels()).hasSize(2);
    assertThat(bundle.labels().get(0)).startsWith("문제지");
    assertThat(saved).containsEntry("score", "9/10");
    assertThat(saved.get("bookUrl").toString()).startsWith("https://f2r.test/easy/records?");
    assertThat(jdbc.queryForObject("SELECT status FROM easy_grading_records WHERE grading_id=?", String.class, g.gradingId()))
        .isEqualTo("GRADED");
    assertThat(jdbc.queryForObject("SELECT summary FROM easy_student_weakness_notes WHERE student_id=?", String.class, sid))
        .contains("what/that");
    assertThat(jdbc.queryForObject("SELECT content_type FROM easy_grading_photos WHERE grading_id=? LIMIT 1", String.class,
        g.gradingId())).isEqualTo("image/jpeg");
  }
}
