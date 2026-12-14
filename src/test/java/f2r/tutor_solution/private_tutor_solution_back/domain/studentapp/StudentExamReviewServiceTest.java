package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamItemCheck;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamViewer;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamAssignmentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamItemCheckRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamViewerRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighExamRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService.CheckBoard;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService.CheckForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamReviewService.StudentNote;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

/** 틀린 문항 함께 점검: 권한·저장·진행·무응답·학생 읽기(무DB). 학생 이름은 가명만. */
class StudentExamReviewServiceTest {

  private final StudentExamResultRepository results = mock(StudentExamResultRepository.class);
  private final StudentExamViewerRepository viewers = mock(StudentExamViewerRepository.class);
  private final StudentExamItemCheckRepository checks = mock(StudentExamItemCheckRepository.class);
  private final EasyStudentRepository students = mock(EasyStudentRepository.class);
  private final TpExamRepository exams = mock(TpExamRepository.class);
  private final TpAttemptRepository attempts = mock(TpAttemptRepository.class);
  private final TestPrepService testPrep = mock(TestPrepService.class);
  private final StudentExamAppService app = mock(StudentExamAppService.class);
  private final StudentExamAdminService admin = new StudentExamAdminService(mock(StudentExamAssignmentRepository.class),
      results, viewers, mock(StudentAppCodeService.class), students, exams, mock(TpQuestionRepository.class),
      mock(UserRepository.class), new ObjectMapper(), attempts, checks);
  private final PreHighExamRecordService preHigh = mock(PreHighExamRecordService.class);
  private final StudentExamReviewService service =
      new StudentExamReviewService(admin, app, results, checks, students, exams, testPrep, preHigh);

  /** 저장소처럼 동작하는 점검 목록(save → 이후 findBy…에서 보인다). */
  private final List<StudentExamItemCheck> saved = new ArrayList<>();

  private static AuthenticatedPrincipal who(long id, String role) {
    return new AuthenticatedPrincipal(id, "u" + id, role, null);
  }

  private static ReviewItem item(long qid, int no, String yours, Boolean correct) {
    return new ReviewItem(qid, "Reading", "TOEIC_P5", "prompt", null, null, List.of("a", "b", "c", "d"), yours, "B", correct,
        true, "해설", no, null, null);
  }

  private StudentExamResult result(long id, long businessId) {
    StudentExamResult r = StudentExamResult.builder().businessId(businessId).studentId(7L).attemptId(900L + id)
        .examCode("TP-TOEIC-1").examTitle("TOEIC 1회").attemptNo(1).startedAt(LocalDateTime.of(2026, 12, 1, 10, 0))
        .submittedAt(LocalDateTime.of(2026, 12, 1, 11, 0)).durationSec(3600).score(500).maxScore(990).totalCount(3)
        .correctCount(1).wrongItems("[]").createdAt(LocalDateTime.of(2026, 12, 1, 11, 0)).build();
    ReflectionTestUtils.setField(r, "resultId", id);
    when(results.findById(id)).thenReturn(Optional.of(r));
    return r;
  }

  @BeforeEach
  void setUp() {
    // 학원 1의 지정 강사(20), 학원 2의 지정 강사(30)
    when(viewers.findByBusinessIdAndUserId(1L, 20L)).thenReturn(Optional.of(new StudentExamViewer(1L, 20L, 1L, LocalDateTime.now())));
    when(viewers.findByBusinessIdAndUserId(2L, 30L)).thenReturn(Optional.of(new StudentExamViewer(2L, 30L, 1L, LocalDateTime.now())));
    when(viewers.findByBusinessIdAndUserId(1L, 30L)).thenReturn(Optional.empty());
    when(viewers.findByBusinessIdAndUserId(1L, 40L)).thenReturn(Optional.empty());
    // 응시: 1번 맞음, 5번 오답(②), 120번 무응답, 7번 녹음(정답 키 없음 → 채점 대상 아님)
    when(testPrep.reviewForStaff(anyLong())).thenReturn(new ReviewView(901L, "TOEIC 1회", "TOEIC", "2026-12-01T11:00:00", false,
        null, null, List.of(), List.of(item(11L, 1, "B", true), item(15L, 5, "A", false), item(120L, 120, null, false),
            new ReviewItem(17L, "Speaking", "REC", "p", null, null, List.of(), null, null, null, false, null, 7, null, null)),
        "", 500, 990));
    when(checks.findByResultId(anyLong())).thenAnswer(inv -> saved.stream()
        .filter(c -> c.getResultId().equals(inv.getArgument(0))).toList());
    when(checks.findByResultIdAndQuestionId(anyLong(), anyLong())).thenAnswer(inv -> saved.stream()
        .filter(c -> c.getResultId().equals(inv.getArgument(0)) && c.getQuestionId().equals(inv.getArgument(1))).findFirst());
    when(checks.save(any())).thenAnswer(inv -> {
      StudentExamItemCheck c = inv.getArgument(0);
      if (!saved.contains(c)) saved.add(c);
      return c;
    });
  }

