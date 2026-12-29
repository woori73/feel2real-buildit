package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamAssignment;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamAssignmentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AttemptSummary;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AttemptView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SaveAnswerRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.Scorecard;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.StartAttemptRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SubmitRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments;
import org.springframework.transaction.annotation.Isolation;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 재원생 앱(/naesintest/app)의 학생 쪽 기능.
 * <ul>
 *   <li>첫 화면: 원장이 배정한 시험과 내 응시 기록만 보인다(다른 학생 결과는 볼 수 없음).</li>
 *   <li>응시·답 저장·채점·해설은 기존 {@link TestPrepService}를 그대로 쓴다. 배정된 시험만 시작할 수 있다.</li>
 *   <li>제출하면 응시 기록(회차·응시 일시·점수·문항별 정오·오답·걸린 시간·몇 번째 응시)을 남기고,
 *       학생부 채점 기록(source=APP)에도 한 줄 넣는다. 원장은 '새 응시 기록'에서 점검한다.</li>
 * </ul>
 */
@Service
@Transactional
public class StudentExamAppService {

  public static final String SOURCE = "APP";
  static final String SUBJECT = "디지털 모의고사";
  private static final String[] CIRC = {"①", "②", "③", "④", "⑤"};
  private static final Pattern POINT = Pattern.compile("^어법 포인트\\s*:\\s*(.+)$", Pattern.MULTILINE);
  // 해설 첫 줄 "정답 ② · 발음부호 (3점)" → "발음부호"
  private static final Pattern HEAD = Pattern.compile("^정답[^·\\n]*·\\s*([^\\n]+?)\\s*(?:\\(\\d+점\\))?\\s*$", Pattern.MULTILINE);

  private final StudentAppCodeService codes;
  private final StudentExamAssignmentRepository assignments;
  private final StudentExamResultRepository results;
  private final TestPrepService testPrep;
  private final TpExamRepository exams;
  private final TpQuestionRepository questions;
  private final TpAttemptRepository attempts;
  private final EasyLessonRecordService lessonRecords;
  private final EasyStudentRepository students;
  private final ObjectMapper objectMapper;

  private final ExamAssignments versioned;
  private final OpenExamPoints prices;

  public StudentExamAppService(StudentAppCodeService codes, StudentExamAssignmentRepository assignments,
      StudentExamResultRepository results, TestPrepService testPrep, TpExamRepository exams, TpQuestionRepository questions,
      TpAttemptRepository attempts, EasyLessonRecordService lessonRecords, EasyStudentRepository students,
      ObjectMapper objectMapper, ExamAssignments versioned, OpenExamPoints prices) {
    this.codes = codes;
    this.assignments = assignments;
    this.results = results;
    this.testPrep = testPrep;
    this.exams = exams;
    this.questions = questions;
    this.attempts = attempts;
    this.lessonRecords = lessonRecords;
    this.students = students;
    this.objectMapper = objectMapper;
    this.versioned = versioned;
    this.prices = prices;
  }

  /** closesAt: 마감(한국 시간). answered: 풀던 시험에서 답한 문항 수, nextNo: 첫 빈칸 번호(둘 다 모르면 null).
   * kind: 시험 종류(NAESIN·TOEIC·PRACTICE·VOCAB·SAT). 앱이 종류에 맞는 시험·해설 화면을 고르는 데 쓴다. */
  public record AppExam(String examCode, String title, long questionCount, long attempts, Integer lastScore, Integer lastMax,
      String lastSubmittedAt, Long inProgressAttemptId, String kind, Long assignmentId, boolean available,
      String closesAt, Integer answered, Integer nextNo) {
    public AppExam(String examCode, String title, long questionCount, long attempts, Integer lastScore, Integer lastMax,
        String lastSubmittedAt, Long inProgressAttemptId, String kind) {
      this(examCode, title, questionCount, attempts, lastScore, lastMax, lastSubmittedAt, inProgressAttemptId, kind, null, true, null, null, null);
    }
  }

