package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingView;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamAssignment;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamAssignmentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppPrincipals;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AttemptSummary;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;
import org.junit.jupiter.api.DisplayName;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** 재원생 앱 학생 쪽: 배정된 시험만 시작, 제출하면 응시 기록·학생부 채점 기록 자동 저장(무DB). */
class StudentExamAppServiceTest {

  private final StudentAppCodeService codes = mock(StudentAppCodeService.class);
  private final StudentExamAssignmentRepository assignments = mock(StudentExamAssignmentRepository.class);
  private final StudentExamResultRepository results = mock(StudentExamResultRepository.class);
  private final TestPrepService testPrep = mock(TestPrepService.class);
  private final TpExamRepository exams = mock(TpExamRepository.class);
  private final TpQuestionRepository questions = mock(TpQuestionRepository.class);
  private final TpAttemptRepository attempts = mock(TpAttemptRepository.class);
  private final EasyLessonRecordService lessonRecords = mock(EasyLessonRecordService.class);
  private final EasyStudentRepository students = mock(EasyStudentRepository.class);
  private final ExamAssignments versioned = mock(ExamAssignments.class);
  private final f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.OpenExamPoints prices =
      mock(f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.OpenExamPoints.class);
  private final StudentExamAppService service = new StudentExamAppService(codes, assignments, results, testPrep, exams,
      questions, attempts, lessonRecords, students, new ObjectMapper(), versioned, prices);

  private final StudentAppCode code = code();
  private final AuthenticatedPrincipal p = StudentAppPrincipals.of(code);

  private static StudentAppCode code() {
    StudentAppCode c = new StudentAppCode(1L, 7L, "h".repeat(64), "QT", 9L, LocalDateTime.now());
    ReflectionTestUtils.setField(c, "codeId", 3L);
    return c;
  }

  private ReviewItem item(int no, boolean correct, String explanation) {
    return new ReviewItem((long) no, "S", "NAESIN_MC5", null, null, null, List.of(), correct ? "B" : "A", "B", correct,
        true, explanation, no, null, null);
  }

  @Test
  @DisplayName("given 배정 안 된 시험 when 시작하면 then 403이고 응시는 만들지 않는다")
  void start_rejectsUnassigned() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(assignments.findByBusinessIdAndStudentIdAndExamCode(1L, 7L, "X")).thenReturn(Optional.empty());
    // when / then
    assertThatThrownBy(() -> service.start(p, "X", null)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("배정");
    verify(testPrep, never()).start(any(), any());
  }

