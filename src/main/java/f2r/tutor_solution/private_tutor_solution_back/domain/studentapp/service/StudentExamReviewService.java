package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamItemCheck;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamItemCheckRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAdminService.ResultView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighReviewBuilder;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 틀린 문항 함께 점검(2026-12-11 원장 요청). 원장·지정 강사가 응시 기록의 틀린 문항을 학생과 같은 해설 화면에서 보고
 * 문항마다 오답 이유·메모·점검 완료를 남긴다. 학생은 자기 응시 해설에서 그 이유·메모를 읽기만 한다.
 * <ul>
 *   <li>권한: 새 응시 기록과 같다({@link StudentExamAdminService#requireViewer}). 다른 사업체의 기록은 찾을 수 없다.</li>
 *   <li>틀린 문항은 해설(채점 대상 문항 중 정답이 아닌 것)에서 다시 구한다. 답을 고르지 않은 문항은 무응답으로 따로 표시한다.</li>
 *   <li>틀린 문항을 모두 점검 완료하면 응시 기록에 점검 표시(checked_at)를 남긴다. 기록은 지우지 않는다.</li>
 *   <li>예비고1 모의고사 기록(2026-12-12)은 TestPrep 응시가 없으므로 답안지로 만든 해설({@link PreHighExamRecordService#review})을 쓴다.
 *       문항 id는 답안지 순서(1, 2, 3…)다.</li>
 * </ul>
 */
@Service
@Transactional
public class StudentExamReviewService {

  /** 오답 이유(한 번 누름). 화면 순서대로. */
  public static final Map<String, String> REASONS;
  static {
    Map<String, String> m = new LinkedHashMap<>();
    m.put("MISTAKE", "실수");
    m.put("CONCEPT", "개념");
    m.put("TIME", "시간 부족");
    m.put("BLANK", "무응답");
    m.put("OTHER", "기타");
    REASONS = java.util.Collections.unmodifiableMap(m);
  }
  public static final int MEMO_MAX = 300;

  private final StudentExamAdminService admin;
  private final StudentExamAppService app;
  private final StudentExamResultRepository results;
  private final StudentExamItemCheckRepository checks;
  private final EasyStudentRepository students;
  private final TpExamRepository exams;
  private final TestPrepService testPrep;
  private final PreHighExamRecordService preHigh;

  public StudentExamReviewService(StudentExamAdminService admin, StudentExamAppService app, StudentExamResultRepository results,
      StudentExamItemCheckRepository checks, EasyStudentRepository students, TpExamRepository exams, TestPrepService testPrep,
      PreHighExamRecordService preHigh) {
    this.admin = admin;
    this.app = app;
    this.results = results;
    this.checks = checks;
    this.students = students;
    this.exams = exams;
    this.testPrep = testPrep;
    this.preHigh = preHigh;
  }

  /** 틀린 문항 한 개의 점검 상태. reason은 저장 전이면 무응답 문항만 BLANK로 미리 채운다(reasonSaved=false). */
  public record ItemCheck(Long questionId, Integer orderNo, boolean unanswered, String reason, String reasonLabel,
      boolean reasonSaved, String memo, boolean done, String doneAt) {}

  /** 점검판: 응시 기록 요약 + 틀린 문항별 점검. */
  public record CheckBoard(Long resultId, Long attemptId, String kind, String examTitle, String studentName, int attemptNo,
      ResultView result, int reviewDone, int reviewTotal, int unansweredCount, String checkedAt, Map<String, String> reasons,
      List<ItemCheck> items) {}

  public record CheckForm(String reason, String memo, Boolean done) {}

  /** 학생이 보는 강사 점검(읽기 전용). 저장된 것만. */
  public record StudentNote(Long questionId, Integer orderNo, String reason, String reasonLabel, String memo, boolean done) {}

  /* ---------------- 원장·지정 강사 ---------------- */

  /** 점검 화면을 고를 시험 종류(NAESIN이면 내신 해설, 그 밖은 TestPrep 해설). */
  @Transactional(readOnly = true)
  public String kind(AuthenticatedPrincipal p, Long businessId, Long resultId) {
    return kindOf(result(p, businessId, resultId));
  }

  /** 학생 해설과 같은 모양(ReviewView)으로 그 응시의 해설을 준다. */
  @Transactional(readOnly = true)
  public ReviewView review(AuthenticatedPrincipal p, Long businessId, Long resultId) {
    return reviewOf(result(p, businessId, resultId), true);
  }

  @Transactional(readOnly = true)
  public CheckBoard board(AuthenticatedPrincipal p, Long businessId, Long resultId) {
    return board(result(p, businessId, resultId));
  }

  /** 오답 이유·메모·점검 완료를 저장한다. 모든 틀린 문항이 점검 완료되면 응시 기록을 점검함으로 표시한다. */
  public CheckBoard save(AuthenticatedPrincipal p, Long businessId, Long resultId, Long questionId, CheckForm form) {
    StudentExamResult r = result(p, businessId, resultId);
    if (form == null) throw new IllegalArgumentException("저장할 내용이 없습니다.");
    String reason = form.reason() == null ? null : form.reason().strip().toUpperCase();
    if (reason != null && !REASONS.containsKey(reason)) throw new IllegalArgumentException("오답 이유를 다시 골라 주세요.");
    String memo = form.memo() == null ? null : form.memo().strip();
    if (memo != null && memo.length() > MEMO_MAX) throw new IllegalArgumentException("메모는 " + MEMO_MAX + "자까지 적을 수 있습니다.");
    List<ReviewItem> wrong = wrongOf(reviewOf(r, false));
    ReviewItem item = wrong.stream().filter(i -> i.questionId().equals(questionId)).findFirst()
        .orElseThrow(() -> new IllegalArgumentException("이 응시의 틀린 문항이 아닙니다."));
    LocalDateTime now = LocalDateTime.now();
    StudentExamItemCheck c = checks.findByResultIdAndQuestionId(r.getResultId(), questionId).orElseGet(() -> {
      StudentExamItemCheck fresh = new StudentExamItemCheck(r.getResultId(), questionId, item.orderNo(), p.userId(), now);
      if (unanswered(item)) fresh.note("BLANK", null, p.userId(), now);
      return fresh;
    });
    c.note(reason, memo, p.userId(), now);
    if (form.done() != null) c.markDone(form.done(), p.userId(), now);
    checks.save(c);
    Map<Long, StudentExamItemCheck> saved = byQuestion(r.getResultId());
    saved.put(questionId, c);
    if (!wrong.isEmpty() && wrong.stream().allMatch(i -> saved.containsKey(i.questionId()) && saved.get(i.questionId()).isDone())) {
      r.check(p.userId(), now);
    }
    return board(r, wrong, saved);
  }

  /* ---------------- 학생(재원생 앱) ---------------- */

  /** 학생 자기 응시의 강사 점검(읽기 전용). 남의 응시·기록 없는 응시는 빈 목록. */
  @Transactional(readOnly = true)
  public List<StudentNote> studentNotes(AuthenticatedPrincipal p, Long attemptId) {
    return app.ownResult(p, attemptId).map(r -> notesOf(r.getResultId())).orElse(List.of());
  }

  /** 예비고1 학생 자기 기록의 강사 점검(읽기 전용). 남의 기록은 404. */
  @Transactional(readOnly = true)
  public List<StudentNote> preHighNotes(AuthenticatedPrincipal p, Long resultId) {
    return notesOf(preHigh.myResult(p, resultId).getResultId());
  }

  private List<StudentNote> notesOf(Long resultId) {
    return checks.findByResultId(resultId).stream()
        .filter(c -> c.getReason() != null || (c.getMemo() != null && !c.getMemo().isBlank()) || c.isDone())
        .map(c -> new StudentNote(c.getQuestionId(), c.getOrderNo(), c.getReason(), REASONS.get(c.getReason()), c.getMemo(),
            c.isDone()))
        .toList();
  }

  /* ---------------- 내부 ---------------- */

  /** 채점 대상(정답 키가 있는 자동 채점) 문항 중 맞지 않은 문항 = 틀린 문항(무응답 포함). */
  static List<ReviewItem> wrongOf(ReviewView rv) {
    return rv.items().stream().filter(StudentExamAppService::hasKey).filter(i -> !Boolean.TRUE.equals(i.isCorrect())).toList();
  }

  static boolean unanswered(ReviewItem i) {
    return i.yourAnswer() == null || i.yourAnswer().isBlank();
  }

  private CheckBoard board(StudentExamResult r) {
    return board(r, wrongOf(reviewOf(r, false)), byQuestion(r.getResultId()));
  }

  /** 응시 기록의 해설: 예비고1은 답안지로, 그 밖은 TestPrep 응시로. */
  private ReviewView reviewOf(StudentExamResult r, boolean withImages) {
    return r.isPreHigh() ? preHigh.review(r, withImages) : testPrep.reviewForStaff(r.getAttemptId());
  }

  private CheckBoard board(StudentExamResult r, List<ReviewItem> wrong, Map<Long, StudentExamItemCheck> saved) {
    List<ItemCheck> items = wrong.stream().map(i -> {
      StudentExamItemCheck c = saved.get(i.questionId());
      boolean blank = unanswered(i);
      String reason = c != null && c.getReason() != null ? c.getReason() : blank ? "BLANK" : null;
      return new ItemCheck(i.questionId(), i.orderNo(), blank, reason, REASONS.get(reason), c != null && c.getReason() != null,
          c == null ? null : c.getMemo(), c != null && c.isDone(), c == null || c.getDoneAt() == null ? null : str(c.getDoneAt()));
    }).toList();
    String name = students.findById(r.getStudentId()).map(EasyStudent::getName).orElse("");
    ResultView view = admin.view(r, name);
    int done = (int) items.stream().filter(ItemCheck::done).count();
    int blank = (int) items.stream().filter(ItemCheck::unanswered).count();
    return new CheckBoard(r.getResultId(), r.getAttemptId(), kindOf(r), r.getExamTitle(), name, r.getAttemptNo(), view, done,
        items.size(), blank, str(r.getCheckedAt()), REASONS, items);
  }

  private Map<Long, StudentExamItemCheck> byQuestion(Long resultId) {
    return checks.findByResultId(resultId).stream()
        .collect(Collectors.toMap(StudentExamItemCheck::getQuestionId, Function.identity(), (a, b) -> a, java.util.HashMap::new));
  }

  private StudentExamResult result(AuthenticatedPrincipal p, Long businessId, Long resultId) {
    admin.requireViewer(p, businessId);
    return results.findById(resultId).filter(x -> x.getBusinessId().equals(businessId))
        .orElseThrow(() -> new IllegalArgumentException("응시 기록을 찾을 수 없습니다."));
  }

  private String kindOf(StudentExamResult r) {
    if (r.isPreHigh()) return PreHighReviewBuilder.KIND;
    return exams.findByExamCode(r.getExamCode()).map(TpExam::getKind).orElse(TestPrepService.KIND_NAESIN);
  }

  /** 서버 기본 시간대(운영 UTC)로 기록한 시각 → 화면용 한국 시간 글자(2026-12-13, 「9시간 늦게 보임」). */
  private static String str(LocalDateTime t) {
    return t == null ? null : KstTime.toKst(t).withNano(0).toString();
  }
}