  public record AppResult(Long attemptId, String examCode, String examTitle, int attemptNo, String submittedAt,
      int durationSec, Integer score, Integer maxScore, int totalCount, int correctCount, String kind) {}

  public record AppMe(String studentName, List<AppExam> exams, List<AppResult> results) {}

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public AppMe me(AuthenticatedPrincipal p) {
    StudentAppCode code = session(p);
    // 예비고1 모의고사 기록(attemptId 없음)은 회원 화면(/naesintest/pre-high)에서 본다. 앱 목록에는 넣지 않는다.
    List<StudentExamResult> mine = results.findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(code.getBusinessId(), code.getStudentId())
        .stream().filter(r -> !r.isPreHigh()).toList();
    List<AttemptSummary> history = testPrep.history(p);
    List<AppExam> list = new ArrayList<>();
    for (StudentExamAssignment a : assignments.findByBusinessIdAndStudentIdAndRemovedAtIsNullOrderByAssignedAtDesc(
        code.getBusinessId(), code.getStudentId())) {
      Optional<TpExam> exam = exams.findByExamCodeAndStatus(a.getExamCode(), "PUBLISHED");
      if (exam.isEmpty()) continue; // 내려간 시험은 보이지 않는다
      List<StudentExamResult> done = mine.stream().filter(r -> r.getExamCode().equals(a.getExamCode())).toList();
      StudentExamResult last = done.isEmpty() ? null : done.get(0);
      Long inProgress = history.stream().filter(h -> a.getExamCode().equals(h.examCode()) && "IN_PROGRESS".equals(h.status()))
          .map(AttemptSummary::attemptId).findFirst().orElse(null);
      list.add(new AppExam(a.getExamCode(), exam.get().getTitle(), questions.countByExamId(exam.get().getExamId()), done.size(),
          last == null ? null : last.getScore(), last == null ? null : last.getMaxScore(),
          last == null ? null : str(KstTime.toKst(last.getSubmittedAt())), inProgress, exam.get().getKind(), null, true, null,
          inProgress == null ? null : testPrep.answeredQuestions(inProgress).size(), null));
    }
    var pinned = versioned.forStudent(code.getBusinessId(), code.getStudentId());
    for (var a : pinned) {
      boolean done = "SUBMITTED".equals(a.status());
      list.add(new AppExam(a.examCode(), a.title(), a.questionCount(), done ? 1 : 0, a.score(), a.maxScore(),
          str(a.submittedAt()), "IN_PROGRESS".equals(a.status()) ? a.attemptId() : null, TestPrepService.KIND_NAESIN,
          a.assignmentId(), a.available() && !done, str(a.closesAt()), a.answered(), a.nextNo()));
    }
    String name = students.findById(code.getStudentId()).map(s -> s.getName()).orElse("");
    Map<String, String> kinds = new HashMap<>();
    for (StudentExamResult r : mine) {
      kinds.computeIfAbsent(r.getExamCode(), c -> exams.findByExamCode(c).map(TpExam::getKind).orElse(TestPrepService.KIND_NAESIN));
    }
    List<AppResult> appResults = new ArrayList<>(mine.stream().map(r -> view(r, kinds.get(r.getExamCode()))).toList());
    if (!pinned.isEmpty()) {
      var pinnedIds = pinned.stream().map(ExamAssignments.StudentAssignment::assignmentId)
          .collect(java.util.stream.Collectors.toSet());
      testPrep.history(p, a -> pinnedIds.contains(a.getAssignmentId()) && "SUBMITTED".equals(a.getStatus()))
          .forEach(a -> appResults.add(new AppResult(a.attemptId(), a.examCode(), a.examTitle(), 1, a.submittedAt(),
              (int) Math.max(0, Duration.between(parseDate(a.startedAt()), parseDate(a.submittedAt())).getSeconds()),
              a.totalScaled(), a.totalMax(), a.questionCount(), a.correctCount(), a.kind())));
      appResults.sort(java.util.Comparator.comparing(r -> parseDate(r.submittedAt()), java.util.Comparator.reverseOrder()));
    }
    return new AppMe(name, list, appResults);
  }

