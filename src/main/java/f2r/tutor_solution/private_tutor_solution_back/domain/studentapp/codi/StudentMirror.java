package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingView;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.MirrorMath.Score;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 「내 거울」(원장 결정 2026-12-27): 학생이 정한 목표를 기준으로 자기 채점 기록을 숫자로 비춰 준다. 학생 본인에게만 보인다.
 * 점수·오답은 학생부 채점 기록에서 읽고 새로 저장하는 것은 목표뿐이다. 계산은 모두 코드({@link MirrorMath})이고 AI를 부르지 않는다.
 */
@RestController
@RequestMapping("/api/naesintest/app/codi/mirror")
public class StudentMirror {
  static final List<String> SUBJECTS = List.of("국어", "영어", "수학", "한국사", "사회", "과학");
  static final int DAYS = 120;
  static final int MIN_ITEMS = 5;
  static final int MAX_REPEATS = 5;

  private final StudentCodiService codi;
  private final EasyLessonRecordService lessons;
  private final JdbcTemplate jdbc;
  private final Clock clock;

  @org.springframework.beans.factory.annotation.Autowired
  public StudentMirror(StudentCodiService codi, EasyLessonRecordService lessons, JdbcTemplate jdbc) {
    this(codi, lessons, jdbc, Clock.systemUTC());
  }

  StudentMirror(StudentCodiService codi, EasyLessonRecordService lessons, JdbcTemplate jdbc, Clock clock) {
    this.codi = codi;
    this.lessons = lessons;
    this.jdbc = jdbc;
    this.clock = clock;
  }

  record Goal(long goalId, String kind, String subject, String examTitle, LocalDate examDate, int targetScore) {}

  /** targetGrade는 영어 모의고사 전용(절대평가). 그때는 등급의 시작 점수를 목표로 둔다. */
  public record GoalForm(String kind, String subject, String examTitle, LocalDate examDate, Integer targetScore, Integer targetGrade) {}

  @GetMapping
  public ResponseEntity<Map<String, Object>> mirror(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var me = codi.consentedMe(p);
    return privateJson(view(me.businessId(), me.student().getStudentId()));
  }

  /** 종류·과목이 같은 목표는 하나뿐이라 다시 정하면 고친다. */
  @PutMapping("/goals")
  public ResponseEntity<Map<String, Object>> save(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody GoalForm f) {
    var me = codi.consentedMe(p);
    long business = me.businessId(), student = me.student().getStudentId();
    if (f.kind() == null || !List.of("NAESIN", "MOCK").contains(f.kind())) throw new IllegalArgumentException("내신인지 모의고사인지 골라 줘.");
    if (f.subject() == null || !SUBJECTS.contains(f.subject())) throw new IllegalArgumentException("과목을 골라 줘.");
    Integer target = f.targetScore();
    if (f.targetGrade() != null) {
      if (!"MOCK".equals(f.kind()) || !"영어".equals(f.subject())) throw new IllegalArgumentException("등급 목표는 영어 모의고사만 정할 수 있어. 점수로 정해 줘.");
      if (f.targetGrade() < 1 || f.targetGrade() > 8) throw new IllegalArgumentException("등급을 골라 줘.");
      target = 100 - 10 * f.targetGrade();
    }
    if (target == null || target < 1 || target > 100) throw new IllegalArgumentException("목표 점수를 1~100 사이로 써 줘.");
    if (f.examDate() != null && f.examDate().isBefore(today())) throw new IllegalArgumentException("시험 날짜가 지났어. 다시 골라 줘.");
    var now = LocalDateTime.now(clock.withZone(ZoneOffset.UTC));
    jdbc.update("""
        INSERT INTO student_mirror_goals (business_id, student_id, kind, subject, exam_title, exam_date, target_score, created_at, updated_at)
        VALUES (?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE exam_title=VALUES(exam_title), exam_date=VALUES(exam_date),
        target_score=VALUES(target_score), updated_at=VALUES(updated_at)""",
        business, student, f.kind(), f.subject(), StudentCodiService.trimTo(f.examTitle(), 60), f.examDate(), target, now, now);
    return privateJson(view(business, student));
  }