  @Test
  @DisplayName("given 학원 예상문제 when 시작하면 then 배정받은 학생만 전용 길로 시작하고, 배정이 없으면 403이다")
  void start_studyPackNeedsAssignment() {
    // given
    String pack = "PACK-0f8fad5b-d9cb-469f-a165-70867728950e";
    var view = mock(f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AttemptView.class);
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(assignments.findByBusinessIdAndStudentIdAndExamCode(1L, 7L, pack))
        .thenReturn(Optional.empty(), Optional.of(new StudentExamAssignment(1L, 7L, pack, 9L, LocalDateTime.now())));
    when(testPrep.startStudyPack(p, pack)).thenReturn(Optional.of(view));
    // when / then
    assertThatThrownBy(() -> service.start(p, pack, null)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("배정");
    verify(testPrep, never()).startStudyPack(any(), any());
    assertThat(service.start(p, pack, null)).isSameAs(view);
    verify(testPrep, never()).start(any(), any());
  }

  @Test
  @DisplayName("given 배정이 없는 학생 when 토플·SAT 세트를 고르면 then 바로 시작하고, 목록에는 마지막 결과가 보인다")
  void openExams_startWithoutAssignment() {
    // given
    var view = mock(f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AttemptView.class);
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(assignments.findByBusinessIdAndStudentIdAndExamCode(1L, 7L, "TP-2")).thenReturn(Optional.empty());
    when(exams.findByExamCodeAndStatus("TP-2", "PUBLISHED")).thenReturn(Optional.of(TpExam.create("TP-2", "PRACTICE", "Set 02", null, null, 5400, "PUBLISHED")));
    when(testPrep.start(eq(p), any())).thenReturn(view);
    when(testPrep.listExams("PRACTICE")).thenReturn(List.of(new f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ExamListItem(
        1L, "TP-2", "PRACTICE", "Set 02", null, null, null, 5400, 120)));
    when(testPrep.history(p)).thenReturn(List.of(new AttemptSummary(5L, "TP-2", "PRACTICE", "Set 02", "SUBMITTED", "", "2026-12-27 10:00", 4.5, 70.0,
        120, null, null, 70, 107)));
    // when / then
    assertThat(service.start(p, "TP-2", null)).isSameAs(view);
    assertThat(service.openExams(p)).singleElement()
        .satisfies(e -> assertThat(List.of(e.state(), e.attemptId(), e.band())).isEqualTo(List.of("DONE", 5L, 4.5)));
  }

  @Test
  @DisplayName("given 뺀(removedAt) 배정 when 시작하면 then 403")
  void start_rejectsRemovedAssignment() {
    // given
    StudentExamAssignment a = new StudentExamAssignment(1L, 7L, "X", 9L, LocalDateTime.now());
    a.remove(LocalDateTime.now());
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(assignments.findByBusinessIdAndStudentIdAndExamCode(1L, 7L, "X")).thenReturn(Optional.of(a));
    // when / then
    assertThatThrownBy(() -> service.start(p, "X", null)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 폐기된 코드 when 앱 기능을 부르면 then 401")
  void session_revokedIs401() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.empty());
    // when / then
    assertThatThrownBy(() -> service.me(p)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("다시 로그인");
  }

  @Test
  @DisplayName("given 두 번째 응시 제출 when 기록하면 then 2번째 응시·점수·걸린 시간·오답(번호·유형·내 답/정답)이 학생부(source=APP)와 응시 기록에 남고 학생부 날짜는 한국 날짜다")
  void submit_recordsResultAndGrading() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    TpAttempt attempt = new TpAttempt();
    attempt.setUserId(-7L); attempt.setExamId(11L); attempt.setStatus("SUBMITTED");
    LocalDateTime start = LocalDateTime.of(2026, 11, 26, 16, 0, 0);
    attempt.setStartedAt(start); attempt.setSubmittedAt(start.plusSeconds(754));
    when(attempts.findById(50L)).thenReturn(Optional.of(attempt));
    TpExam exam = mock(TpExam.class);
    when(exam.getExamCode()).thenReturn("TP-NAESIN-APM2-2602-R01");
    when(exam.getTitle()).thenReturn("압구정중 2학년 기말 1회");
    when(exams.findById(11L)).thenReturn(Optional.of(exam));
    when(testPrep.review(p, 50L)).thenReturn(new ReviewView(50L, "t", "NAESIN", null, false, null, null, List.of(),
        List.of(item(1, false, "정답 ② · 발음부호 (3점)\n설명"), item(2, true, "정답 ②"), item(3, false, "정답 ② · 어법 (4점)\n어법 포인트: 관계대명사 what")),
        null, 4, 11));
    when(results.findByAttemptId(50L)).thenReturn(Optional.empty());
    when(results.countByBusinessIdAndStudentIdAndExamCode(1L, 7L, "TP-NAESIN-APM2-2602-R01")).thenReturn(1L);
    when(lessonRecords.createGrading(eq(1L), eq(7L), any(GradingForm.class), eq("APP"))).thenReturn(
        new GradingView(99L, 7L, null, "2026-11-26", null, null, 3, 1, List.of(), null, "GRADED", "APP", List.of()));
    when(results.save(any(StudentExamResult.class))).thenAnswer(i -> i.getArgument(0));
    // when: 운영 서버(UTC)가 16:12에 기록한 제출 = 한국 11월 27일 01:12
    TimeZone original = TimeZone.getDefault();
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    try {
      service.submit(p, 50L, null);
    } finally {
      TimeZone.setDefault(original);
    }
    // then: 학생부 채점 날짜는 한국 날짜(서버 날짜 11월 26일이 아님)
    ArgumentCaptor<GradingForm> form = ArgumentCaptor.forClass(GradingForm.class);
    verify(lessonRecords).createGrading(eq(1L), eq(7L), form.capture(), eq("APP"));
    assertThat(form.getValue().gradedOn()).isEqualTo("2026-11-27");
    assertThat(form.getValue().material()).isEqualTo("압구정중 2학년 기말 1회 · 2번째 응시");
    assertThat(form.getValue().totalCount()).isEqualTo(3);
    assertThat(form.getValue().correctCount()).isEqualTo(1);
    assertThat(form.getValue().wrongItems()).extracting(w -> w.no() + "|" + w.topic() + "|" + w.reason())
        .containsExactly("1|발음부호|내 답 ① · 정답 ②", "3|관계대명사 what|내 답 ① · 정답 ②");
    assertThat(form.getValue().feedback()).contains("2번째 응시", "점수 4/11", "걸린 시간 12분 34초");
    assertThat(form.getValue().feedback()).doesNotContain("채점 대상 아님");
    ArgumentCaptor<StudentExamResult> saved = ArgumentCaptor.forClass(StudentExamResult.class);
    verify(results).save(saved.capture());
    assertThat(saved.getValue().getAttemptNo()).isEqualTo(2);
    assertThat(saved.getValue().getDurationSec()).isEqualTo(754);
    assertThat(saved.getValue().getGradingId()).isEqualTo(99L);
    assertThat(saved.getValue().getCheckedAt()).isNull();
  }

  @Test
  @DisplayName("given 정답 키 없는 녹음·서술형 문항이 섞인 응시 when 기록하면 then 그 문항은 전체·틀린 문항에서 빠지고 「채점 대상 아님」으로 적힌다")
  void submit_excludesKeylessItems() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    TpAttempt attempt = new TpAttempt();
    attempt.setUserId(-7L); attempt.setExamId(11L); attempt.setStatus("SUBMITTED");
    LocalDateTime start = LocalDateTime.of(2026, 12, 9, 16, 0, 0);
    attempt.setStartedAt(start); attempt.setSubmittedAt(start.plusSeconds(300));
    when(attempts.findById(51L)).thenReturn(Optional.of(attempt));
    TpExam exam = mock(TpExam.class);
    when(exam.getExamCode()).thenReturn("TP-X");
    when(exam.getTitle()).thenReturn("기말 1회");
    when(exams.findById(11L)).thenReturn(Optional.of(exam));
    ReviewItem recording = new ReviewItem(3L, "S", "SPEAKING", null, null, null, List.of(), "[녹음 응답 저장됨 — 길이 9KB]",
        null, null, false, null, 3, null, null);
    ReviewItem essay = new ReviewItem(4L, "S", "NAESIN_ESSAY", null, null, null, List.of(), "free text", null, null,
        false, null, 4, null, null);
    when(testPrep.review(p, 51L)).thenReturn(new ReviewView(51L, "t", "NAESIN", null, false, null, null, List.of(),
        List.of(item(1, false, "정답 ②"), item(2, true, "정답 ②"), recording, essay), null, 3, 6));
    when(results.findByAttemptId(51L)).thenReturn(Optional.empty());
    when(lessonRecords.createGrading(eq(1L), eq(7L), any(GradingForm.class), eq("APP"))).thenReturn(
        new GradingView(100L, 7L, null, "2026-12-09", null, null, 2, 1, List.of(), null, "GRADED", "APP", List.of()));
    when(results.save(any(StudentExamResult.class))).thenAnswer(i -> i.getArgument(0));
    // when
    service.submit(p, 51L, null);
    // then
    ArgumentCaptor<GradingForm> form = ArgumentCaptor.forClass(GradingForm.class);
    verify(lessonRecords).createGrading(eq(1L), eq(7L), form.capture(), eq("APP"));
    assertThat(form.getValue().totalCount()).isEqualTo(2);
    assertThat(form.getValue().correctCount()).isEqualTo(1);
    assertThat(form.getValue().wrongItems()).extracting(w -> w.no()).containsExactly("1");
    assertThat(form.getValue().feedback()).contains("채점 대상 아님 2문항");
    ArgumentCaptor<StudentExamResult> saved = ArgumentCaptor.forClass(StudentExamResult.class);
    verify(results).save(saved.capture());
    assertThat(saved.getValue().getTotalCount()).isEqualTo(2);
  }

