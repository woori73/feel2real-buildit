package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamAssignment;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamItemCheck;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamViewer;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamAssignmentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamItemCheckRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamViewerRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService.CodeStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 재원생 앱 관리(원장 쪽): 시험 배정, 응시 기록 목록·점검, 응시 기록을 볼 사람 지정.
 * <ul>
 *   <li>배정·코드·볼 사람 지정은 원장(ADMIN)만 한다(컨트롤러가 /api/admin/** 아래에 있음).</li>
 *   <li>'새 응시 기록'은 원장과 원장이 지정한 사람만 본다({@link #requireViewer}).</li>
 *   <li>응시 기록은 지우지 않는다. 학생이 그만두어도 남는다.</li>
 * </ul>
 */
@Service
@Transactional
public class StudentExamAdminService {

  private static final TypeReference<List<WrongItem>> WRONG = new TypeReference<>() {};

  private final StudentExamAssignmentRepository assignments;
  private final StudentExamResultRepository results;
  private final StudentExamViewerRepository viewers;
  private final StudentAppCodeService codes;
  private final EasyStudentRepository students;
  private final TpExamRepository exams;
  private final TpQuestionRepository questions;
  private final UserRepository users;
  private final ObjectMapper objectMapper;
  private final TpAttemptRepository attempts;
  private final StudentExamItemCheckRepository itemChecks;
  /** 예비고1 모의고사 1~7부 배정(2026-12-12). 없으면(단위 테스트) 1~7부는 배정 목록에 나오지 않는다. */
  private final PreHighAppExams preHigh;
  /** 학원이 만든 예상문제 배정(2026-12-24). 배정 목록에는 나오지 않고 코디 대화에서 packId로만 고른다. */
  @Autowired(required = false)
  private StudyPackAppExams studyPacks;

  public StudentExamAdminService(StudentExamAssignmentRepository assignments, StudentExamResultRepository results,
      StudentExamViewerRepository viewers, StudentAppCodeService codes, EasyStudentRepository students,
      TpExamRepository exams, TpQuestionRepository questions, UserRepository users, ObjectMapper objectMapper,
      TpAttemptRepository attempts, StudentExamItemCheckRepository itemChecks) {
    this(assignments, results, viewers, codes, students, exams, questions, users, objectMapper, attempts, itemChecks, null);
  }

  @Autowired
  public StudentExamAdminService(StudentExamAssignmentRepository assignments, StudentExamResultRepository results,
      StudentExamViewerRepository viewers, StudentAppCodeService codes, EasyStudentRepository students,
      TpExamRepository exams, TpQuestionRepository questions, UserRepository users, ObjectMapper objectMapper,
      TpAttemptRepository attempts, StudentExamItemCheckRepository itemChecks, PreHighAppExams preHigh) {
    this.assignments = assignments;
    this.results = results;
    this.viewers = viewers;
    this.codes = codes;
    this.students = students;
    this.exams = exams;
    this.questions = questions;
    this.users = users;
    this.objectMapper = objectMapper;
    this.attempts = attempts;
    this.itemChecks = itemChecks;
    this.preHigh = preHigh;
  }

  /**
   * 배정할 수 있는 시험 종류와 화면 이름(2026-11-24: 내신만 → 공개된 디지털 회차 전부).
   * PRACTICE·VOCAB은 사이트에서 iBT·어휘로 부른다. 재원생 앱 코드 로그인은 이미 모든 세트를 풀 수 있다(NaesinAccessService).
   */
  public static final Map<String, String> KIND_LABELS = Map.of(
      TestPrepService.KIND_NAESIN, "내신", TestPrepService.KIND_TOEIC, "TOEIC", "PRACTICE", "iBT", "VOCAB", "어휘",
      TestPrepService.KIND_SAT, "SAT", TestPrepService.KIND_AP, "AP", TestPrepService.KIND_STUDYPACK, "학원 예상문제");
  /** 예비고1 모의고사 묶음 이름 앞머리(원장 배정 목록). */
  public static final String PREHIGH_LABEL = "예비고1 모의고사";
  /** 배정 목록에 보일 순서. */
  public static final List<String> ASSIGNABLE_KINDS =
      List.of(TestPrepService.KIND_NAESIN, TestPrepService.KIND_TOEIC, "PRACTICE", "VOCAB", TestPrepService.KIND_SAT, TestPrepService.KIND_AP);

  public record ExamOption(String examCode, String title, long questionCount, String kind, String kindLabel) {}

  public record AssignedExam(String examCode, String title, String assignedAt) {}

  public record StudentRow(Long studentId, String name, String school, Integer grade, CodeStatus code, int assignedCount) {}

  public record StudentPanel(Long studentId, String name, String status, CodeStatus code, List<AssignedExam> assignments,
      List<ResultView> results) {}

  /**
   * 응시 기록 한 줄. 2026-12-11: 틀린 문항 함께 점검 진행(reviewDone/reviewTotal), 무응답 수(unansweredCount),
   * 시간 초과(timedOut: 마감+유예 뒤 제출)·제한 시간(timeLimitSec)을 더했다. durationSec은 저장된 값 그대로다.
   */
  public record ResultView(Long resultId, Long studentId, String studentName, String examCode, String examTitle,
      int attemptNo, String submittedAt, int durationSec, Integer score, Integer maxScore, int totalCount, int correctCount,
      List<WrongItem> wrongItems, String checkedAt, Long gradingId, int unansweredCount, boolean timedOut,
      Integer timeLimitSec, int reviewDone, int reviewTotal) {}

  public record ViewerView(Long userId, String loginId, String name, String role, String grantedAt) {}

  /* ---------------- 원장: 학생·코드·배정 ---------------- */

  @Transactional(readOnly = true)
  public List<StudentRow> students(Long businessId) {
    return students.findAllByStatus(EasyStudentStatus.ENROLLED).stream()
        .sorted((a, b) -> String.valueOf(a.getName()).compareTo(String.valueOf(b.getName())))
        .map(s -> new StudentRow(s.getStudentId(), s.getName(), s.getSchool(), s.getGrade() == null ? null : s.getGrade().intValue(),
            codes.status(businessId, s.getStudentId()),
            assignments.findByBusinessIdAndStudentIdAndRemovedAtIsNullOrderByAssignedAtDesc(businessId, s.getStudentId()).size()))
        .toList();
  }

  @Transactional(readOnly = true)
  public StudentPanel panel(Long businessId, Long studentId) {
    EasyStudent s = student(studentId);
    Map<String, TpExam> byCode = examMap();
    List<AssignedExam> list = assignments.findByBusinessIdAndStudentIdAndRemovedAtIsNullOrderByAssignedAtDesc(businessId, studentId)
        .stream().map(a -> new AssignedExam(a.getExamCode(), titleOf(byCode, a.getExamCode()), str(a.getAssignedAt()))).toList();
    List<ResultView> done = results.findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(businessId, studentId).stream()
        .map(r -> view(r, s.getName())).toList();
    return new StudentPanel(s.getStudentId(), s.getName(), s.getStatus().name(), codes.status(businessId, studentId), list, done);
  }

  /**
   * 배정할 수 있는 시험: 공개된 디지털 회차 전부(내신·TOEIC·iBT·어휘·SAT 순, 종류 안에서는 올라온 순서),
   * 그 뒤에 예비고1 모의고사 1~7부 회차(부마다 한 묶음, 2026-12-12).
   */
  @Transactional(readOnly = true)
  public List<ExamOption> exams() {
    List<ExamOption> list = new ArrayList<>(assignableExams().stream()
        .map(e -> new ExamOption(e.getExamCode(), e.getTitle(), questions.countByExamId(e.getExamId()), e.getKind(),
            KIND_LABELS.get(e.getKind())))
        .toList());
    if (preHigh != null) {
      preHigh.options().forEach(o -> list.add(new ExamOption(o.examCode(), o.title(), o.questionCount(),
          PreHighAppExams.KIND, PREHIGH_LABEL + " " + o.group())));
    }
    return list;
  }

  /** 예비고1 회차 정보(시험을 만들지 않고 목록에서만 찾는다). 코디 대화 배정 초안에서 쓴다. */
  @Transactional(readOnly = true)
  public Optional<ExamOption> preHighOption(String examCode) {
    if (preHigh == null || !PreHighAppExams.isPreHigh(examCode)) return Optional.empty();
    return preHigh.options().stream().filter(o -> o.examCode().equals(examCode)).findFirst()
        .map(o -> new ExamOption(o.examCode(), o.title(), o.questionCount(), PreHighAppExams.KIND, PREHIGH_LABEL + " " + o.group()));
  }

  public StudentPanel assign(Long businessId, Long studentId, String examCode, Long by) {
    EasyStudent s = student(studentId);
    if (s.getStatus() != EasyStudentStatus.ENROLLED) throw new IllegalArgumentException("재원 중인 학생에게만 시험을 배정합니다.");
    put(businessId, studentId, assignable(businessId, examCode), by, LocalDateTime.now());
    return panel(businessId, studentId);
  }

  /**
   * 여러 학생에게 같은 회차를 배정한다(반·학생 묶음 배정의 TestPrep 세트, 코디 f2r_exam_assign 확정). 이미 배정된 학생은 그대로 두고,
   * 뺐던 배정은 다시 연다. 대상 확인(사업체에 연결된 재원생)은 호출한 쪽(ExamAssignments)이 이미 했다. 새로 들어간 수를 돌려준다.
   */
  public int assignAll(Long businessId, List<Long> studentIds, String examCode, Long by) {
    TpExam exam = assignable(businessId, examCode);
    LocalDateTime now = LocalDateTime.now();
    int added = 0;
    for (Long id : studentIds) if (put(businessId, id, exam, by, now)) added++;
    return added;
  }

  private TpExam assignable(Long businessId, String examCode) {
    // 학원이 만든 예상문제는 이 사업체와 연결된 학원의 자료일 때만 배정한다.
    if (StudyPackAppExams.isPack(examCode)) {
      return Optional.ofNullable(studyPacks).flatMap(s -> s.ensure(businessId, examCode, null))
          .orElseThrow(() -> new IllegalArgumentException("이 학원에서 배정할 수 있는 자료가 아닙니다."));
    }
    // 예비고1 모의고사 회차는 처음 배정할 때 그 회차만 시험으로 만든다(PreHighAppExams).
    Optional<TpExam> found = preHigh != null && PreHighAppExams.isPreHigh(examCode) ? preHigh.ensure(examCode)
        : exams.findByExamCodeAndStatus(examCode, "PUBLISHED").filter(e -> ASSIGNABLE_KINDS.contains(e.getKind()));
    return found.orElseThrow(() -> new IllegalArgumentException("배정할 수 있는 시험이 아닙니다."));
  }

  /** 한 학생 배정(없으면 만들고, 뺐던 것은 다시 연다). 새로 열렸으면 true. */
  private boolean put(Long businessId, Long studentId, TpExam exam, Long by, LocalDateTime now) {
    EasyStudent s = student(studentId);
    if (s.getStatus() != EasyStudentStatus.ENROLLED) throw new IllegalArgumentException("재원 중인 학생에게만 시험을 배정합니다.");
    var existing = assignments.findByBusinessIdAndStudentIdAndExamCode(businessId, studentId, exam.getExamCode());
    if (existing.isPresent()) {
      if (existing.get().isActive()) return false;
      existing.get().restore(by, now);
      return true;
    }
    assignments.save(new StudentExamAssignment(businessId, studentId, exam.getExamCode(), by, now));
    return true;
  }

  /** 배정을 뺀다. 이미 본 응시 기록은 그대로 남는다. */
  public StudentPanel unassign(Long businessId, Long studentId, String examCode) {
    assignments.findByBusinessIdAndStudentIdAndExamCode(businessId, studentId, examCode)
        .ifPresent(a -> a.remove(LocalDateTime.now()));
    return panel(businessId, studentId);
  }

  /* ---------------- 원장·지정한 사람: 응시 기록 ---------------- */

  /** 원장(ADMIN)이거나, 원장이 이 사업체에 지정한 사람이어야 한다. */
  @Transactional(readOnly = true)
  public void requireViewer(AuthenticatedPrincipal p, Long businessId) {
    if (!canView(p, businessId)) throw new AccessDeniedException("원장님이 지정한 사람만 응시 기록을 볼 수 있습니다.");
  }

  @Transactional(readOnly = true)
  public boolean canView(AuthenticatedPrincipal p, Long businessId) {
    if (p == null || p.userId() == null || businessId == null) return false;
    if ("ADMIN".equals(p.role())) return true;
    return viewers.findByBusinessIdAndUserId(businessId, p.userId()).filter(StudentExamViewer::isActive).isPresent();
  }

  /** 지정받은 사업체 목록(원장이 아닌 사람이 응시 기록 화면을 열 때). */
  @Transactional(readOnly = true)
  public List<Long> viewerBusinesses(AuthenticatedPrincipal p) {
    if (p == null || p.userId() == null) return List.of();
    return viewers.findByUserIdAndRevokedAtIsNull(p.userId()).stream().map(StudentExamViewer::getBusinessId).toList();
  }

  @Transactional(readOnly = true)
  public List<ResultView> results(Long businessId, boolean onlyNew) {
    List<StudentExamResult> list = onlyNew ? results.findByBusinessIdAndCheckedAtIsNullOrderBySubmittedAtDesc(businessId)
        : results.findTop200ByBusinessIdOrderBySubmittedAtDesc(businessId);
    Map<Long, String> names = students.findAllById(list.stream().map(StudentExamResult::getStudentId).distinct().toList())
        .stream().collect(Collectors.toMap(EasyStudent::getStudentId, s -> String.valueOf(s.getName())));
    // 예비고1 기록은 TestPrep 응시가 없다(attemptId null).
    Map<Long, TpAttempt> byAttempt = attempts.findAllById(list.stream().map(StudentExamResult::getAttemptId)
            .filter(java.util.Objects::nonNull).toList())
        .stream().collect(Collectors.toMap(TpAttempt::getAttemptId, Function.identity(), (a, b) -> a));
    Map<Long, Long> done = itemChecks.findByResultIdIn(list.stream().map(StudentExamResult::getResultId).toList()).stream()
        .filter(StudentExamItemCheck::isDone).collect(Collectors.groupingBy(StudentExamItemCheck::getResultId, Collectors.counting()));
    return list.stream().map(r -> view(r, names.getOrDefault(r.getStudentId(), ""), byAttempt.get(r.getAttemptId()),
        done.getOrDefault(r.getResultId(), 0L).intValue())).toList();
  }

  @Transactional(readOnly = true)
  public long newCount(Long businessId) {
    return results.countByBusinessIdAndCheckedAtIsNull(businessId);
  }

  /** 점검 표시: '새 응시 기록'에서 빠진다. 기록 내용은 바꾸지 않는다. */
  public ResultView check(Long businessId, Long resultId, Long by) {
    StudentExamResult r = results.findById(resultId).filter(x -> x.getBusinessId().equals(businessId))
        .orElseThrow(() -> new IllegalArgumentException("응시 기록을 찾을 수 없습니다."));
    r.check(by, LocalDateTime.now());
    return view(r, students.findById(r.getStudentId()).map(EasyStudent::getName).orElse(""));
  }

  /* ---------------- 원장: 볼 사람 지정 ---------------- */

  @Transactional(readOnly = true)
  public List<ViewerView> viewers(Long businessId) {
    return viewers.findByBusinessIdAndRevokedAtIsNullOrderByGrantedAtAsc(businessId).stream()
        .map(v -> users.findById(v.getUserId()).map(u -> viewerView(u, v)).orElse(null))
        .filter(v -> v != null).toList();
  }

  public List<ViewerView> addViewer(Long businessId, String loginId, Long by) {
    User u = users.findByLoginId(loginId == null ? "" : loginId.strip())
        .orElseThrow(() -> new IllegalArgumentException("그 아이디의 회원을 찾을 수 없습니다."));
    if (!"ADMIN".equals(u.getRole().name()) && !"TUTOR".equals(u.getRole().name())) {
      throw new IllegalArgumentException("강사(TUTOR) 계정만 지정할 수 있습니다.");
    }
    LocalDateTime now = LocalDateTime.now();
    viewers.findByBusinessIdAndUserId(businessId, u.getUserId())
        .ifPresentOrElse(v -> { if (!v.isActive()) v.restore(by, now); },
            () -> viewers.save(new StudentExamViewer(businessId, u.getUserId(), by, now)));
    return viewers(businessId);
  }

  public List<ViewerView> removeViewer(Long businessId, Long userId) {
    viewers.findByBusinessIdAndUserId(businessId, userId).ifPresent(v -> v.revoke(LocalDateTime.now()));
    return viewers(businessId);
  }

  /* ---------------- 내부 ---------------- */

  private ViewerView viewerView(User u, StudentExamViewer v) {
    return new ViewerView(u.getUserId(), u.getLoginId(), u.getName(), u.getRole().name(), str(v.getGrantedAt()));
  }

  public ResultView view(StudentExamResult r, String name) {
    int done = (int) itemChecks.findByResultId(r.getResultId()).stream().filter(StudentExamItemCheck::isDone).count();
    return view(r, name, r.getAttemptId() == null ? null : attempts.findById(r.getAttemptId()).orElse(null), done);
  }

  public ResultView view(StudentExamResult r, String name, TpAttempt attempt, int done) {
    List<WrongItem> wrong = wrongItems(r);
    LocalDateTime deadline = attempt == null ? null : attempt.getDeadlineAt();
    Integer limit = deadline == null || r.getStartedAt() == null ? null
        : (int) Math.max(0, Duration.between(r.getStartedAt(), deadline).getSeconds());
    return new ResultView(r.getResultId(), r.getStudentId(), name, r.getExamCode(), r.getExamTitle(), r.getAttemptNo(),
        str(r.getSubmittedAt()), r.getDurationSec(), r.getScore(), r.getMaxScore(), r.getTotalCount(), r.getCorrectCount(),
        wrong, str(r.getCheckedAt()), r.getGradingId(), (int) wrong.stream().filter(StudentExamAdminService::unanswered).count(),
        StudentExamTimeouts.late(deadline, r.getSubmittedAt()), limit, Math.min(done, wrong.size()), wrong.size());
  }

  /** 저장된 틀린 문항 목록(JSON). 읽지 못하면 빈 목록. */
  public List<WrongItem> wrongItems(StudentExamResult r) {
    try {
      return r.getWrongItems() == null ? List.of() : objectMapper.readValue(r.getWrongItems(), WRONG);
    } catch (Exception e) {
      return List.of();
    }
  }

  /**
   * 답을 고르지 않은 문항(무응답). 응시 기록을 남길 때 틀린 문항 이유를 「내 답 없음 · 정답 ③」으로 쓴다
   * (StudentExamAppService.wrongItem·circ). 답한 오답은 「내 답 ② · 정답 ③」.
   */
  public static boolean unanswered(WrongItem w) {
    return w != null && w.reason() != null && w.reason().startsWith("내 답 없음");
  }

  private List<TpExam> assignableExams() {
    return ASSIGNABLE_KINDS.stream().flatMap(k -> exams.findByKindAndStatusOrderByExamIdAsc(k, "PUBLISHED").stream()).toList();
  }

  private Map<String, TpExam> examMap() {
    return Stream.concat(assignableExams().stream(), Stream.of(PreHighAppExams.KIND, StudyPackAppExams.KIND)
            .flatMap(k -> exams.findByKindAndStatusOrderByExamIdAsc(k, "PUBLISHED").stream()))
        .collect(Collectors.toMap(TpExam::getExamCode, Function.identity(), (a, b) -> a));
  }

  private static String titleOf(Map<String, TpExam> byCode, String code) {
    TpExam e = byCode.get(code);
    return e == null ? code + "(내려간 시험)" : e.getTitle();
  }

  private EasyStudent student(Long studentId) {
    return students.findById(studentId).orElseThrow(() -> new IllegalArgumentException("학생을 찾을 수 없습니다."));
  }

  /** 서버 기본 시간대(운영 UTC)로 기록한 시각 → 화면용 한국 시간 글자(2026-12-13, 「9시간 늦게 보임」). */
  private static String str(LocalDateTime t) {
    return t == null ? null : KstTime.toKst(t).withNano(0).toString();
  }
}
