package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class CoordGradingEvents {
  private final JdbcTemplate jdbc;
  record Saved(long gradingId, boolean reused) {}

  static String key(long businessId, long studentId, String day, String examRef) {
    // The typed reference distinguishes an exam code from an identically spelled date.
    String reference = examRef == null ? "D:" + day : "E:" + examRef;
    String tuple = businessId + "|" + studentId + "|MCP|" + reference;
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(tuple.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  Optional<Long> existing(String key) {
    return jdbc.queryForList("SELECT grading_id FROM coord_grading_events WHERE event_key = ?", Long.class, key)
        .stream().findFirst();
  }

  Saved reuseReviewed(String key, long reviewed) {
    var ids = jdbc.queryForList("SELECT grading_id FROM coord_grading_events WHERE event_key = ? FOR UPDATE", Long.class, key);
    if (ids.size() != 1 || !Long.valueOf(reviewed).equals(ids.getFirst())) {
      throw new IllegalStateException("확인한 기존 채점 기록이 변경되었습니다. 학생부에서 확인하고 새 요청을 만들어 주세요.");
    }
    return new Saved(reviewed, true);
  }

  Map<String, Object> bound(long businessId, long studentId, long gradingId) {
    // A replay may propose another lesson, class or date. Show only the row the key actually selected.
    return jdbc.queryForObject("""
        SELECT g.student_id, s.name, s.grade, l.lesson_record_id, c.class_id, c.name AS class_name,
               g.graded_on, g.subject_area
        FROM easy_grading_records g JOIN easy_students s ON s.student_id = g.student_id
        LEFT JOIN easy_lesson_records l ON l.lesson_record_id = g.lesson_record_id
                                AND l.business_id = g.business_id AND l.student_id = g.student_id
        LEFT JOIN easy_classes c ON c.class_id = l.class_id AND c.business_id = g.business_id
        WHERE g.business_id = ? AND g.student_id = ? AND g.grading_id = ? FOR SHARE""", (row, n) -> {
      var out = new LinkedHashMap<String, Object>();
      String masked = CoordinatorService.maskName(row.getString("name"));
      Integer grade = row.getObject("grade", Integer.class);
      String subject = row.getString("subject_area");
      String day = row.getObject("graded_on", java.time.LocalDate.class).toString();
      String cls = row.getString("class_name");
      out.put("studentId", row.getLong("student_id"));
      out.put("displayName", masked);
      out.put("studentGrade", grade);
      out.put("lessonRecordId", row.getObject("lesson_record_id", Long.class));
      out.put("classId", row.getObject("class_id", Long.class));
      out.put("gradedOn", day);
      out.put("subjectArea", subject);
      out.put("identitySummary", CoordGradingIdentity.describe(masked, grade, cls == null ? List.of() : List.of(cls), subject, day));
      return out;
    }, businessId, studentId, gradingId);
  }

  @Transactional
  public Saved createOnce(String key, LongSupplier create) {
    // The upsert takes an exclusive lock on this event even on a duplicate. A locking read
    // sees the winner's committed ID even if the caller already opened a REPEATABLE READ snapshot.
    jdbc.update("""
        INSERT INTO coord_grading_events (event_key) VALUES (?)
        ON DUPLICATE KEY UPDATE event_key = event_key""", key);
    Long existing = jdbc.queryForObject(
        "SELECT grading_id FROM coord_grading_events WHERE event_key = ? FOR UPDATE", Long.class, key);
    if (existing != null) return new Saved(existing, true);
    long id = create.getAsLong();
    jdbc.update("UPDATE coord_grading_events SET grading_id = ? WHERE event_key = ?", id, key);
    return new Saved(id, false);
  }
}