  @Test
  @DisplayName("given 이미 기록한 응시 when 다시 제출하면 then 학생부·응시 기록을 또 만들지 않는다")
  void submit_isIdempotent() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(results.findByAttemptId(50L)).thenReturn(Optional.of(mock(StudentExamResult.class)));
    // when
    service.submit(p, 50L, null);
    // then
    verify(lessonRecords, never()).createGrading(any(), any(), any(), any());
    verify(results, never()).save(any());
  }

  @Test
  @DisplayName("given 해설 문자열 when 오답 유형을 뽑으면 then 어법 포인트 > 첫 줄 유형 > 빈 값 순")
  void topic_parsing() {
    // given / when / then
    assertThat(ReflectionTestUtils.<String>invokeMethod(StudentExamAppService.class, "topic", "정답 ④ · 어휘(영영풀이) (3점)\n...")).isEqualTo("어휘(영영풀이)");
    assertThat(ReflectionTestUtils.<String>invokeMethod(StudentExamAppService.class, "topic", "정답 ④ · 어법 (4점)\n어법 포인트: 분사구문")).isEqualTo("분사구문");
    assertThat(ReflectionTestUtils.<String>invokeMethod(StudentExamAppService.class, "topic", "설명만 있음")).isEmpty();
    assertThat(ReflectionTestUtils.<String>invokeMethod(StudentExamAppService.class, "topic", (Object) null)).isEmpty();
    assertThat(ReflectionTestUtils.<String>invokeMethod(StudentExamAppService.class, "circ", "B,D")).isEqualTo("②, ④");
    assertThat(ReflectionTestUtils.<String>invokeMethod(StudentExamAppService.class, "circ", (Object) null)).isEqualTo("없음");
  }

  @Test
  @DisplayName("given TOEIC 회차 배정과 내신·예비고1 응시 기록 when 첫 화면 정보를 읽으면 then 시험·기록마다 종류(kind)가 담기고 예비고1 기록은 앱 목록에서 빠진다")
  void me_carriesKindForExamsAndResults() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(assignments.findByBusinessIdAndStudentIdAndRemovedAtIsNullOrderByAssignedAtDesc(1L, 7L))
        .thenReturn(List.of(new StudentExamAssignment(1L, 7L, "TP-TOEIC-2", 9L, LocalDateTime.now())));
    TpExam toeic = mock(TpExam.class);
    when(toeic.getExamId()).thenReturn(30L);
    when(toeic.getTitle()).thenReturn("TOEIC 2회");
    when(toeic.getKind()).thenReturn("TOEIC");
    when(exams.findByExamCodeAndStatus("TP-TOEIC-2", "PUBLISHED")).thenReturn(Optional.of(toeic));
    TpExam naesin = mock(TpExam.class);
    when(naesin.getKind()).thenReturn("NAESIN");
    when(exams.findByExamCode("NT-1")).thenReturn(Optional.of(naesin));
    StudentExamResult done = StudentExamResult.builder().businessId(1L).studentId(7L).attemptId(11L).examCode("NT-1")
        .examTitle("내신 1회").attemptNo(1).startedAt(LocalDateTime.now()).submittedAt(LocalDateTime.now()).durationSec(60)
        .totalCount(10).correctCount(9).createdAt(LocalDateTime.now()).build();
    // 예비고1 모의고사 기록(응시 없음)은 앱 목록에 넣지 않는다(회원 화면에서 본다)
    StudentExamResult preHigh = StudentExamResult.builder().businessId(1L).studentId(7L).attemptKey("k-1")
        .examCode("prehigh:p6:r1").examTitle("예비고1 영어 6부").attemptNo(1).startedAt(LocalDateTime.now())
        .submittedAt(LocalDateTime.now()).durationSec(60).totalCount(2).correctCount(1).createdAt(LocalDateTime.now()).build();
    when(results.findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(1L, 7L)).thenReturn(List.of(preHigh, done));
    when(testPrep.history(p)).thenReturn(List.of());
    when(students.findById(7L)).thenReturn(Optional.empty());
    // when
    var me = service.me(p);
    // then
    assertThat(me.exams()).singleElement().satisfies(e -> {
      assertThat(e.examCode()).isEqualTo("TP-TOEIC-2");
      assertThat(e.kind()).isEqualTo("TOEIC");
    });
    assertThat(me.results()).singleElement().satisfies(r -> assertThat(r.kind()).isEqualTo("NAESIN"));
  }

  @Test
  @DisplayName("given 내 응시 기록과 다른 학생 기록 when ownResult로 찾으면 then 내 것만 돌려준다")
  void ownResult_onlySameBusinessAndStudent() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    LocalDateTime t = LocalDateTime.of(2026, 12, 1, 10, 0);
    StudentExamResult mine = StudentExamResult.builder().businessId(1L).studentId(7L).attemptId(11L).examCode("X").examTitle("X")
        .attemptNo(1).startedAt(t).submittedAt(t).durationSec(0).totalCount(1).correctCount(0).createdAt(t).build();
    StudentExamResult other = StudentExamResult.builder().businessId(1L).studentId(8L).attemptId(12L).examCode("X").examTitle("X")
        .attemptNo(1).startedAt(t).submittedAt(t).durationSec(0).totalCount(1).correctCount(0).createdAt(t).build();
    when(results.findByAttemptId(11L)).thenReturn(Optional.of(mine));
    when(results.findByAttemptId(12L)).thenReturn(Optional.of(other));
    // when / then
    assertThat(service.ownResult(p, 11L)).contains(mine);
    assertThat(service.ownResult(p, 12L)).isEmpty();
    assertThat(service.ownResult(p, 13L)).isEmpty();
  }

  // ── 시간이 지난 개인 배정 응시(0/120·「걸린 시간 7543분」 기록의 원인) ──
  // 실제 사례: 90분 시험을 시작하고 닫은 뒤 7543분(약 5일) 뒤 「이어 풀기」로 열자, 남은 시간 0초에서 화면 타이머가
  // 빈 답안을 자동 제출했고 0점·걸린 시간 7543분 기록이 남았다.

  private void assignedExam(String examCode) {
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(assignments.findByBusinessIdAndStudentIdAndExamCode(1L, 7L, examCode))
        .thenReturn(Optional.of(new StudentExamAssignment(1L, 7L, examCode, 9L, LocalDateTime.now())));
    when(testPrep.history(p)).thenReturn(List.of(new AttemptSummary(60L, examCode, "NAESIN", "기말 1회", "IN_PROGRESS",
        null, null, null, null, 20, null, null, null, null)));
  }

  @Test
  @DisplayName("given 7543분 전에 시작해 답 없이 닫은 개인 배정 응시 when 앱에서 그 시험을 다시 시작하면 then 응시를 ABANDONED로 끝내고 새 응시를 시작하며 0점 기록은 남기지 않는다")
  void start_expiredEmptyAttempt_startsFreshWithoutRecord() {
    // given
    assignedExam("NT-1");
    when(testPrep.closeExpiredUnversioned(p, 60L)).thenReturn(TestPrepService.CLOSED_ABANDONED);
    // when
    service.start(p, "NT-1", null);
    // then
    verify(testPrep).start(eq(p), any());
    verify(testPrep, never()).resume(any(), any());
    verify(results, never()).save(any());
    verify(lessonRecords, never()).createGrading(any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 아직 시간이 남은 개인 배정 응시 when 다시 시작하면 then 정리하지 않고 이어서 푼다")
  void start_liveAttempt_resumes() {
    // given
    assignedExam("NT-1");
    when(testPrep.closeExpiredUnversioned(p, 60L)).thenReturn(null);
    // when
    service.start(p, "NT-1", null);
    // then
    verify(testPrep).resume(p, 60L);
    verify(testPrep, never()).start(any(), any());
  }

  @Test
  @DisplayName("given 답을 일부 저장하고 7543분 뒤 다시 연 응시 when 정리하면 then 마감 시각에 채점된 그대로 기록해 걸린 시간은 제한 시간 90분이다(7543분이 아님)")
  void closeExpired_gradedAtDeadline_recordsTimeLimitDuration() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(testPrep.closeExpiredUnversioned(p, 61L)).thenReturn(TestPrepService.CLOSED_GRADED);
    LocalDateTime started = LocalDateTime.now().minusMinutes(7543);
    TpAttempt attempt = new TpAttempt();
    attempt.setUserId(-7L); attempt.setExamId(11L); attempt.setStatus("SUBMITTED");
    attempt.setStartedAt(started); attempt.setSubmittedAt(started.plusMinutes(90)); // closeExpiredUnversioned가 마감 시각으로 채점
    when(attempts.findById(61L)).thenReturn(Optional.of(attempt));
    TpExam exam = mock(TpExam.class);
    when(exam.getExamCode()).thenReturn("NT-1");
    when(exam.getTitle()).thenReturn("기말 1회");
    when(exams.findById(11L)).thenReturn(Optional.of(exam));
    when(testPrep.review(p, 61L)).thenReturn(new ReviewView(61L, "t", "NAESIN", null, false, null, null, List.of(),
        List.of(item(1, true, "정답 ②"), item(2, false, "정답 ②")), null, 3, 6));
    when(results.findByAttemptId(61L)).thenReturn(Optional.empty());
    when(lessonRecords.createGrading(eq(1L), eq(7L), any(GradingForm.class), eq("APP"))).thenReturn(
        new GradingView(101L, 7L, null, "2026-12-11", null, null, 2, 1, List.of(), null, "GRADED", "APP", List.of()));
    when(results.save(any(StudentExamResult.class))).thenAnswer(i -> i.getArgument(0));
    // when
    String closed = service.closeExpiredAttempt(p, 61L);
    // then
    assertThat(closed).isEqualTo(TestPrepService.CLOSED_GRADED);
    ArgumentCaptor<StudentExamResult> saved = ArgumentCaptor.forClass(StudentExamResult.class);
    verify(results).save(saved.capture());
    assertThat(saved.getValue().getDurationSec()).isEqualTo(90 * 60);
    assertThat(saved.getValue().getDurationSec()).isNotEqualTo(7543 * 60);
    assertThat(saved.getValue().getCorrectCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("given 답 없이 시간이 끝난 응시 when 정리하면 then ABANDONED만 돌려주고 응시 기록·학생부 기록을 만들지 않는다")
  void closeExpired_abandoned_noRecord() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(testPrep.closeExpiredUnversioned(p, 62L)).thenReturn(TestPrepService.CLOSED_ABANDONED);
    // when
    String closed = service.closeExpiredAttempt(p, 62L);
    // then
    assertThat(closed).isEqualTo(TestPrepService.CLOSED_ABANDONED);
    verify(results, never()).save(any());
    verify(lessonRecords, never()).createGrading(any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 버전 배정(원장 배정 버전) 응시 when 정리를 부르면 then 손대지 않는다(기존 마감 시각 자동 채점 규칙 그대로)")
  void closeExpired_versionAssigned_untouched() {
    // given
    when(codes.activeSession(3L, 7L)).thenReturn(Optional.of(code));
    when(versioned.verifyAttemptBusiness(63L, p.userId(), 1L)).thenReturn(true);
    // when
    String closed = service.closeExpiredAttempt(p, 63L);
    // then
    assertThat(closed).isNull();
    verify(testPrep, never()).closeExpiredUnversioned(any(), any());
  }
}