  @Test
  @DisplayName("given 원장·지정 강사 when 점검판을 열면 then 통과하고 틀린 문항 2개(오답·무응답)만 나온다")
  void board_allowsOwnerAndDesignatedViewer() {
    // given
    result(1L, 1L);
    // when
    CheckBoard byOwner = service.board(who(1, "ADMIN"), 1L, 1L);
    CheckBoard byViewer = service.board(who(20, "TUTOR"), 1L, 1L);
    // then
    assertThat(byOwner.items()).extracting(StudentExamReviewService.ItemCheck::orderNo).containsExactly(5, 120);
    assertThat(byViewer.reviewTotal()).isEqualTo(2);
    assertThat(byViewer.unansweredCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("given 다른 학원 강사·지정 안 된 강사·학생 when 점검판·해설을 열면 then 거절, 다른 학원 기록 번호는 찾을 수 없다")
  void board_deniesOtherAcademyAndStudents() {
    // given
    result(1L, 1L);
    // when / then
    assertThatThrownBy(() -> service.board(who(30, "TUTOR"), 1L, 1L)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.board(who(40, "TUTOR"), 1L, 1L)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.review(who(50, "STUDENT"), 1L, 1L)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.review(who(-7, "STUDENT_APP"), 1L, 1L)).isInstanceOf(AccessDeniedException.class);
    // 학원 2의 강사가 자기 학원 번호로 학원 1의 기록을 요청
    assertThatThrownBy(() -> service.board(who(30, "TUTOR"), 2L, 1L))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("찾을 수 없습니다");
    verify(testPrep, never()).reviewForStaff(anyLong());
  }

  @Test
  @DisplayName("given 무응답 문항 when 점검판을 열면 then 이유가 무응답으로 미리 채워지고(저장 전), 답한 오답은 비어 있다")
  void board_prefillsBlankReason() {
    // given
    result(1L, 1L);
    // when
    CheckBoard b = service.board(who(1, "ADMIN"), 1L, 1L);
    // then
    var blank = b.items().stream().filter(i -> i.orderNo() == 120).findFirst().orElseThrow();
    var wrong = b.items().stream().filter(i -> i.orderNo() == 5).findFirst().orElseThrow();
    assertThat(blank.unanswered()).isTrue();
    assertThat(blank.reason()).isEqualTo("BLANK");
    assertThat(blank.reasonSaved()).isFalse();
    assertThat(wrong.unanswered()).isFalse();
    assertThat(wrong.reason()).isNull();
  }

  @Test
  @DisplayName("given 오답 문항 when 이유·메모를 저장하면 then 저장되고 진행은 0/2, 점검 완료하면 1/2")
  void save_reasonMemoAndProgress() {
    // given
    result(1L, 1L);
    // when
    CheckBoard afterNote = service.save(who(20, "TUTOR"), 1L, 1L, 15L, new CheckForm("concept", " 관계대명사 다시 ", null));
    CheckBoard afterDone = service.save(who(20, "TUTOR"), 1L, 1L, 15L, new CheckForm(null, null, true));
    // then
    var c = afterDone.items().stream().filter(i -> i.questionId() == 15L).findFirst().orElseThrow();
    assertThat(c.reason()).isEqualTo("CONCEPT");
    assertThat(c.reasonLabel()).isEqualTo("개념");
    assertThat(c.memo()).isEqualTo("관계대명사 다시");
    assertThat(afterNote.reviewDone()).isZero();
    assertThat(afterDone.reviewDone()).isEqualTo(1);
    assertThat(afterDone.reviewTotal()).isEqualTo(2);
    assertThat(afterDone.checkedAt()).isNull();
  }

  @Test
  @DisplayName("given 틀린 문항 2개 when 둘 다 점검 완료하면 then 응시 기록이 점검함이 된다")
  void save_allDoneChecksResult() {
    // given
    StudentExamResult r = result(1L, 1L);
    // when
    service.save(who(1, "ADMIN"), 1L, 1L, 15L, new CheckForm("MISTAKE", null, true));
    CheckBoard last = service.save(who(1, "ADMIN"), 1L, 1L, 120L, new CheckForm(null, null, true));
    // then
    assertThat(last.reviewDone()).isEqualTo(2);
    assertThat(r.getCheckedAt()).isNotNull();
    assertThat(r.getCheckedBy()).isEqualTo(1L);
    // 무응답 문항은 처음 저장할 때 이유가 무응답으로 남는다
    assertThat(saved.stream().filter(x -> x.getQuestionId() == 120L).findFirst().orElseThrow().getReason()).isEqualTo("BLANK");
  }

  @Test
  @DisplayName("given 맞은 문항·없는 이유·긴 메모 when 저장하면 then 거절하고 아무것도 남기지 않는다")
  void save_rejectsInvalidInput() {
    // given
    result(1L, 1L);
    // when / then
    assertThatThrownBy(() -> service.save(who(1, "ADMIN"), 1L, 1L, 11L, new CheckForm("MISTAKE", null, null)))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("틀린 문항");
    assertThatThrownBy(() -> service.save(who(1, "ADMIN"), 1L, 1L, 15L, new CheckForm("LAZY", null, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.save(who(1, "ADMIN"), 1L, 1L, 15L, new CheckForm(null, "가".repeat(301), null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(saved).isEmpty();
  }

  @Test
  @DisplayName("given 학생 앱 when 내 응시의 점검을 보면 then 강사가 남긴 것만, 남의 응시면 빈 목록")
  void studentNotes_onlyOwnAttempt() {
    // given
    AuthenticatedPrincipal kid = who(-7, "STUDENT_APP");
    StudentExamResult mine = result(1L, 1L);
    StudentExamItemCheck c = new StudentExamItemCheck(1L, 15L, 5, 20L, LocalDateTime.now());
    c.note("CONCEPT", "다시 보기", 20L, LocalDateTime.now());
    saved.add(c);
    saved.add(new StudentExamItemCheck(1L, 120L, 120, 20L, LocalDateTime.now())); // 아무것도 안 남긴 줄
    when(app.ownResult(kid, 901L)).thenReturn(Optional.of(mine));
    when(app.ownResult(kid, 999L)).thenReturn(Optional.empty());
    // when
    List<StudentNote> own = service.studentNotes(kid, 901L);
    List<StudentNote> other = service.studentNotes(kid, 999L);
    // then
    assertThat(own).hasSize(1);
    assertThat(own.get(0).reasonLabel()).isEqualTo("개념");
    assertThat(own.get(0).memo()).isEqualTo("다시 보기");
    assertThat(own.get(0).orderNo()).isEqualTo(5);
    assertThat(other).isEmpty();
  }

  /* ---------------- 예비고1 모의고사 기록(2026-12-12) ---------------- */

  /** 예비고1 기록: TestPrep 응시 없이 답안지(attemptKey). 1번 맞음, 2번 오답, 3번 무응답. */
  private StudentExamResult preHighResult(long id, long businessId) {
    StudentExamResult r = StudentExamResult.builder().businessId(businessId).studentId(7L).attemptKey("k-" + id)
        .examCode("prehigh:p6:r1").examTitle("예비고1 영어 6부 · 고2 실전 독해 1회").attemptNo(1)
        .startedAt(LocalDateTime.of(2026, 12, 12, 10, 0)).submittedAt(LocalDateTime.of(2026, 12, 12, 10, 50)).durationSec(3000)
        .score(1).maxScore(3).totalCount(3).correctCount(1).wrongItems("[]").answerSheet("[]")
        .createdAt(LocalDateTime.of(2026, 12, 12, 10, 50)).build();
    ReflectionTestUtils.setField(r, "resultId", id);
    when(results.findById(id)).thenReturn(Optional.of(r));
    ReviewView rv = new ReviewView(null, r.getExamTitle(), "NAESIN", "2026-12-12T10:50:00", false, null, null, List.of(),
        List.of(item(1L, 1, "C", true), item(2L, 2, "A", false), item(3L, 3, null, false)), "", 1, 3);
    when(preHigh.review(org.mockito.ArgumentMatchers.eq(r), org.mockito.ArgumentMatchers.anyBoolean())).thenReturn(rv);
    return r;
  }

  @Test
  @DisplayName("given 예비고1 기록 when 원장이 해설·점검판을 열면 then 답안지로 만든 해설을 쓰고 TestPrep 응시는 찾지 않는다")
  void preHigh_reviewAndBoard_useAnswerSheet() {
    // given
    StudentExamResult r = preHighResult(5L, 1L);
    // when
    ReviewView rv = service.review(who(1, "ADMIN"), 1L, 5L);
    CheckBoard board = service.board(who(20, "TUTOR"), 1L, 5L);
    // then
    assertThat(rv.items()).hasSize(3);
    assertThat(board.kind()).isEqualTo("NAESIN");
    assertThat(board.items()).extracting(StudentExamReviewService.ItemCheck::orderNo).containsExactly(2, 3);
    assertThat(board.unansweredCount()).isEqualTo(1);
    verify(preHigh).review(r, true);
    verify(testPrep, never()).reviewForStaff(any());
    verify(exams, never()).findByExamCode(any());
  }

  @Test
  @DisplayName("given 예비고1 기록 when 지정 강사가 두 틀린 문항을 점검 완료하면 then 문항 점검이 저장되고 기록이 점검함이 된다")
  void preHigh_save_marksChecked() {
    // given
    StudentExamResult r = preHighResult(5L, 1L);
    // when
    service.save(who(20, "TUTOR"), 1L, 5L, 2L, new CheckForm("MISTAKE", "보기 다시", true));
    CheckBoard board = service.save(who(20, "TUTOR"), 1L, 5L, 3L, new CheckForm(null, null, true));
    // then
    assertThat(board.reviewDone()).isEqualTo(2);
    assertThat(saved).extracting(StudentExamItemCheck::getOrderNo).containsExactly(2, 3);
    assertThat(saved.get(1).getReason()).isEqualTo("BLANK");
    assertThat(r.getCheckedAt()).isNotNull();
    assertThatThrownBy(() -> service.save(who(20, "TUTOR"), 1L, 5L, 1L, new CheckForm("MISTAKE", null, null)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 예비고1 기록 when 다른 학원 강사가 열면 then 막고, 학생은 자기 기록의 점검만 읽는다")
  void preHigh_authAndStudentNotes() {
    // given
    StudentExamResult r = preHighResult(5L, 1L);
    AuthenticatedPrincipal kid = who(11, "STUDENT");
    when(preHigh.myResult(kid, 5L)).thenReturn(r);
    StudentExamItemCheck c = new StudentExamItemCheck(5L, 2L, 2, 20L, LocalDateTime.now());
    c.note("CONCEPT", "다시 보기", 20L, LocalDateTime.now());
    saved.add(c);
    // when / then
    assertThatThrownBy(() -> service.board(who(30, "TUTOR"), 1L, 5L)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.review(who(30, "TUTOR"), 2L, 5L)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.review(who(40, "STUDENT"), 1L, 5L)).isInstanceOf(AccessDeniedException.class);
    List<StudentNote> notes = service.preHighNotes(kid, 5L);
    assertThat(notes).singleElement().satisfies(n -> {
      assertThat(n.reasonLabel()).isEqualTo("개념");
      assertThat(n.orderNo()).isEqualTo(2);
    });
  }
}
