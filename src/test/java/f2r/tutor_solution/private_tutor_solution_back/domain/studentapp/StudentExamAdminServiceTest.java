package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamViewer;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamAssignmentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamViewerRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighAppExams;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamItemCheck;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamItemCheckRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

/** 재원생 앱 관리: 볼 사람 지정·배정·점검 규칙(무DB). */
class StudentExamAdminServiceTest {

  private final StudentExamAssignmentRepository assignments = mock(StudentExamAssignmentRepository.class);
  private final StudentExamResultRepository results = mock(StudentExamResultRepository.class);
  private final StudentExamViewerRepository viewers = mock(StudentExamViewerRepository.class);
  private final EasyStudentRepository students = mock(EasyStudentRepository.class);
  private final TpExamRepository exams = mock(TpExamRepository.class);
  private final UserRepository users = mock(UserRepository.class);
  private final TpAttemptRepository attempts = mock(TpAttemptRepository.class);
  private final StudentExamItemCheckRepository itemChecks = mock(StudentExamItemCheckRepository.class);
  private final StudentExamAdminService service = new StudentExamAdminService(assignments, results, viewers,
      mock(StudentAppCodeService.class), students, exams, mock(TpQuestionRepository.class), users, new ObjectMapper(),
      attempts, itemChecks);

  private static AuthenticatedPrincipal who(long id, String role) {
    return new AuthenticatedPrincipal(id, "u" + id, role, null);
  }

