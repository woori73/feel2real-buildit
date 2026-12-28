package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WeaknessView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentPracticeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamAssignment;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamAssignmentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamVersions;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 학생 한 명의 학습 기록을 한곳에 모은다(코디가 복습 순서·다음 세트를 스스로 정하도록 주는 자료, 규칙·계획 틀 없음).
 * <ul>
 *   <li>attempts: 최근 응시(TestPrep 세트·디지털 모의고사 모두) — 점수, 틀린 문항(번호·유형 태그·무응답/오답), 문항별 선생님 메모.</li>
 *   <li>assignedUnfinished: 배정됐지만 아직 제출하지 않은 시험(안 봄·푸는 중).</li>
 *   <li>practice: 「코디와 연습」 단원별 지금 수준·혼자 푼 문제·도움받아 푼 문제·다시 풀 문제 수(연습한 단원만).</li>
 *   <li>withBook=true이면 학생부 채점 기록(앱 기록 제외)과 저장된 약점 정리도 넣는다(학생 코디용 — 원장 학생부에는 이미 있다).</li>
 * </ul>
 * 모든 조회는 사업체 번호와 학생 번호로 묶는다. 누가 이 학생을 볼 수 있는지는 부르는 쪽이 이미 확인했다
 * (학생 코디 = 로그인 코드의 본인, 원장·강사 코디 = 자기 학원 학생).
 */
@Service
@Transactional(readOnly = true)
public class StudentLearningRecord {
  static final int MAX_ATTEMPTS = 10;
  static final int MAX_WRONG = 30;
  static final int MAX_GRADINGS = 5;
  public static final String UNANSWERED = "UNANSWERED";
  public static final String WRONG = "WRONG";
  private static final TypeReference<List<WrongItem>> WRONG_LIST = new TypeReference<>() {};

  private final StudentExamResultRepository results;
  private final StudentExamAssignmentRepository assignments;
  private final TpExamRepository exams;
  private final ExamVersions versions;
  private final EasyLessonRecordService lessons;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;
  private final StudentPracticeService practice;

  public StudentLearningRecord(StudentExamResultRepository results, StudentExamAssignmentRepository assignments,
      TpExamRepository exams, ExamVersions versions, EasyLessonRecordService lessons, JdbcTemplate jdbc, ObjectMapper json,
      StudentPracticeService practice) {
    this.results = results;
    this.assignments = assignments;
    this.exams = exams;
    this.versions = versions;
    this.lessons = lessons;
    this.jdbc = jdbc;
    this.json = json;
    this.practice = practice;
  }

  /** 한 응시의 문항 번호 → 선생님 메모(채점 정정 이유 중 가장 최근 것). 본인 응시인지는 부르는 쪽이 확인한다. */
  public Map<Integer, String> teacherNotes(Long attemptId) {
    Map<Long, String> byQuestion = new HashMap<>();
    jdbc.query("""
        select question_id, reason from tp_attempt_question_marks where attempt_id=? and reason is not null order by mark_id
        """, (RowCallbackHandler) rs -> byQuestion.put(rs.getLong(1), rs.getString(2)), attemptId);
    if (byQuestion.isEmpty()) return Map.of();
    Map<Integer, String> out = new HashMap<>();
    jdbc.query("select question_id, order_no from tp_questions where question_id in ("
        + byQuestion.keySet().stream().map(String::valueOf).collect(Collectors.joining(",")) + ")",
        (RowCallbackHandler) rs -> out.put(rs.getInt(2), byQuestion.get(rs.getLong(1))));
    return out;
  }

