package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.util.Set;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Bounds student writes for the isolated December demo, including after a rollback to Claude. */
@Component
public class CodiStagingStudentWrites {
  private static final Set<String> ACADEMY_DEMO_TOOLS =
      Set.of("academy_homepage_draft", "f2r_lecture_request", "f2r_pc_task_request");
  private static final Set<String> STUDENT_JOBS =
      Set.of("ATTENDANCE", "TUITION_BILL", "TUITION_PAY", "GRADING_RECORD", "LESSON_RECORD", "STUDENT_FEE", "STUDENT_UPDATE");
  private final long studentId;
  private final JdbcTemplate db;
  private final ObjectMapper json;

  CodiStagingStudentWrites(Environment env, JdbcTemplate db, ObjectMapper json) {
    studentId = env.matchesProfiles("codi-staging") && !env.matchesProfiles("prd")
        ? env.getProperty("codi.staging-write-student-id", Long.class, 0L) : 0;
    this.db = db;
    this.json = json;
  }

  public long studentId() { return studentId; }

  public void checkTool(long owner, String tool, JsonNode args) {
    if (studentId <= 0 || ACADEMY_DEMO_TOOLS.contains(tool)) return;
    switch (tool) {
      case "f2r_confirm" -> checkApproval(owner, args);
      case "f2r_attendance_mark", "f2r_record_change", "f2r_weakness_save", "f2r_student_change" -> {
        requireStudent(args.path("studentId").asLong());
        if ("f2r_student_change".equals(tool) && !"UPDATE".equalsIgnoreCase(args.path("action").asText())) throw denied();
        if (args.hasNonNull("gradingId"))
          requireLinked("SELECT student_id FROM easy_grading_records WHERE grading_id=?", args.path("gradingId").asLong());
        if (args.hasNonNull("lessonRecordId"))
          requireLinked("SELECT student_id FROM easy_lesson_records WHERE lesson_record_id=?", args.path("lessonRecordId").asLong());
      }
      case "f2r_grading_save" ->
          requireLinked("SELECT student_id FROM easy_grading_records WHERE grading_id=?", args.path("gradingId").asLong());
      case "f2r_tuition_change" -> {
        if (args.hasNonNull("paymentId"))
          requireLinked("SELECT student_id FROM easy_tuition_payments WHERE payment_id=?", args.path("paymentId").asLong());
        if (args.hasNonNull("studentId") || !args.hasNonNull("paymentId")) requireStudent(args.path("studentId").asLong());
      }
      default -> throw denied();
    }
  }

  private void checkApproval(long owner, JsonNode args) {
    if (args.path("jobId").asText().length() != 36 || args.path("planHash").asText().length() != 64) throw denied();
    var scope = db.query(
        "SELECT kind,plan_json FROM coord_jobs WHERE job_id=? AND user_id=? AND plan_hash=?",
        (row, index) -> new Approval(row.getString(1), json.readTree(row.getString(2)).path("studentId").asLong()),
        args.path("jobId").asText(), owner, args.path("planHash").asText());
    if (scope.size() != 1 || !STUDENT_JOBS.contains(scope.getFirst().kind())) throw denied();
    requireStudent(scope.getFirst().student());
  }

  private record Approval(String kind, long student) {}

  private void requireLinked(String sql, long id) {
    var target = db.query(sql, (row, index) -> row.getLong(1), id);
    if (target.size() != 1) throw denied();
    requireStudent(target.getFirst());
  }

  private void requireStudent(long id) {
    if (id != studentId) throw denied();
  }

  private static ResponseStatusException denied() {
    return new ResponseStatusException(HttpStatus.FORBIDDEN, "스테이징 쓰기는 지정한 가명 시험 학생만 가능합니다.");
  }
}