  /** 토플·SAT·토익처럼 배정 없이 학생이 골라 푸는 시험 종류(원장 지시 2026-12-27). */
  static final List<String> OPEN_KINDS = List.of("PRACTICE", TestPrepService.KIND_SAT, TestPrepService.KIND_AP, TestPrepService.KIND_TOEIC);

  /** state: NEW · IN_PROGRESS(이어 풀기) · DONE. band는 토플 예상 밴드, score는 SAT·토익 추정 점수. attemptId는 이어 풀거나 결과를 볼 응시. correct는 마지막 응시에서 맞힌 개수. price는 새로 시작할 때 드는 포인트(무료이거나 산 세트면 0). */
  public record OpenExam(String examCode, String kind, String title, String subtitle, long questionCount, Integer timeLimitSec,
      String state, Long attemptId, Double band, Integer score, String submittedAt, int price, Integer correct) {}

  /** 학생이 골라 풀 수 있는 토플·SAT·토익 세트와 내 마지막 결과. */
  @Transactional(readOnly = true)
  public List<OpenExam> openExams(AuthenticatedPrincipal p) {
    StudentAppCode code = session(p);
    var payer = prices.payer(code.getBusinessId(), code.getStudentId());
    List<AttemptSummary> history = testPrep.history(p); // 최신순
    List<OpenExam> out = new ArrayList<>();
    for (String kind : OPEN_KINDS) {
      for (var e : testPrep.listExams(kind)) {
        List<AttemptSummary> mine = history.stream().filter(h -> e.examCode().equals(h.examCode())).toList();
        AttemptSummary last = mine.stream().filter(h -> "IN_PROGRESS".equals(h.status())).findFirst()
            .or(() -> mine.stream().filter(h -> "SUBMITTED".equals(h.status())).findFirst()).orElse(null);
        out.add(new OpenExam(e.examCode(), kind, e.title(), e.subtitle(), e.questionCount(), e.timeLimitSec(),
            last == null ? "NEW" : "SUBMITTED".equals(last.status()) ? "DONE" : "IN_PROGRESS", last == null ? null : last.attemptId(),
            last == null ? null : last.overallBand(), last == null ? null : last.totalScaled(), last == null ? null : last.submittedAt(),
            prices.price(payer, e.examCode(), kind, e.questionCount()), last == null ? null : last.correctCount()));
      }
    }
    return out;
  }