  public Map<String, Object> build(Long businessId, Long studentId, boolean withBook) {
    List<Map<String, Object>> attempts = new ArrayList<>();
    List<Map<String, Object>> unfinished = new ArrayList<>();
    Map<String, String> kinds = new HashMap<>();

    // 1) 학생 앱 회차 배정(V1126, TestPrep 세트 포함)의 제출 기록
    List<StudentExamResult> mine = results.findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(businessId, studentId);
    for (StudentExamResult r : mine) {
      if (attempts.size() >= MAX_ATTEMPTS) break;
      String kind = kinds.computeIfAbsent(r.getExamCode(), this::kindOf);
      // 응시 기록(student_exam_results)은 서버 시간대로, 묶음 배정 응시(아래 3)는 한국 시간으로 기록한다 → 한국 시간으로 맞춘다.
      var row = attempt(r.getAttemptId(), r.getExamTitle(), kind, KstTime.toKst(r.getSubmittedAt()), r.getScore(), r.getMaxScore());
      row.put("assignment", "APP");
      row.put("correct", r.getCorrectCount() + "/" + r.getTotalCount());
      row.put("wrongItems", wrongFromStored(r.getWrongItems(), teacherNotes(r.getAttemptId())));
      attempts.add(row);
    }

    // 2) 학생 앱 회차 배정 중 아직 제출하지 않은 것
    Set<String> submittedCodes = mine.stream().map(StudentExamResult::getExamCode).collect(Collectors.toSet());
    for (StudentExamAssignment a : assignments.findByBusinessIdAndStudentIdAndRemovedAtIsNullOrderByAssignedAtDesc(
        businessId, studentId)) {
      if (submittedCodes.contains(a.getExamCode())) continue;
      var exam = exams.findByExamCodeAndStatus(a.getExamCode(), "PUBLISHED");
      if (exam.isEmpty()) continue;
      var inProgress = jdbc.queryForList("""
          select attempt_id from tp_attempts where user_id=? and exam_id=? and status='IN_PROGRESS' and assignment_id is null
          """, Long.class, -studentId, exam.get().getExamId());
      var row = new LinkedHashMap<String, Object>();
      row.put("examCode", a.getExamCode());
      row.put("title", exam.get().getTitle());
      row.put("kind", exam.get().getKind());
      row.put("kindLabel", StudentExamAdminService.KIND_LABELS.get(exam.get().getKind()));
      row.put("status", inProgress.isEmpty() ? "NOT_STARTED" : "IN_PROGRESS");
      row.put("assignedAt", str(KstTime.toKst(a.getAssignedAt())));
      unfinished.add(row);
    }

    // 3) 반·학생 묶음 배정(버전 고정 디지털 모의고사)
    jdbc.query("""
        select a.assignment_id, a.version_id, a.opens_at, a.closes_at, t.attempt_id, t.status, t.submitted_at, t.teacher_score,
          (select count(*) from tp_attempt_answers x where x.attempt_id=t.attempt_id and trim(coalesce(x.answer_text,''))<>'') answered
        from tp_exam_assignments a join tp_exam_assignment_students r on r.assignment_id=a.assignment_id
        left join tp_attempts t on t.assignment_id=a.assignment_id and t.user_id=-r.student_id
        where a.business_id=? and r.student_id=? and r.removed_at is null and r.hidden_at is null
        order by a.assignment_id desc limit 30
        """, (RowCallbackHandler) rs -> {
      long assignmentId = rs.getLong("assignment_id");
      var snapshot = versions.get(rs.getLong("version_id")).snapshot();
      Long attemptId = rs.getObject("attempt_id", Long.class);
      String status = rs.getString("status");
      if ("SUBMITTED".equals(status)) {
        var wrong = versionedWrong(attemptId, snapshot);
        Integer teacherScore = rs.getObject("teacher_score", Integer.class);
        var row = attempt(attemptId, snapshot.title(), TestPrepService.KIND_NAESIN,
            rs.getObject("submitted_at", LocalDateTime.class), teacherScore != null ? teacherScore : wrong.score(), wrong.max());
        row.put("assignment", "CLASS");
        row.put("assignmentId", assignmentId);
        row.put("correct", wrong.correct() + "/" + wrong.total());
        row.put("wrongItems", wrong.items());
        attempts.add(row);
      } else {
        var row = new LinkedHashMap<String, Object>();
        row.put("assignmentId", assignmentId);
        row.put("title", snapshot.title());
        row.put("kind", TestPrepService.KIND_NAESIN);
        row.put("kindLabel", StudentExamAdminService.KIND_LABELS.get(TestPrepService.KIND_NAESIN));
        row.put("status", status == null ? "NOT_STARTED" : status);
        row.put("opensAt", str(rs.getObject("opens_at", LocalDateTime.class)));
        row.put("closesAt", str(rs.getObject("closes_at", LocalDateTime.class)));
        row.put("answered", rs.getInt("answered"));
        row.put("total", snapshot.questions().size());
        unfinished.add(row);
      }
    }, businessId, studentId);

    attempts.sort(Comparator.comparing((Map<String, Object> m) -> String.valueOf(m.get("submittedAt"))).reversed());
    var out = new LinkedHashMap<String, Object>();
    out.put("attempts", attempts.size() > MAX_ATTEMPTS ? attempts.subList(0, MAX_ATTEMPTS) : attempts);
    out.put("assignedUnfinished", unfinished);
    var drills = practice.summary(businessId, studentId);
    if (!drills.isEmpty()) out.put("practice", drills);
    if (withBook) book(out, businessId, studentId);
    return out;
  }

  /** 학생부 채점 기록(앱 기록은 attempts에 있으므로 뺀다, 피드백 글 없음)과 최신 약점 정리. */
  private void book(Map<String, Object> out, Long businessId, Long studentId) {
    Map<String, Object> book = lessons.studentBook(businessId, studentId);
    List<Map<String, Object>> gradings = new ArrayList<>();
    if (book.get("gradings") instanceof List<?> list) {
      for (Object o : list) {
        if (!(o instanceof GradingView g) || StudentExamAppService.SOURCE.equals(g.source())) continue;
        var row = new LinkedHashMap<String, Object>();
        row.put("gradedOn", g.gradedOn());
        row.put("subject", g.subjectArea());
        row.put("material", g.material());
        if (g.totalCount() != null && g.correctCount() != null) row.put("correct", g.correctCount() + "/" + g.totalCount());
        row.put("wrongItems", g.wrongItems() == null ? List.of() : g.wrongItems().stream().limit(MAX_WRONG)
            .map(w -> wrongRow(w.no(), w.topic(), EasyLessonRecordService.unanswered(w) ? UNANSWERED : WRONG, null)).toList());
        gradings.add(row);
        if (gradings.size() >= MAX_GRADINGS) break;
      }
    }
    out.put("gradings", gradings);
    if (book.get("weakness") instanceof WeaknessView w) {
      var weak = new LinkedHashMap<String, Object>();
      weak.put("summary", w.summary());
      weak.put("topics", w.topics() == null ? List.of() : w.topics().stream()
          .map(t -> Map.of("topic", String.valueOf(t.topic()), "level", String.valueOf(t.level()))).toList());
      weak.put("savedAt", w.createdAt());
      out.put("weakness", weak);
    }
  }