  @DeleteMapping("/goals/{goalId}")
  public ResponseEntity<Map<String, Object>> remove(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable long goalId) {
    var me = codi.consentedMe(p);
    long business = me.businessId(), student = me.student().getStudentId();
    if (jdbc.update("DELETE FROM student_mirror_goals WHERE goal_id=? AND business_id=? AND student_id=?", goalId, business, student) == 0) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "이미 지운 목표야.");
    }
    return privateJson(view(business, student));
  }

  Map<String, Object> view(long business, long student) {
    var today = today();
    @SuppressWarnings("unchecked")
    var all = (List<GradingView>) lessons.studentBook(business, student).get("gradings");
    var graded = all.stream().filter(g -> "GRADED".equals(g.status()) && LocalDate.parse(g.gradedOn()).isAfter(today.minusDays(DAYS)))
        .sorted(Comparator.comparing(GradingView::gradedOn).thenComparing(GradingView::gradingId)).toList();

    var scores = new TreeMap<String, List<Score>>(Comparator.comparingInt(SUBJECTS::indexOf));
    for (var g : graded) {
      if (g.totalCount() == null || g.correctCount() == null || g.totalCount() < MIN_ITEMS) continue;
      scores.computeIfAbsent(subject(g.subjectArea(), g.material()), k -> new ArrayList<>())
          .add(new Score(LocalDate.parse(g.gradedOn()), g.material() == null ? "" : g.material(), MirrorMath.percent(g.correctCount(), g.totalCount())));
    }

    var out = new LinkedHashMap<String, Object>();
    out.put("goals", goals(business, student).stream().map(g -> goal(g, scores.getOrDefault(g.subject(), List.of()), today)).toList());
    out.put("subjects", scores.entrySet().stream().map(e -> Map.of("subject", e.getKey(), "points", e.getValue())).toList());
    out.put("repeats", repeats(graded, business, student));
    out.put("habits", List.of(MirrorMath.reviewDelay(reviewDays(business, student, today)), blanks(graded)));
    return out;
  }

  private static Map<String, Object> goal(Goal g, List<Score> scores, LocalDate today) {
    var row = new LinkedHashMap<String, Object>();
    row.put("goalId", g.goalId());
    row.put("kind", g.kind());
    row.put("subject", g.subject());
    row.put("examTitle", g.examTitle());
    row.put("examDate", g.examDate());
    boolean ahead = g.examDate() != null && !g.examDate().isBefore(today);
    row.put("daysLeft", ahead ? ChronoUnit.DAYS.between(today, g.examDate()) : null);
    row.put("targetScore", g.targetScore());
    Integer recent = MirrorMath.recent(scores), forecast = MirrorMath.forecast(scores, g.examDate(), today);
    row.put("recent", recent);
    row.put("basis", Math.min(MirrorMath.RECENT, scores.size()));
    row.put("forecast", forecast);
    if ("MOCK".equals(g.kind()) && "영어".equals(g.subject())) {
      row.put("targetGrade", MirrorMath.englishGrade(g.targetScore()));
      if (recent != null) row.put("recentGrade", MirrorMath.englishGrade(recent));
    }
    return row;
  }

  private List<Goal> goals(long business, long student) {
    return jdbc.query("""
        SELECT goal_id, kind, subject, exam_title, exam_date, target_score FROM student_mirror_goals
        WHERE business_id=? AND student_id=? ORDER BY exam_date IS NULL, exam_date, goal_id""",
        (rs, i) -> new Goal(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getObject(5, LocalDate.class), rs.getInt(6)),
        business, student);
  }

  /** 한 유형을 한 번 본 자리. */
  private record Seen(String on, boolean ok) {}

  /** 서로 다른 채점에서 두 번 이상 틀린 유형. 앱에서 푼 시험은 맞은 문항도 남아 있어 익힘 정도를 함께 낸다. */
  private List<Map<String, Object>> repeats(List<GradingView> graded, long business, long student) {
    var seen = new LinkedHashMap<String, List<Seen>>();
    var subjects = new LinkedHashMap<String, String>();
    var misses = new LinkedHashMap<String, Integer>();
    for (var g : graded) {
      g.wrongItems().stream().filter(w -> w.topic() != null && !w.topic().isBlank()).forEach(w -> {
        String tag = w.topic().strip();
        seen.computeIfAbsent(tag, k -> new ArrayList<>()).add(new Seen(g.gradedOn(), false));
        subjects.put(tag, subject(g.subjectArea(), g.material()));
      });
      g.wrongItems().stream().filter(w -> w.topic() != null && !w.topic().isBlank()).map(w -> w.topic().strip()).distinct()
          .forEach(tag -> misses.merge(tag, 1, Integer::sum));
    }
    misses.values().removeIf(n -> n < 2);
    if (misses.isEmpty()) return List.of();
    jdbc.query("""
        SELECT q.explanation, q.task_type, r.submitted_at FROM student_exam_results r
        JOIN tp_attempt_answers a ON a.attempt_id=r.attempt_id AND a.is_correct=1 JOIN tp_questions q ON q.question_id=a.question_id
        WHERE r.business_id=? AND r.student_id=?""", (RowCallbackHandler) rs -> {
      String tag = StudentExamAppService.topic(rs.getString(1));
      if (misses.containsKey(tag)) seen.get(tag).add(new Seen(KstTime.toKst(rs.getObject(3, LocalDateTime.class)).toLocalDate().toString(), true));
    }, business, student);
    return misses.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(MAX_REPEATS).map(e -> {
      var history = seen.get(e.getKey()).stream().sorted(Comparator.comparing(Seen::on)).toList();
      var row = new LinkedHashMap<String, Object>();
      row.put("tag", e.getKey());
      row.put("subject", subjects.get(e.getKey()));
      row.put("wrong", history.stream().filter(s -> !s.ok()).count());
      row.put("seen", history.size());
      row.put("level", history.stream().anyMatch(Seen::ok) ? MirrorMath.level(MirrorMath.mastery(history.stream().map(Seen::ok).toList())) : null);
      // 다시 볼 날은 화면에서 FSRS로 정한다. 하루에 한 번이라도 틀렸으면 그날은 틀린 날이다.
      var days = new TreeMap<String, Boolean>();
      history.forEach(s -> days.merge(s.on(), s.ok(), Boolean::logicalAnd));
      row.put("days", days.entrySet().stream().map(d -> Map.of("on", d.getKey(), "ok", d.getValue())).toList());
      return (Map<String, Object>) row;
    }).toList();
  }

  /** 앱에서 틀린 문항마다: 점검을 마쳤거나 같은 시험을 다시 풀기까지 걸린 날. 아직이면 오늘까지. */
  private List<Integer> reviewDays(long business, long student, LocalDate today) {
    var days = new ArrayList<Integer>();
    jdbc.query("""
        SELECT r.submitted_at, r.total_count-r.correct_count AS wrong,
          (SELECT MIN(n.submitted_at) FROM student_exam_results n WHERE n.business_id=r.business_id AND n.student_id=r.student_id
            AND n.exam_code=r.exam_code AND n.submitted_at>r.submitted_at) AS again,
          (SELECT GROUP_CONCAT(TIMESTAMPDIFF(DAY, r.submitted_at, c.done_at)) FROM student_exam_item_checks c
            WHERE c.result_id=r.result_id AND c.done_at IS NOT NULL) AS checked
        FROM student_exam_results r WHERE r.business_id=? AND r.student_id=? AND r.correct_count>0 AND r.submitted_at>=?""",
        (RowCallbackHandler) rs -> {
          var from = KstTime.toKst(rs.getObject(1, LocalDateTime.class)).toLocalDate();
          var again = rs.getObject(3, LocalDateTime.class);
          int left = rs.getInt(2);
          if (rs.getString(4) != null) {
            for (String d : rs.getString(4).split(",")) {
              days.add(Math.max(0, Integer.parseInt(d)));
              left--;
            }
          }
          int waited = (int) ChronoUnit.DAYS.between(from, again == null ? today : KstTime.toKst(again).toLocalDate());
          // 방금 본 시험은 아직 미룬 것이 아니다.
          if (again == null && waited <= 3) return;
          for (; left > 0; left--) days.add(Math.max(0, waited));
        }, business, student, today.minusDays(DAYS).atStartOfDay());
    return days;
  }

  /** 앱에서 본 최근 다섯 시험의 답 못 쓴 문항. */
  private static MirrorMath.Habit blanks(List<GradingView> graded) {
    var recent = graded.stream().filter(g -> StudentExamAppService.SOURCE.equals(g.source()) && g.totalCount() != null)
        .sorted(Comparator.comparing(GradingView::gradingId).reversed()).limit(5).toList();
    return MirrorMath.blanks((int) recent.stream().flatMap(g -> g.wrongItems().stream()).filter(EasyLessonRecordService::unanswered).count(),
        recent.stream().mapToInt(GradingView::totalCount).sum());
  }

  /** 채점 분야·자료 이름에서 과목을 찾는다. 과목 이름이 없는 앱 모의고사는 모두 영어 시험이다(수학 영역만 따로 이름이 있다). */
  static String subject(String area, String material) {
    String text = (area == null ? "" : area) + " " + (material == null ? "" : material);
    if (text.contains("한국사")) return "한국사";
    if (text.contains("국어") || text.contains("문학") || text.contains("화법") || text.contains("언어와 매체")) return "국어";
    if (text.contains("영어")) return "영어";
    if (text.contains("수학") || text.contains("미적분") || text.contains("확률") || text.contains("기하") || text.contains("대수")) return "수학";
    if (text.contains("과학") || text.contains("물리") || text.contains("화학") || text.contains("생명")) return "과학";
    if (text.contains("사회") || text.contains("역사") || text.contains("윤리") || text.contains("경제") || text.contains("지리")) return "사회";
    return "영어";
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(KstTime.ZONE));
  }

  private static ResponseEntity<Map<String, Object>> privateJson(Map<String, Object> body) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(body);
  }
}