  /** 배정된 시험과 골라 푸는 토플·SAT·토익만 시작한다. 풀던 응시가 있으면 이어서 푼다. agreed는 학생이 보고 누른 포인트 값(무료면 없음). */
  public AttemptView start(AuthenticatedPrincipal p, String examCode, Integer agreed) {
    StudentAppCode code = session(p);
    boolean assigned = assignments.findByBusinessIdAndStudentIdAndExamCode(code.getBusinessId(), code.getStudentId(), examCode)
        .filter(StudentExamAssignment::isActive).isPresent();
    Optional<TpExam> open = assigned ? Optional.empty()
        : exams.findByExamCodeAndStatus(examCode, "PUBLISHED").filter(e -> OPEN_KINDS.contains(e.getKind()));
    if (!assigned && open.isEmpty())
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "원장님이 배정한 시험만 볼 수 있습니다.");
    Optional<Long> inProgress = testPrep.history(p).stream()
        .filter(h -> examCode.equals(h.examCode()) && "IN_PROGRESS".equals(h.status()))
        .map(AttemptSummary::attemptId).findFirst();
    if (inProgress.isPresent() && closeExpired(p, inProgress.get()) == null) return testPrep.resume(p, inProgress.get());
    if (open.isPresent()) {
      var payer = prices.payer(code.getBusinessId(), code.getStudentId());
      int price = prices.price(payer, examCode, open.get().getKind(), questions.countByExamId(open.get().getExamId()));
      prices.buy(payer, examCode, price, agreed, open.get().getTitle());
    }
    // 시간이 끝난 응시는 정리했으므로(답이 있으면 마감 시각 채점·기록, 없으면 ABANDONED) 새 응시를 시작한다.
    if (StudyPackAppExams.isPack(examCode)) {
      return testPrep.startStudyPack(p, examCode)
          .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "시험을 찾을 수 없습니다."));
    }
    return testPrep.start(p, new StartAttemptRequest(examCode, null));
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public AttemptView startAssigned(AuthenticatedPrincipal p, Long assignmentId) {
    StudentAppCode code = session(p);
    Long id = versioned.start(code.getBusinessId(), code.getStudentId(), assignmentId);
    versioned.finalizeExpiredForStudent(code.getBusinessId(), code.getStudentId(), id);
    return testPrep.resume(p, id);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public AttemptView resume(AuthenticatedPrincipal p, Long attemptId) {
    finalizeExpiredForRead(p, attemptId);
    return testPrep.resume(p, attemptId);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void saveAnswer(AuthenticatedPrincipal p, Long attemptId, SaveAnswerRequest req) {
    requireAssignmentTenant(p, attemptId);
    testPrep.saveAnswer(p, attemptId, req);
  }

  /** 채점하고 바로 응시 기록·학생부 채점 기록을 남긴다(같은 응시를 두 번 제출해도 기록은 한 번). */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Scorecard submit(AuthenticatedPrincipal p, Long attemptId, SubmitRequest req) {
    boolean assigned = requireAssignmentTenant(p, attemptId);
    Scorecard card = testPrep.submit(p, attemptId, req);
    if (!assigned) record(p, attemptId);
    return card;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public ReviewView review(AuthenticatedPrincipal p, Long attemptId) {
    finalizeExpiredForRead(p, attemptId);
    return testPrep.review(p, attemptId);
  }

  /** 내 응시 목록(해설 화면의 '목록으로' 주소를 찾을 때 쓴다). */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public List<AttemptSummary> history(AuthenticatedPrincipal p) {
    StudentAppCode code = session(p);
    versioned.finalizeExpiredForStudent(code.getBusinessId(), code.getStudentId(), null);
    return testPrep.history(p, a -> a.getAssignmentId() == null
        || versioned.visibleToStudent(a.getAssignmentId(), code.getBusinessId(), code.getStudentId()));
  }

  public static final String EXPIRED_MESSAGE = "시험 시간이 지나 답 없이 끝난 응시입니다. 앱 첫 화면에서 다시 시작해 주세요.";

  /**
   * 응시를 열거나 제출하기 전에 컨트롤러가 먼저 부른다(따로 커밋되므로 뒤에서 410을 던져도 정리 결과가 남는다).
   * 답 없이 시간이 끝난 응시면 ABANDONED로 끝내고 410. 저장된 답이 있으면 마감 시각에 채점·기록한 뒤 이어서
   * 열기(→ 해설로 이동)·제출(→ 저장된 결과)이 진행된다.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public String closeExpiredAttempt(AuthenticatedPrincipal p, Long attemptId) {
    return closeExpired(p, attemptId);
  }

  /**
   * 개인 배정(버전 없는) 응시가 마감 + 유예를 넘겼으면 정리한다({@link TestPrepService#closeExpiredUnversioned}).
   * 저장된 답으로 마감 시각에 채점했으면 응시 기록·학생부 기록을 남긴다.
   * @return null(정리 안 함) · {@link TestPrepService#CLOSED_GRADED} · {@link TestPrepService#CLOSED_ABANDONED}
   */
  String closeExpired(AuthenticatedPrincipal p, Long attemptId) {
    if (requireAssignmentTenant(p, attemptId)) return null; // 버전 배정 응시는 기존 규칙(마감 시각 자동 채점) 그대로
    String closed = testPrep.closeExpiredUnversioned(p, attemptId);
    if (TestPrepService.CLOSED_GRADED.equals(closed)) record(p, attemptId);
    return closed;
  }

  private void finalizeExpiredForRead(AuthenticatedPrincipal p, Long attemptId) {
    StudentAppCode code = session(p);
    if (versioned.verifyAttemptBusiness(attemptId, p.userId(), code.getBusinessId())) {
      versioned.finalizeExpiredForStudent(code.getBusinessId(), code.getStudentId(), attemptId);
    }
  }

  private boolean requireAssignmentTenant(AuthenticatedPrincipal p, Long attemptId) {
    StudentAppCode code = session(p);
    return versioned.verifyAttemptBusiness(attemptId, p.userId(), code.getBusinessId());
  }

  private static LocalDateTime parseDate(String value) {
    return LocalDateTime.parse(value.replace(' ', 'T'));
  }

  StudentExamResult record(AuthenticatedPrincipal p, Long attemptId) {
    Optional<StudentExamResult> existing = results.findByAttemptId(attemptId);
    if (existing.isPresent()) return existing.get();
    StudentAppCode code = session(p);
    TpAttempt attempt = attempts.findById(attemptId)
        .filter(a -> a.getUserId().equals(p.userId()) && "SUBMITTED".equals(a.getStatus()))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "응시를 찾을 수 없습니다."));
    TpExam exam = exams.findById(attempt.getExamId()).orElseThrow();
    ReviewView review = testPrep.review(p, attemptId);
    // 정답 키가 없는 문항(녹음·서술형)은 채점 대상이 아니므로 전체·맞은 수·틀린 문항에 넣지 않는다.
    List<ReviewItem> keyed = review.items().stream().filter(StudentExamAppService::hasKey).toList();
    int ungraded = review.items().size() - keyed.size();
    int total = keyed.size();
    int correct = (int) keyed.stream().filter(i -> Boolean.TRUE.equals(i.isCorrect())).count();
    List<WrongItem> wrong = keyed.stream().filter(i -> !Boolean.TRUE.equals(i.isCorrect()))
        .map(StudentExamAppService::wrongItem).toList();
    int attemptNo = (int) results.countByBusinessIdAndStudentIdAndExamCode(code.getBusinessId(), code.getStudentId(), exam.getExamCode()) + 1;
    LocalDateTime submittedAt = attempt.getSubmittedAt();
    int durationSec = (int) Math.max(0, Duration.between(attempt.getStartedAt(), submittedAt).getSeconds());
    String title = clip(exam.getTitle(), 150);
    String feedback = "재원생 앱 자동 기록 · " + attemptNo + "번째 응시"
        + (review.totalScaled() == null ? "" : " · 점수 " + review.totalScaled() + "/" + review.totalMax())
        + " · 걸린 시간 " + minSec(durationSec)
        + (ungraded == 0 ? "" : " · 채점 대상 아님 " + ungraded + "문항(녹음·서술형)");
    var grading = lessonRecords.createGrading(code.getBusinessId(), code.getStudentId(), new GradingForm(null,
        KstTime.toKst(submittedAt).toLocalDate().toString(), subject(exam, review), title + " · " + attemptNo + "번째 응시", total, correct, wrong, feedback,
        "GRADED"), SOURCE);
    return results.save(StudentExamResult.builder().businessId(code.getBusinessId()).studentId(code.getStudentId())
        .attemptId(attemptId).gradingId(grading.gradingId()).examCode(exam.getExamCode()).examTitle(clip(exam.getTitle(), 200))
        .attemptNo(attemptNo).startedAt(attempt.getStartedAt()).submittedAt(submittedAt).durationSec(durationSec)
        .score(review.totalScaled()).maxScore(review.totalMax()).totalCount(total).correctCount(correct)
        .wrongItems(json(wrong)).createdAt(LocalDateTime.now()).build());
  }

  /** 학생 자기 응시의 응시 기록(같은 사업체·같은 학생만). 틀린 문항 점검을 학생 해설에 보여 줄 때 쓴다. */
  @Transactional(readOnly = true)
  public Optional<StudentExamResult> ownResult(AuthenticatedPrincipal p, Long attemptId) {
    StudentAppCode code = session(p);
    return results.findByAttemptId(attemptId)
        .filter(r -> r.getBusinessId().equals(code.getBusinessId()) && r.getStudentId().equals(code.getStudentId()));
  }

  /** 요청마다 코드가 아직 쓰이는지 확인한다(폐기·재발급·퇴원이면 401). */
  StudentAppCode session(AuthenticatedPrincipal p) {
    return codes.activeSession(StudentAppPrincipals.codeId(p), StudentAppPrincipals.studentId(p))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "접속 코드로 다시 로그인해 주세요."));
  }

  /** 학생부에 적을 과목. 학원이 만든 예상문제는 문항에 적힌 과목(영어·수학 등), 나머지는 「디지털 모의고사」다. */
  static String subject(TpExam exam, ReviewView review) {
    return TestPrepService.KIND_STUDYPACK.equals(exam.getKind()) && !review.items().isEmpty()
        ? review.items().getFirst().section() : SUBJECT;
  }

  /** 자동 채점 문항이고 정답 키가 있으면 채점 대상. */
  static boolean hasKey(ReviewItem i) {
    return i.autoScore() && i.correctAnswer() != null && !i.correctAnswer().isBlank();
  }

  static WrongItem wrongItem(ReviewItem i) {
    String reason = "내 답 " + circ(i.yourAnswer()) + " · 정답 " + circ(i.correctAnswer());
    return new WrongItem(String.valueOf(i.orderNo()), topic(i.explanation()), reason);
  }

  /** 해설의 '어법 포인트:' 줄을 오답 유형으로 쓰고, 없으면 첫 줄 '정답 ② · 유형 (3점)'의 유형을 쓴다. 둘 다 없으면 빈 값. */
  public static String topic(String explanation) {
    if (explanation == null) return "";
    Matcher m = POINT.matcher(explanation);
    if (m.find()) return clip(m.group(1).strip(), 100);
    Matcher h = HEAD.matcher(explanation);
    return h.find() ? clip(h.group(1).strip(), 100) : "";
  }

  static String circ(String letters) {
    if (letters == null || letters.isBlank()) return "없음";
    StringBuilder sb = new StringBuilder();
    for (String l : letters.split(",")) {
      int k = "ABCDE".indexOf(l.strip());
      if (sb.length() > 0) sb.append(", ");
      sb.append(k >= 0 && l.strip().length() == 1 ? CIRC[k] : l.strip());
    }
    return sb.toString();
  }

  static String minSec(int sec) {
    return (sec / 60) + "분 " + (sec % 60) + "초";
  }

  static AppResult view(StudentExamResult r, String kind) {
    return new AppResult(r.getAttemptId(), r.getExamCode(), r.getExamTitle(), r.getAttemptNo(), str(KstTime.toKst(r.getSubmittedAt())),
        r.getDurationSec(), r.getScore(), r.getMaxScore(), r.getTotalCount(), r.getCorrectCount(), kind);
  }

  private String json(List<WrongItem> items) {
    try {
      return objectMapper.writeValueAsString(items);
    } catch (Exception e) {
      return "[]";
    }
  }

  private static String clip(String v, int max) {
    if (v == null) return "";
    return v.length() <= max ? v : v.substring(0, max);
  }

  static String str(LocalDateTime t) {
    return t == null ? null : t.withNano(0).toString();
  }
}