  record Versioned(List<Map<String, Object>> items, int correct, int total, Integer score, int max) {}

  /** 버전 고정 응시의 틀린 문항: 저장 답·자동 채점·선생님 문항 정정(가장 최근)으로 정한다. */
  Versioned versionedWrong(Long attemptId, ExamVersions.Snapshot snapshot) {
    Map<Long, String> answers = new HashMap<>();
    Map<Long, Boolean> correct = new HashMap<>();
    jdbc.query("select question_id, answer_text, is_correct from tp_attempt_answers where attempt_id=?",
        (RowCallbackHandler) rs -> {
          answers.put(rs.getLong(1), rs.getString(2));
          correct.put(rs.getLong(1), rs.getObject(3, Boolean.class));
        }, attemptId);
    Map<Long, Integer> marks = new HashMap<>();
    Map<Long, String> notes = new HashMap<>();
    jdbc.query("select question_id, new_points, reason from tp_attempt_question_marks where attempt_id=? order by mark_id",
        (RowCallbackHandler) rs -> {
          marks.put(rs.getLong(1), rs.getObject(2, Integer.class));
          if (rs.getString(3) != null) notes.put(rs.getLong(1), rs.getString(3));
        }, attemptId);
    List<Map<String, Object>> items = new ArrayList<>();
    int right = 0, total = 0, score = 0, max = 0;
    boolean scored = true;
    for (var q : snapshot.questions()) {
      int points = q.points() == null ? 0 : q.points();
      max += points;
      Integer awarded = marks.get(q.id());
      boolean auto = Boolean.TRUE.equals(q.autoScore());
      if (!auto && awarded == null) {
        scored = false;
        continue;
      }
      total++;
      boolean ok = awarded != null ? awarded >= points && points > 0 : Boolean.TRUE.equals(correct.get(q.id()));
      score += awarded != null ? awarded : ok ? points : 0;
      if (ok) {
        right++;
        continue;
      }
      if (items.size() >= MAX_WRONG) continue;
      String answer = answers.get(q.id());
      String tag = StudentExamAppService.topic(q.explanation());
      items.add(wrongRow(String.valueOf(q.order()), tag.isBlank() ? q.taskType() : tag,
          answer == null || answer.isBlank() ? UNANSWERED : WRONG, notes.get(q.id())));
    }
    return new Versioned(items, right, total, scored ? score : null, max);
  }

  private List<Map<String, Object>> wrongFromStored(String stored, Map<Integer, String> notes) {
    List<WrongItem> items;
    try {
      items = stored == null || stored.isBlank() ? List.of() : json.readValue(stored, WRONG_LIST);
    } catch (Exception e) {
      items = List.of();
    }
    return items.stream().limit(MAX_WRONG).map(w -> wrongRow(w.no(), w.topic(),
        EasyLessonRecordService.unanswered(w) ? UNANSWERED : WRONG, notes.get(parse(w.no())))).toList();
  }

  static Map<String, Object> wrongRow(String no, String tag, String outcome, String teacherNote) {
    var row = new LinkedHashMap<String, Object>();
    row.put("no", no);
    if (tag != null && !tag.isBlank()) row.put("tag", tag);
    row.put("outcome", outcome);
    if (teacherNote != null && !teacherNote.isBlank()) row.put("teacherNote", teacherNote);
    return row;
  }

  private static LinkedHashMap<String, Object> attempt(Long attemptId, String title, String kind, LocalDateTime submittedAt,
      Integer score, Integer max) {
    var row = new LinkedHashMap<String, Object>();
    row.put("attemptId", attemptId);
    row.put("title", title);
    row.put("kind", kind);
    row.put("kindLabel", StudentExamAdminService.KIND_LABELS.get(kind));
    row.put("submittedAt", str(submittedAt));
    if (score != null) row.put("score", score + (max == null ? "" : "/" + max));
    return row;
  }

  private String kindOf(String examCode) {
    return exams.findByExamCode(examCode).map(e -> e.getKind()).orElse(TestPrepService.KIND_NAESIN);
  }

  private static Integer parse(String no) {
    try {
      return no == null ? null : Integer.valueOf(no.strip());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private static String str(LocalDateTime t) {
    return t == null ? null : t.withNano(0).toString();
  }
}