  @Test
  @DisplayName("given 원장·지정 강사·지정 안 된 강사·해제된 강사 when 응시 기록 권한을 보면 then 원장과 지정 강사만 통과")
  void canView_onlyAdminAndDesignated() {
    // given
    when(viewers.findByBusinessIdAndUserId(1L, 20L)).thenReturn(Optional.of(new StudentExamViewer(1L, 20L, 1L, LocalDateTime.now())));
    StudentExamViewer revoked = new StudentExamViewer(1L, 22L, 1L, LocalDateTime.now());
    revoked.revoke(LocalDateTime.now());
    when(viewers.findByBusinessIdAndUserId(1L, 22L)).thenReturn(Optional.of(revoked));
    when(viewers.findByBusinessIdAndUserId(1L, 21L)).thenReturn(Optional.empty());
    // when / then
    assertThat(service.canView(who(1, "ADMIN"), 1L)).isTrue();
    assertThat(service.canView(who(20, "TUTOR"), 1L)).isTrue();
    assertThat(service.canView(who(21, "TUTOR"), 1L)).isFalse();
    assertThat(service.canView(who(22, "TUTOR"), 1L)).isFalse();
    assertThat(service.canView(null, 1L)).isFalse();
    assertThatThrownBy(() -> service.requireViewer(who(21, "TUTOR"), 1L)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("given 학생 계정 아이디 when 볼 사람으로 지정하면 then 거절(강사·관리자만)")
  void addViewer_rejectsStudentAccount() {
    // given
    User u = mock(User.class);
    when(u.getRole()).thenReturn(Role.STUDENT);
    when(users.findByLoginId("kid")).thenReturn(Optional.of(u));
    // when / then
    assertThatThrownBy(() -> service.addViewer(1L, "kid", 1L)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("강사");
    verify(viewers, never()).save(any());
  }

  @Test
  @DisplayName("given 학원 예상문제 코드 when 배정하면 then 이 사업체와 연결된 학원의 자료일 때만 배정된다")
  void assign_studyPackOnlyForOwningAcademy() {
    // given
    String code = "PACK-0f8fad5b-d9cb-469f-a165-70867728950e";
    var packs = mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams.class);
    ReflectionTestUtils.setField(service, "studyPacks", packs);
    TpExam pack = exam(5L, code, "STUDYPACK", "예상문제");
    enrolled(7L);
    when(packs.ensure(1L, code, null)).thenReturn(Optional.of(pack));
    when(packs.ensure(2L, code, null)).thenReturn(Optional.empty());
    when(assignments.findByBusinessIdAndStudentIdAndExamCode(any(), any(), any())).thenReturn(Optional.empty());
    // when / then
    assertThatThrownBy(() -> service.assign(2L, 7L, code, 9L)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("이 학원");
    verify(assignments, never()).save(any());
    service.assign(1L, 7L, code, 9L);
    verify(assignments).save(any());
  }

  private EasyStudent enrolled(long id) {
    EasyStudent s = EasyStudent.builder().name("가명").status(EasyStudentStatus.ENROLLED).build();
    ReflectionTestUtils.setField(s, "studentId", id);
    when(students.findById(id)).thenReturn(Optional.of(s));
    return s;
  }

  private static TpExam exam(long id, String code, String kind, String title) {
    TpExam e = mock(TpExam.class);
    when(e.getExamId()).thenReturn(id);
    when(e.getExamCode()).thenReturn(code);
    when(e.getKind()).thenReturn(kind);
    when(e.getTitle()).thenReturn(title);
    return e;
  }

  @Test
  @DisplayName("given 공개된 TOEIC 회차 when 재원생에게 배정하면 then 배정이 저장된다(내신만 되던 제한을 넓힘)")
  void assign_acceptsToeic() {
    // given
    enrolled(7L);
    TpExam toeic = exam(30L, "TP-TOEIC-2", "TOEIC", "TOEIC 2회");
    when(exams.findByExamCodeAndStatus("TP-TOEIC-2", "PUBLISHED")).thenReturn(Optional.of(toeic));
    when(assignments.findByBusinessIdAndStudentIdAndExamCode(1L, 7L, "TP-TOEIC-2")).thenReturn(Optional.empty());
    // when
    service.assign(1L, 7L, "TP-TOEIC-2", 1L);
    // then
    verify(assignments).save(any());
  }

  @Test
  @DisplayName("given 배정 목록에 없는 종류의 시험 when 배정하면 then 거절")
  void assign_rejectsUnknownKind() {
    // given
    enrolled(7L);
    TpExam other = exam(31L, "TP-X-1", "SPEAKING_LAB", "연습");
    when(exams.findByExamCodeAndStatus("TP-X-1", "PUBLISHED")).thenReturn(Optional.of(other));
    // when / then
    assertThatThrownBy(() -> service.assign(1L, 7L, "TP-X-1", 1L)).isInstanceOf(IllegalArgumentException.class);
    verify(assignments, never()).save(any());
  }

  @Test
  @DisplayName("given 처음 배정하는 예비고1 모의고사 회차 when 재원생에게 배정하면 then 그 회차를 시험으로 만든 뒤 배정이 저장된다")
  void assign_preHighCreatesRoundOnFirstAssignment() {
    // given
    PreHighAppExams preHigh = mock(PreHighAppExams.class);
    StudentExamAdminService withPreHigh = new StudentExamAdminService(assignments, results, viewers,
        mock(StudentAppCodeService.class), students, exams, mock(TpQuestionRepository.class), users, new ObjectMapper(),
        attempts, itemChecks, preHigh);
    enrolled(7L);
    TpExam round = exam(40L, "PREHIGH-P4-R03", "PREHIGH", "예비고1 모의고사 4부 · 수능 어휘 3회");
    when(preHigh.ensure("PREHIGH-P4-R03")).thenReturn(Optional.of(round));
    when(assignments.findByBusinessIdAndStudentIdAndExamCode(1L, 7L, "PREHIGH-P4-R03")).thenReturn(Optional.empty());
    // when
    withPreHigh.assign(1L, 7L, "PREHIGH-P4-R03", 1L);
    // then
    verify(preHigh).ensure("PREHIGH-P4-R03");
    verify(assignments).save(any());
  }

  @Test
  @DisplayName("given 없는 예비고1 회차 when 배정하면 then 거절되고 배정은 저장되지 않는다")
  void assign_preHighRejectsMissingRound() {
    // given
    PreHighAppExams preHigh = mock(PreHighAppExams.class);
    StudentExamAdminService withPreHigh = new StudentExamAdminService(assignments, results, viewers,
        mock(StudentAppCodeService.class), students, exams, mock(TpQuestionRepository.class), users, new ObjectMapper(),
        attempts, itemChecks, preHigh);
    enrolled(7L);
    when(preHigh.ensure("PREHIGH-P4-R99")).thenReturn(Optional.empty());
    // when / then
    assertThatThrownBy(() -> withPreHigh.assign(1L, 7L, "PREHIGH-P4-R99", 1L)).isInstanceOf(IllegalArgumentException.class);
    verify(assignments, never()).save(any());
  }

  @Test
  @DisplayName("given 예비고1 모의고사 회차 목록 when 배정 목록을 보면 then 기존 시험 뒤에 부 이름 묶음으로 나온다")
  void exams_appendsPreHighRoundsGroupedByPart() {
    // given
    PreHighAppExams preHigh = mock(PreHighAppExams.class);
    StudentExamAdminService withPreHigh = new StudentExamAdminService(assignments, results, viewers,
        mock(StudentAppCodeService.class), students, exams, mock(TpQuestionRepository.class), users, new ObjectMapper(),
        attempts, itemChecks, preHigh);
    TpExam naesin = exam(3L, "N1", "NAESIN", "내신 1");
    when(exams.findByKindAndStatusOrderByExamIdAsc("NAESIN", "PUBLISHED")).thenReturn(java.util.List.of(naesin));
    when(preHigh.options()).thenReturn(java.util.List.of(
        new PreHighAppExams.Option("PREHIGH-P4-R01", "예비고1 모의고사 4부 · 수능 어휘 1회", 50, "4부 · 수능 어휘")));
    // when
    var list = withPreHigh.exams();
    // then
    assertThat(list).extracting(StudentExamAdminService.ExamOption::examCode).containsExactly("N1", "PREHIGH-P4-R01");
    assertThat(list.get(1).kind()).isEqualTo("PREHIGH");
    assertThat(list.get(1).kindLabel()).isEqualTo("예비고1 모의고사 4부 · 수능 어휘");
    assertThat(list.get(1).questionCount()).isEqualTo(50);
  }

  @Test
  @DisplayName("given 내신·TOEIC·iBT·어휘·SAT 공개 회차 when 배정 목록을 보면 then 내신→TOEIC→iBT→어휘→SAT 순으로 종류 이름과 함께 나온다")
  void exams_listsAllKindsInOrderWithLabels() {
    // given
    TpExam sat = exam(5L, "S1", "SAT", "SAT 1");
    TpExam toeic = exam(4L, "T1", "TOEIC", "TOEIC 1");
    TpExam naesin = exam(3L, "N1", "NAESIN", "내신 1");
    TpExam ibt = exam(1L, "P1", "PRACTICE", "iBT 1");
    TpExam vocab = exam(2L, "V1", "VOCAB", "어휘 1");
    when(exams.findByKindAndStatusOrderByExamIdAsc("SAT", "PUBLISHED")).thenReturn(java.util.List.of(sat));
    when(exams.findByKindAndStatusOrderByExamIdAsc("TOEIC", "PUBLISHED")).thenReturn(java.util.List.of(toeic));
    when(exams.findByKindAndStatusOrderByExamIdAsc("NAESIN", "PUBLISHED")).thenReturn(java.util.List.of(naesin));
    when(exams.findByKindAndStatusOrderByExamIdAsc("PRACTICE", "PUBLISHED")).thenReturn(java.util.List.of(ibt));
    when(exams.findByKindAndStatusOrderByExamIdAsc("VOCAB", "PUBLISHED")).thenReturn(java.util.List.of(vocab));
    // when
    var list = service.exams();
    // then
    assertThat(list).extracting(StudentExamAdminService.ExamOption::examCode).containsExactly("N1", "T1", "P1", "V1", "S1");
    assertThat(list).extracting(StudentExamAdminService.ExamOption::kindLabel).containsExactly("내신", "TOEIC", "iBT", "어휘", "SAT");
  }

  @Test
  @DisplayName("given 다른 사업체의 응시 기록 번호 when 점검하면 then 찾을 수 없음(사업체를 넘어 점검 못 함)")
  void check_scopedToBusiness() {
    // given
    StudentExamResult r = StudentExamResult.builder().businessId(2L).studentId(7L).attemptId(1L).examCode("X").examTitle("t")
        .attemptNo(1).startedAt(LocalDateTime.now()).submittedAt(LocalDateTime.now()).durationSec(1).totalCount(1).correctCount(1)
        .createdAt(LocalDateTime.now()).build();
    when(results.findById(5L)).thenReturn(Optional.of(r));
    // when / then
    assertThatThrownBy(() -> service.check(1L, 5L, 1L)).isInstanceOf(IllegalArgumentException.class);
    assertThat(r.getCheckedAt()).isNull();
  }

  private StudentExamResult result(long id, LocalDateTime started, LocalDateTime submitted, int total, int correct, String wrongJson) {
    StudentExamResult r = StudentExamResult.builder().businessId(1L).studentId(7L).attemptId(500L + id).examCode("TP-TOEIC-1")
        .examTitle("TOEIC 1회").attemptNo(1).startedAt(started).submittedAt(submitted)
        .durationSec((int) java.time.Duration.between(started, submitted).getSeconds()).score(0).maxScore(990)
        .totalCount(total).correctCount(correct).wrongItems(wrongJson).createdAt(submitted).build();
    ReflectionTestUtils.setField(r, "resultId", id);
    return r;
  }

  private TpAttempt attempt(long id, LocalDateTime deadline) {
    TpAttempt a = new TpAttempt();
    a.setAttemptId(id);
    a.setDeadlineAt(deadline);
    return a;
  }

  @Test
  @DisplayName("given 답한 오답 1개·무응답 2개 when 응시 기록을 그리면 then 무응답 2·점검 진행 1/3, 제때 낸 응시는 시간 초과 아님")
  void view_countsUnansweredAndProgress() {
    // given
    LocalDateTime start = LocalDateTime.of(2026, 12, 1, 10, 0);
    StudentExamResult r = result(1L, start, start.plusMinutes(50), 3, 0,
        "[{\"no\":\"5\",\"topic\":\"\",\"reason\":\"내 답 ② · 정답 ③\"},"
        + "{\"no\":\"119\",\"topic\":\"\",\"reason\":\"내 답 없음 · 정답 ①\"},"
        + "{\"no\":\"120\",\"topic\":\"\",\"reason\":\"내 답 없음 · 정답 ②\"}]");
    // when
    var v = service.view(r, "가명 학생A", attempt(501L, start.plusMinutes(120)), 1);
    // then
    assertThat(v.unansweredCount()).isEqualTo(2);
    assertThat(v.reviewDone()).isEqualTo(1);
    assertThat(v.reviewTotal()).isEqualTo(3);
    assertThat(v.timedOut()).isFalse();
    assertThat(v.timeLimitSec()).isEqualTo(7200);
  }

  @Test
  @DisplayName("given 시작 뒤 5일 지나 답 없이 제출된 응시 when 그리면 then 시간 초과로 표시되고 저장된 걸린 시간은 그대로 둔다")
  void view_marksAbandonedAttemptAsTimedOut() {
    // given: 제한 120분, 5일 뒤(7543분) 제출, 120문항 모두 무응답
    LocalDateTime start = LocalDateTime.of(2026, 12, 1, 10, 0);
    StringBuilder json = new StringBuilder("[");
    for (int i = 1; i <= 120; i++) json.append(i > 1 ? "," : "").append("{\"no\":\"").append(i).append("\",\"topic\":\"\",\"reason\":\"내 답 없음 · 정답 ①\"}");
    StudentExamResult r = result(2L, start, start.plusMinutes(7543), 120, 0, json.append("]").toString());
    // when
    var v = service.view(r, "가명 학생B", attempt(502L, start.plusMinutes(120)), 0);
    // then
    assertThat(v.timedOut()).isTrue();
    assertThat(v.unansweredCount()).isEqualTo(120);
    assertThat(v.durationSec()).isEqualTo(7543 * 60);
    assertThat(v.timeLimitSec()).isEqualTo(7200);
  }

  @Test
  @DisplayName("given 응시 기록 목록 when 불러오면 then 문항 점검 완료 수를 기록별로 센다")
  void results_countsDoneChecksPerResult() {
    // given
    LocalDateTime start = LocalDateTime.of(2026, 12, 1, 10, 0);
    StudentExamResult r = result(3L, start, start.plusMinutes(30), 2, 0,
        "[{\"no\":\"1\",\"topic\":\"\",\"reason\":\"내 답 ② · 정답 ③\"},{\"no\":\"2\",\"topic\":\"\",\"reason\":\"내 답 ② · 정답 ③\"}]");
    when(results.findByBusinessIdAndCheckedAtIsNullOrderBySubmittedAtDesc(1L)).thenReturn(java.util.List.of(r));
    when(students.findAllById(any())).thenReturn(java.util.List.of());
    when(attempts.findAllById(any())).thenReturn(java.util.List.of(attempt(503L, start.plusMinutes(60))));
    StudentExamItemCheck done = new StudentExamItemCheck(3L, 11L, 1, 9L, start);
    done.markDone(true, 9L, start);
    StudentExamItemCheck open = new StudentExamItemCheck(3L, 12L, 2, 9L, start);
    when(itemChecks.findByResultIdIn(any())).thenReturn(java.util.List.of(done, open));
    // when
    var list = service.results(1L, true);
    // then
    assertThat(list).hasSize(1);
    assertThat(list.get(0).reviewDone()).isEqualTo(1);
    assertThat(list.get(0).reviewTotal()).isEqualTo(2);
  }

  @Test
  @DisplayName("given TestPrep 응시가 없는 예비고1 기록 when 목록·한 줄을 그리면 then 응시를 찾지 않고 시간 제한 없이 그린다")
  void results_preHighWithoutAttempt() {
    // given
    LocalDateTime start = LocalDateTime.of(2026, 12, 12, 10, 0);
    StudentExamResult r = StudentExamResult.builder().businessId(1L).studentId(7L).attemptKey("k-1")
        .examCode("prehigh:p6:r1").examTitle("예비고1 영어 6부 · 고2 실전 독해 1회").attemptNo(1).startedAt(start)
        .submittedAt(start.plusMinutes(50)).durationSec(3000).score(1).maxScore(2).totalCount(2).correctCount(1)
        .wrongItems("[{\"no\":\"2\",\"topic\":\"독해 19번\",\"reason\":\"내 답 없음 · 정답 ②\"}]")
        .answerSheet("[]").createdAt(start).build();
    org.springframework.test.util.ReflectionTestUtils.setField(r, "resultId", 9L);
    when(results.findByBusinessIdAndCheckedAtIsNullOrderBySubmittedAtDesc(1L)).thenReturn(java.util.List.of(r));
    when(students.findAllById(any())).thenReturn(java.util.List.of());
    when(attempts.findAllById(any())).thenReturn(java.util.List.of());
    when(itemChecks.findByResultIdIn(any())).thenReturn(java.util.List.of());
    // when
    var list = service.results(1L, true);
    var one = service.view(r, "가명 학생C");
    // then
    assertThat(list).singleElement().satisfies(v -> {
      assertThat(v.unansweredCount()).isEqualTo(1);
      assertThat(v.timeLimitSec()).isNull();
      assertThat(v.timedOut()).isFalse();
    });
    assertThat(one.examCode()).isEqualTo("prehigh:p6:r1");
    org.mockito.Mockito.verify(attempts).findAllById(java.util.List.of());
    org.mockito.Mockito.verify(attempts, org.mockito.Mockito.never()).findById(any());
  }
}
