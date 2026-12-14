package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyWeaknessNoteRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("CoordGradingCleanup — 디지털 모의고사 예전 채점 기록 정리(초안 → 확인 → 되돌리기)")
class CoordGradingCleanupTest {

  static final JsonMapper JSON = JsonMapper.builder().build();
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);
  static final String KEYLESS = "{\"no\":\"40\",\"topic\":\"\",\"reason\":\"내 답 없음 · 정답 없음\"}";
  static final String UNANSWERED = "{\"no\":\"1\",\"topic\":\"어법\",\"reason\":\"내 답 없음 · 정답 ②\"}";
  static final String WRONG = "{\"no\":\"2\",\"topic\":\"어휘\",\"reason\":\"내 답 ① · 정답 ③\"}";

  EasyGradingRecordRepository gradings;
  StudentExamResultRepository results;
  EasyWeaknessNoteRepository weaknesses;
  GradingCleanupBackupRepository backups;
  EasyLessonRecordService.AppTimeouts timeouts;
  CoordGradingCleanup cleanup;
  EasyBusiness mine;
  EasyBusiness other;
  List<EasyGradingRecord> rows;
  List<StudentExamResult> examRows;
  List<GradingCleanupBackup> saved;

  @BeforeEach
  void setUp() {
    gradings = mock(EasyGradingRecordRepository.class);
    results = mock(StudentExamResultRepository.class);
    weaknesses = mock(EasyWeaknessNoteRepository.class);
    backups = mock(GradingCleanupBackupRepository.class);
    timeouts = mock(EasyLessonRecordService.AppTimeouts.class);
    cleanup = new CoordGradingCleanup(gradings, results, weaknesses, backups, timeouts,
        CoordinatorServiceTest.clock(NOW));
    mine = business(3L);
    other = business(9L);
    rows = new ArrayList<>();
    examRows = new ArrayList<>();
    saved = new ArrayList<>();
    // 저장소 흉내: 지금 상태로 "APP·GRADED" 목록·번호 조회·백업 저장을 돌려준다.
    when(gradings.findByBusiness_BusinessIdAndSourceAndStatusOrderByGradingIdAsc(anyLong(), eq("APP"), eq("GRADED")))
        .thenAnswer(inv -> rows.stream().filter(g -> g.getBusiness().getBusinessId().equals(inv.getArgument(0))
            && "APP".equals(g.getSource()) && "GRADED".equals(g.getStatus())).toList());
    when(gradings.findAllById(anyCollection())).thenAnswer(inv -> {
      Collection<Long> ids = inv.getArgument(0);
      return rows.stream().filter(g -> ids.contains(g.getGradingId())).toList();
    });
    when(results.findByGradingIdIn(anyCollection())).thenAnswer(inv -> {
      Collection<Long> ids = inv.getArgument(0);
      return examRows.stream().filter(r -> ids.contains(r.getGradingId())).toList();
    });
    when(results.findAllById(anyCollection())).thenAnswer(inv -> {
      Collection<Long> ids = inv.getArgument(0);
      return examRows.stream().filter(r -> ids.contains(r.getResultId())).toList();
    });
    when(backups.save(any())).thenAnswer(inv -> { saved.add(inv.getArgument(0)); return inv.getArgument(0); });
    when(backups.findByBatchIdAndBusinessId(any(), anyLong())).thenAnswer(inv -> saved.stream()
        .filter(b -> b.getBatchId().equals(inv.getArgument(0)) && b.getBusinessId().equals(inv.getArgument(1))).toList());
    when(timeouts.timedOut(anyList())).thenReturn(Set.of());
  }

  static EasyBusiness business(Long id) {
    EasyBusiness b = EasyBusiness.builder().code("B" + id).name("학원").active(true).build();
    ReflectionTestUtils.setField(b, "businessId", id);
    return b;
  }

  EasyGradingRecord grading(Long id, EasyBusiness biz, Long studentId, String source, Integer total, Integer correct,
      String... wrong) {
    EasyStudent s = EasyStudent.builder().name("가짜").build();
    ReflectionTestUtils.setField(s, "studentId", studentId);
    EasyGradingRecord g = EasyGradingRecord.builder().business(biz).student(s).gradedOn(LocalDate.of(2026, 12, 1))
        .subjectArea("디지털 모의고사").material("모의고사 · 1번째 응시").totalCount(total).correctCount(correct)
        .wrongItems("[" + String.join(",", wrong) + "]").feedback("재원생 앱 자동 기록").status("GRADED").source(source).build();
    ReflectionTestUtils.setField(g, "gradingId", id);
    rows.add(g);
    return g;
  }

  StudentExamResult examResult(Long id, Long businessId, Long gradingId, int total, int correct, String... wrong) {
    StudentExamResult r = StudentExamResult.builder().businessId(businessId).studentId(1L).attemptId(id + 100)
        .gradingId(gradingId).examCode("E").examTitle("모의고사").attemptNo(1).startedAt(NOW).submittedAt(NOW)
        .durationSec(60).score(50).maxScore(100).totalCount(total).correctCount(correct)
        .wrongItems("[" + String.join(",", wrong) + "]").createdAt(NOW).build();
    ReflectionTestUtils.setField(r, "resultId", id);
    examRows.add(r);
    return r;
  }

  /** 시간 초과 1, 미응시 1(정답 없는 문항 1 포함), 정답 없는 문항만 있는 정상 응시 1, 손대지 않을 것 3(정상 앱·원장 채점·다른 학원). */
  void pollutedAcademy() {
    grading(1L, mine, 11L, "APP", 3, 1, WRONG, KEYLESS);              // 시간 초과
    grading(2L, mine, 12L, "APP", 3, 0, UNANSWERED, UNANSWERED, KEYLESS); // 미응시
    grading(3L, mine, 13L, "APP", 4, 2, WRONG, KEYLESS, KEYLESS);    // 정답 없는 문항 2
    grading(4L, mine, 14L, "APP", 2, 1, WRONG);                      // 정상
    grading(5L, mine, 15L, "MCP", 2, 0, UNANSWERED, KEYLESS);        // 원장 채점 — 범위 밖
    grading(6L, other, 16L, "APP", 2, 0, UNANSWERED, KEYLESS);       // 다른 학원 — 범위 밖
    examResult(31L, 3L, 3L, 4, 2, WRONG, KEYLESS, KEYLESS);
    examResult(32L, 3L, 4L, 2, 1, WRONG);
    examResult(36L, 9L, 6L, 2, 0, UNANSWERED, KEYLESS);
    when(timeouts.timedOut(anyList())).thenAnswer(inv -> ((List<?>) inv.getArgument(0)).contains(1L) ? Set.of(1L) : Set.of());
    when(weaknesses.existsByBusiness_BusinessIdAndStudent_StudentId(3L, 11L)).thenReturn(true);
    when(weaknesses.existsByBusiness_BusinessIdAndStudent_StudentId(3L, 13L)).thenReturn(true);
  }

  JsonNode plan(CoordActions.Draft d) {
    Map<String, Object> plan = new java.util.LinkedHashMap<>(d.plan());
    plan.put("businessId", 3L);
    return JSON.valueToTree(plan);
  }

  @Test
  @DisplayName("given 오염된 앱 응시 기록 when 초안 then 건수만 세고 아무것도 쓰지 않는다")
  void draftCountsOnly() {
    // given
    pollutedAcademy();

    // when
    CoordActions.Draft d = cleanup.prepare(CoordGradingCleanup.KIND, 3L, null, null);

    // then
    @SuppressWarnings("unchecked") Map<String, Object> c = (Map<String, Object>) d.plan().get("counts");
    assertThat(c).containsEntry("timeoutRows", 1L).containsEntry("notTakenRows", 1L).containsEntry("keylessRows", 3L)
        .containsEntry("keylessItems", 4).containsEntry("gradingRows", 3).containsEntry("examResultRows", 1)
        .containsEntry("studentsAffected", 3).containsEntry("weaknessToRegenerate", 2L);
    assertThat(d.plan().get("gradingIds")).isEqualTo(List.of(1L, 2L, 3L));
    assertThat(d.aiTitle()).contains("시간 초과 1건", "미응시 1건", "문항 4개", "약점 정리를 다시 할 학생 2명").doesNotContain("가짜");
    verify(backups, never()).save(any());
    assertThat(rows.get(0).getStatus()).isEqualTo("GRADED");
    assertThat(rows.get(2).getTotalCount()).isEqualTo(4);
  }

  @Test
  @DisplayName("given 초안 when 확인 then 시간 초과·미응시는 상태를 바꿔 점수를 비우고, 정답 없는 문항은 빼고 전체 수를 줄인다")
  void confirmFixesStoredRows() {
    // given
    pollutedAcademy();
    CoordActions.Draft d = cleanup.prepare(CoordGradingCleanup.KIND, 3L, null, null);

    // when
    Map<String, Object> result = cleanup.execute(CoordGradingCleanup.KIND, plan(d));

    // then
    EasyGradingRecord timeout = rows.get(0);
    assertThat(timeout.getStatus()).isEqualTo("TIMEOUT");
    assertThat(timeout.getTotalCount()).isNull();
    assertThat(timeout.getCorrectCount()).isNull();
    assertThat(timeout.getWrongItems()).isEqualTo("[]");
    assertThat(timeout.getFeedback()).isEqualTo("재원생 앱 자동 기록");
    EasyGradingRecord notTaken = rows.get(1);
    assertThat(notTaken.getStatus()).isEqualTo("NOT_TAKEN");
    assertThat(notTaken.getTotalCount()).isNull();
    EasyGradingRecord keyless = rows.get(2);
    assertThat(keyless.getStatus()).isEqualTo("GRADED");
    assertThat(keyless.getTotalCount()).isEqualTo(2);
    assertThat(keyless.getCorrectCount()).isEqualTo(2);
    assertThat(keyless.getWrongItems()).contains("\"no\":\"2\"").doesNotContain("정답 없음");
    StudentExamResult exam = examRows.get(0);
    assertThat(exam.getTotalCount()).isEqualTo(2);
    assertThat(exam.getCorrectCount()).isEqualTo(2);
    assertThat(exam.getScore()).isEqualTo(50);
    assertThat(exam.getWrongItems()).doesNotContain("정답 없음");
    assertThat(result).containsEntry("weaknessStudentIds", List.of(11L, 13L)).containsKey("batchId");
  }

  @Test
  @DisplayName("given 정리 대상이 아닌 기록 when 확인 then 정상 앱 응시·원장 채점·다른 학원 기록은 그대로")
  void confirmLeavesOthersUntouched() {
    // given
    pollutedAcademy();
    CoordActions.Draft d = cleanup.prepare(CoordGradingCleanup.KIND, 3L, null, null);
    // 계획을 손대 다른 학원 기록 번호를 넣어도
    Map<String, Object> plan = new java.util.LinkedHashMap<>(d.plan());
    plan.put("businessId", 3L);
    plan.put("gradingIds", List.of(1L, 2L, 3L, 5L, 6L));

    // when
    cleanup.execute(CoordGradingCleanup.KIND, JSON.valueToTree(plan));

    // then
    assertThat(rows.get(3).getWrongItems()).isEqualTo("[" + WRONG + "]");
    assertThat(rows.get(4).getStatus()).isEqualTo("GRADED");
    assertThat(rows.get(4).getWrongItems()).contains("정답 없음");
    assertThat(rows.get(5).getStatus()).isEqualTo("GRADED");
    assertThat(rows.get(5).getTotalCount()).isEqualTo(2);
    assertThat(examRows.get(1).getTotalCount()).isEqualTo(2);
    assertThat(examRows.get(2).getWrongItems()).contains("정답 없음");
    assertThat(saved).extracting(GradingCleanupBackup::getBusinessId).containsOnly(3L);
  }

  @Test
  @DisplayName("given 확인한 정리 when 다시 초안 then 0건(멱등)")
  void idempotent() {
    // given
    pollutedAcademy();
    cleanup.execute(CoordGradingCleanup.KIND, plan(cleanup.prepare(CoordGradingCleanup.KIND, 3L, null, null)));

    // when
    CoordActions.Draft again = cleanup.prepare(CoordGradingCleanup.KIND, 3L, null, null);

    // then
    assertThat(cleanup.nothingToClean(again)).isTrue();
    @SuppressWarnings("unchecked") Map<String, Object> c = (Map<String, Object>) again.plan().get("counts");
    assertThat(c).containsEntry("gradingRows", 0).containsEntry("examResultRows", 0).containsEntry("keylessItems", 0);
  }

  @Test
  @DisplayName("given 확인 when 정리 then 바꾸기 전 값을 모두 백업하고, 되돌리면 원래 값으로 돌아온다")
  void backupAndRestore() {
    // given
    pollutedAcademy();
    String before1 = rows.get(0).getWrongItems();
    String beforeExam = examRows.get(0).getWrongItems();

    // when
    Map<String, Object> result = cleanup.execute(CoordGradingCleanup.KIND,
        plan(cleanup.prepare(CoordGradingCleanup.KIND, 3L, null, null)));

    // then: 채점 기록 3 + 응시 기록 1
    assertThat(saved).hasSize(4);
    GradingCleanupBackup first = saved.get(0);
    assertThat(first.getTargetTable()).isEqualTo(GradingCleanupBackup.GRADING);
    assertThat(first.getRowId()).isEqualTo(1L);
    assertThat(first.getStatus()).isEqualTo("GRADED");
    assertThat(first.getTotalCount()).isEqualTo(3);
    assertThat(first.getCorrectCount()).isEqualTo(1);
    assertThat(first.getWrongItems()).isEqualTo(before1);
    assertThat(saved.get(3).getTargetTable()).isEqualTo(GradingCleanupBackup.EXAM_RESULT);

    // when: 되돌리기
    cleanup.undo(CoordGradingCleanup.KIND, JSON.valueToTree(Map.of("businessId", 3L)), JSON.valueToTree(result));

    // then
    assertThat(rows.get(0).getStatus()).isEqualTo("GRADED");
    assertThat(rows.get(0).getTotalCount()).isEqualTo(3);
    assertThat(rows.get(0).getWrongItems()).isEqualTo(before1);
    assertThat(rows.get(2).getTotalCount()).isEqualTo(4);
    assertThat(examRows.get(0).getTotalCount()).isEqualTo(4);
    assertThat(examRows.get(0).getWrongItems()).isEqualTo(beforeExam);
  }

  /** 정리를 확인하고 결과(batchId 포함)를 돌려준다. */
  Map<String, Object> cleanUp() {
    return cleanup.execute(CoordGradingCleanup.KIND, plan(cleanup.prepare(CoordGradingCleanup.KIND, 3L, null, null)));
  }

  Map<String, Integer> undo(Map<String, Object> result) {
    return cleanup.undoCounted(JSON.valueToTree(Map.of("businessId", 3L)), JSON.valueToTree(result));
  }

  /** 선생님이 학생부 화면에서 채점 기록 맞은 수를 고친 것과 같다. */
  static void teacherEdits(EasyGradingRecord g, Integer correct) {
    g.update(g.getLessonRecord(), g.getGradedOn(), g.getSubjectArea(), g.getMaterial(), g.getTotalCount(), correct,
        g.getWrongItems(), g.getFeedback(), g.getStatus());
  }

  @Test
  @DisplayName("given 정리 when 백업 then 줄마다 정리 직후 값의 지문(afterHash)을 남긴다")
  void backupRecordsAfterHash() {
    // given
    pollutedAcademy();

    // when
    cleanUp();

    // then
    assertThat(saved).extracting(GradingCleanupBackup::getAfterHash).doesNotContainNull();
    assertThat(saved.get(0).getAfterHash()).isEqualTo(CoordGradingCleanup.fingerprint(rows.get(0)));
    assertThat(saved.get(3).getAfterHash()).isEqualTo(CoordGradingCleanup.fingerprint(examRows.get(0)));
  }

  @Test
  @DisplayName("given 정리 뒤 아무도 고치지 않은 기록 when 되돌리기 then 정리 전 값으로 돌아오고 restored로 센다")
  void undoRestoresUnchangedRow() {
    // given
    pollutedAcademy();
    String before = rows.get(2).getWrongItems();
    Map<String, Object> result = cleanUp();

    // when
    Map<String, Integer> counts = undo(result);

    // then
    assertThat(rows.get(2).getTotalCount()).isEqualTo(4);
    assertThat(rows.get(2).getWrongItems()).isEqualTo(before);
    assertThat(counts).containsEntry("restored", 4).containsEntry("skippedChanged", 0).containsEntry("skippedOldBackup", 0);
  }

  @Test
  @DisplayName("given 정리 뒤 선생님이 고친 채점 기록 when 되돌리기 then 건너뛰고 선생님 값을 그대로 둔다")
  void undoSkipsTeacherEditedRow() {
    // given
    pollutedAcademy();
    Map<String, Object> result = cleanUp();
    teacherEdits(rows.get(2), 1); // 정리 뒤 맞은 수 2 → 1로 고침

    // when
    Map<String, Integer> counts = undo(result);

    // then
    EasyGradingRecord edited = rows.get(2);
    assertThat(edited.getCorrectCount()).isEqualTo(1);
    assertThat(edited.getTotalCount()).isEqualTo(2);
    assertThat(edited.getWrongItems()).doesNotContain("정답 없음");
    assertThat(counts).containsEntry("skippedChanged", 1);
  }

  @Test
  @DisplayName("given 고친 줄·고치지 않은 줄이 섞인 묶음 when 되돌리기 then 고치지 않은 줄만 돌리고 건수를 나눠 센다")
  void undoMixedBatchCounts() {
    // given: 채점 기록 3 + 응시 기록 1 중 채점 기록 1·응시 기록 1을 선생님이 고침
    pollutedAcademy();
    Map<String, Object> result = cleanUp();
    teacherEdits(rows.get(0), 2); // 시간 초과로 정리된 기록에 맞은 수를 넣음
    examRows.get(0).rescore(3, 2, "[" + WRONG + "]");

    // when
    Map<String, Integer> counts = undo(result);

    // then
    assertThat(counts).containsEntry("restored", 2).containsEntry("skippedChanged", 2).containsEntry("skippedOldBackup", 0);
    assertThat(rows.get(0).getStatus()).isEqualTo("TIMEOUT");
    assertThat(rows.get(0).getCorrectCount()).isEqualTo(2);
    assertThat(examRows.get(0).getTotalCount()).isEqualTo(3);
    assertThat(rows.get(1).getStatus()).isEqualTo("GRADED");
    assertThat(rows.get(2).getTotalCount()).isEqualTo(4);
  }

  @Test
  @DisplayName("given 고친 뒤 값이 없는 예전 백업(V1213 전) when 되돌리기 then 덮어쓰지 않고 skippedOldBackup으로 센다")
  void undoSkipsOldBackupWithoutAfterValues() {
    // given: 예전 방식 백업 — 정리 전 값만 있다
    EasyGradingRecord g = grading(7L, mine, 17L, "APP", null, null, "");
    g.update(g.getLessonRecord(), g.getGradedOn(), g.getSubjectArea(), g.getMaterial(), null, null, "[]",
        g.getFeedback(), "TIMEOUT");
    saved.add(new GradingCleanupBackup("old-batch", 3L, GradingCleanupBackup.GRADING, 7L, "GRADED", 3, 1,
        "[" + WRONG + "]", null, NOW));

    // when
    Map<String, Integer> counts = undo(Map.of("batchId", "old-batch"));

    // then
    assertThat(g.getStatus()).isEqualTo("TIMEOUT");
    assertThat(g.getWrongItems()).isEqualTo("[]");
    assertThat(counts).containsEntry("restored", 0).containsEntry("skippedChanged", 0).containsEntry("skippedOldBackup", 1);
  }

  @Test
  @DisplayName("given 두 학원을 각각 정리 when 한 학원 묶음을 되돌리기 then 다른 학원 기록은 정리된 그대로")
  void undoLeavesOtherAcademyRows() {
    // given
    pollutedAcademy();
    Map<String, Object> mineResult = cleanUp();
    Map<String, Object> otherPlan = new java.util.LinkedHashMap<>(cleanup.prepare(CoordGradingCleanup.KIND, 9L, null, null).plan());
    otherPlan.put("businessId", 9L);
    cleanup.execute(CoordGradingCleanup.KIND, JSON.valueToTree(otherPlan));
    assertThat(rows.get(5).getStatus()).isEqualTo("NOT_TAKEN");
    // 내 학원 묶음에 다른 학원 줄 번호가 끼어 있어도
    saved.add(new GradingCleanupBackup((String) mineResult.get("batchId"), 3L, GradingCleanupBackup.GRADING, 6L, "GRADED",
        2, 0, "[]", CoordGradingCleanup.fingerprint(rows.get(5)), NOW));

    // when
    Map<String, Integer> counts = undo(mineResult);

    // then
    assertThat(rows.get(0).getStatus()).isEqualTo("GRADED");
    assertThat(rows.get(5).getStatus()).isEqualTo("NOT_TAKEN");
    assertThat(rows.get(5).getTotalCount()).isNull();
    assertThat(examRows.get(2).getWrongItems()).doesNotContain("정답 없음");
    assertThat(counts).containsEntry("restored", 4).containsEntry("skippedChanged", 1);
  }

  @Test
  @DisplayName("given 같은 값 when 지문 then 같고, 값 하나만 달라도 다르다")
  void fingerprint() {
    // given / when
    String a = CoordGradingCleanup.fingerprint("GRADED", 2, 1, "[]");

    // then
    assertThat(a).hasSize(64).isEqualTo(CoordGradingCleanup.fingerprint("GRADED", 2, 1, "[]"));
    assertThat(a).isNotEqualTo(CoordGradingCleanup.fingerprint("GRADED", 2, 2, "[]"))
        .isNotEqualTo(CoordGradingCleanup.fingerprint(null, 2, 1, "[]"))
        .isNotEqualTo(CoordGradingCleanup.fingerprint("GRADED", 2, 1, null));
  }

  @Test
  @DisplayName("given 한글 오답 기록 when 지문 then DOMAIN.md 복원 SQL의 MySQL SHA2(CONCAT(JSON_QUOTE…))와 같은 값")
  void fingerprintMatchesMySqlRestoreSql() {
    // given: MySQL 8에서 SHA2(CONCAT('[',JSON_QUOTE('GRADED'),',',2,',','null',',',JSON_QUOTE(w),']'),256)으로 구한 값
    String w = "[" + WRONG + "]";

    // when
    String h = CoordGradingCleanup.fingerprint("GRADED", 2, null, w);

    // then
    assertThat(h).isEqualTo("5c8cf99c64365776c70894605c759568483b2a1849e86191b24162c02edffb11");
  }

  @Test
  @DisplayName("given 다른 학원 묶음 번호 when 되돌리기 then 거절")
  void restoreOtherAcademyBatch() {
    // given
    pollutedAcademy();
    Map<String, Object> result = cleanup.execute(CoordGradingCleanup.KIND,
        plan(cleanup.prepare(CoordGradingCleanup.KIND, 3L, null, null)));

    // when & then
    assertThatThrownBy(() -> cleanup.restore(9L, (String) result.get("batchId"))).isInstanceOf(IllegalStateException.class);
    assertThat(rows.get(0).getStatus()).isEqualTo("TIMEOUT");
  }

  @Test
  @DisplayName("given 앱 기록 when 판정 then 학생부 읽기와 같다: 시간 초과 > 미응시 > 정답 없는 문항만 빼기 > 그대로")
  void classify() {
    // given
    EasyGradingRecord timeout = grading(1L, mine, 1L, "APP", 1, 1, KEYLESS);
    EasyGradingRecord notTaken = grading(2L, mine, 1L, "APP", 2, null, UNANSWERED, KEYLESS);
    EasyGradingRecord answered = grading(3L, mine, 1L, "APP", 2, 0, WRONG, UNANSWERED);
    EasyGradingRecord onlyKeyless = grading(4L, mine, 1L, "APP", 1, 0, KEYLESS);

    // when & then
    assertThat(CoordGradingCleanup.classify(timeout, true).status()).isEqualTo("TIMEOUT");
    var nt = CoordGradingCleanup.classify(notTaken, false);
    assertThat(nt.status()).isEqualTo("NOT_TAKEN");
    assertThat(nt.keyless()).isEqualTo(1);
    var a = CoordGradingCleanup.classify(answered, false);
    assertThat(a.status()).isEqualTo("GRADED");
    assertThat(a.changed()).isFalse();
    var k = CoordGradingCleanup.classify(onlyKeyless, false);
    assertThat(k.status()).isEqualTo("GRADED");
    assertThat(k.changed()).isTrue();
    assertThat(k.kept()).isEmpty();
  }

  @Test
  @DisplayName("given 건수 when 요약 then 이름 없이 건수만 쓴 한국어 한 줄")
  void summary() {
    // given
    Map<String, Object> c = Map.of("timeoutRows", 2L, "notTakenRows", 1L, "keylessRows", 5L, "keylessItems", 9,
        "examResultRows", 4, "weaknessToRegenerate", 3L);

    // when
    String s = CoordGradingCleanup.summary(c);

    // then
    assertThat(s).isEqualTo("디지털 모의고사 채점 기록 정리 · 시간 초과 2건 · 미응시 1건 · 정답 없는 문항이 틀린 것으로 들어간 기록 5건(문항 9개)"
        + " · 응시 기록 4건 · 약점 정리를 다시 할 학생 3명");
  }
}
