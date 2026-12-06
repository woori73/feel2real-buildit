package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

@Component
public class CoordStudentImport implements CoordActions {
  static final String KIND = "STUDENT_IMPORT";
  private static final Set<String> FIELDS = Set.of("name", "school", "grade", "enrolledOn", "className", "monthlyFee", "memo");
  private final EasyStudentRepository students;
  private final CoordStudentIdentity identities;
  private final EasyAttendanceService attendance;
  private final JdbcTemplate db;

  CoordStudentImport(EasyStudentRepository students, CoordStudentIdentity identities,
      EasyAttendanceService attendance, JdbcTemplate db) {
    this.students = students;
    this.identities = identities;
    this.attendance = attendance;
    this.db = db;
  }

  public Set<String> areas() { return Set.of(KIND); }
  public Set<String> kinds() { return Set.of(KIND); }

  private record Match(String name, int grade) {
    Match {
      name = name.toLowerCase(Locale.ROOT);
    }
  }

  private Set<Match> existing(Long bid, Collection<String> names) {
    if (names.isEmpty()) return Set.of();
    var peers = students.findByNameIn(names);
    var linked = identities.classes(bid, peers.stream().map(EasyStudent::getStudentId).toList(), true);
    Set<Match> matches = new HashSet<>();
    for (var peer : peers) {
      if (linked.containsKey(peer.getStudentId())) matches.add(new Match(peer.getName(), peer.getGrade()));
    }
    return matches;
  }

  private static String text(JsonNode row, String key) {
    return row.path(key).isTextual() ? row.get(key).asText().strip() : "";
  }

  private static String problem(JsonNode row, String name, int occurrences) {
    if (!row.isObject()) return "행 형식을 확인해 주세요.";
    if (name.isEmpty()) return "이름을 확인해 주세요.";
    if (occurrences > 1) return "명단에 같은 이름이 두 번 이상 있습니다.";
    for (var field : List.of("name", "school", "className", "memo", "enrolledOn")) {
      if (row.hasNonNull(field) && !row.get(field).isTextual()) return "문자 입력 형식을 확인해 주세요.";
    }
    if (name.length() > 30 || text(row, "school").length() > 100 || text(row, "className").length() > 60
        || text(row, "memo").length() > 500) return "입력 길이를 확인해 주세요.";
    var grade = row.path("grade");
    if (row.hasNonNull("grade") && (!grade.isIntegralNumber() || !grade.canConvertToInt()
        || grade.intValue() < 0 || grade.intValue() > 12)) return "학년은 0~12 사이 정수입니다.";
    var fee = row.path("monthlyFee");
    if (row.hasNonNull("monthlyFee") && (!fee.isIntegralNumber() || !fee.canConvertToLong() || fee.longValue() < 0))
      return "기본 수강료는 0 이상의 원 단위 정수입니다.";
    if (!text(row, "enrolledOn").isEmpty()) {
      try {
        LocalDate date = LocalDate.parse(text(row, "enrolledOn"));
        if (date.getYear() < 1000 || date.getYear() > 9999) return "등록일을 확인해 주세요.";
      } catch (DateTimeParseException ex) { return "등록일을 확인해 주세요."; }
    }
    return null;
  }

  static JsonNode checkedRows(JsonNode args) {
    JsonNode rows = args.path("rows");
    if (!rows.isArray() || rows.isEmpty() || rows.size() > 100)
      throw new IllegalArgumentException("명단은 한 번에 1~100행입니다. 100행을 넘으면 나눠 주세요.");
    for (var row : rows) {
      if (row.isObject() && !FIELDS.containsAll(row.propertyNames()))
        throw new IllegalArgumentException("연락처 등 지원하지 않는 열을 제외해 주세요.");
    }
    return rows;
  }

  @Override
  public Draft prepare(String area, Long bid, String action, JsonNode args) {
    JsonNode rows = checkedRows(args);
    Map<String, Integer> occurrences = new HashMap<>();
    for (var row : rows) occurrences.merge(text(row, "name").toLowerCase(Locale.ROOT), 1, Integer::sum);
    var matches = existing(bid, occurrences.keySet());
    List<Map<String, Object>> preview = new ArrayList<>();
    List<Map<String, Object>> newRows = new ArrayList<>();
    int assignments = 0, fees = 0;
    for (var row : rows) {
      String name = text(row, "name");
      String reason = problem(row, name, occurrences.get(name.toLowerCase(Locale.ROOT)));
      String status;
      if (reason != null) status = "CHECK";
      else if (matches.contains(new Match(name, row.path("grade").asInt(0)))) status = "EXISTS";
      else {
        status = "NEW";
        Map<String, Object> normalized = new LinkedHashMap<>();
        for (var field : List.of("name", "school", "enrolledOn", "className", "memo")) {
          if (row.hasNonNull(field)) normalized.put(field, text(row, field));
        }
        if (row.hasNonNull("grade")) normalized.put("grade", row.get("grade").intValue());
        if (row.hasNonNull("monthlyFee")) normalized.put("monthlyFee", row.get("monthlyFee").longValue());
        newRows.add(normalized);
        if (!text(row, "className").isEmpty()) assignments++;
        if (row.hasNonNull("monthlyFee")) fees++;
      }
      Map<String, Object> line = new LinkedHashMap<>();
      line.put("row", preview.size() + 1);
      line.put("status", status);
      line.put("displayName", name.length() > 30 ? "○" : CoordinatorService.maskName(name));
      line.put("grade", row.path("grade").isIntegralNumber() && row.path("grade").canConvertToInt() ? row.get("grade").intValue() : null);
      line.put("className", text(row, "className").length() <= 60 ? text(row, "className") : "");
      line.put("monthlyFee", row.path("monthlyFee").isIntegralNumber() && row.path("monthlyFee").canConvertToLong()
          ? row.get("monthlyFee").longValue() : null);
      if (reason != null) line.put("reason", reason);
      preview.add(line);
    }
    String title = "새 학생 %d명 · 반 배정 %d건 · 기본 수강료 %d명".formatted(newRows.size(), assignments, fees);
    return new Draft(KIND, Map.of("newRows", newRows, "preview", preview,
        "counts", Map.of("newStudents", newRows.size(), "assignments", assignments, "monthlyFees", fees)), title, title);
  }

  @Override
  public Map<String, Object> execute(String kind, JsonNode plan) {
    long bid = plan.path("businessId").asLong();
    // Serialize imports by academy, including imports requested by different users.
    db.queryForObject("SELECT business_id FROM easy_businesses WHERE business_id=? FOR UPDATE", Long.class, bid);
    JsonNode rows = plan.path("newRows");
    var matches = existing(bid, rows.valueStream().map(row -> text(row, "name")).toList());
    List<Map<String, Long>> inserted = new ArrayList<>();
    Map<Long, String> createdClasses = new LinkedHashMap<>();
    for (var row : rows) {
      String name = text(row, "name");
      int grade = row.path("grade").asInt(0);
      if (matches.contains(new Match(name, grade)))
        throw new IllegalStateException("초안 이후 같은 학생이 등록됐습니다. 새 요청으로 명단을 다시 확인해 주세요.");
      var student = students.save(EasyStudent.builder().name(name).school(text(row, "school")).grade((byte) grade)
          .enrolledOn(text(row, "enrolledOn").isEmpty() ? null : LocalDate.parse(text(row, "enrolledOn")))
          .memo(row.hasNonNull("memo") ? text(row, "memo") : null)
          .monthlyFee(row.hasNonNull("monthlyFee") ? row.get("monthlyFee").longValue() : null).build());
      long id = student.getStudentId();
      String className = text(row, "className");
      if (className.isEmpty()) {
        attendance.updateStudentWeekdays(bid, id, new EasyAttendanceService.WeekdayForm(null, null));
        long schedule = db.queryForObject("SELECT schedule_id FROM easy_student_weekday_schedules WHERE business_id=? AND student_id=?",
            Long.class, bid, id);
        inserted.add(Map.of("student", id, "schedule", schedule));
      } else {
        var classes = db.queryForList("SELECT class_id FROM easy_classes WHERE business_id=? AND status='ACTIVE' AND name=? FOR UPDATE",
            Long.class, bid, className);
        if (classes.size() > 1) throw new IllegalStateException("같은 이름의 진행 중인 반이 여러 개입니다. 반을 확인해 주세요.");
        long classId;
        if (classes.isEmpty()) {
          classId = attendance.createClass(bid, new EasyAttendanceService.ClassForm(className, null, null, List.of(),
              null, null, null, null)).classId();
          createdClasses.put(classId, className);
        } else classId = classes.getFirst();
        attendance.assign(bid, classId, id);
        long member = db.queryForObject("SELECT member_id FROM easy_class_members WHERE student_id=? AND class_id=?",
            Long.class, id, classId);
        inserted.add(Map.of("student", id, "member", member, "class", classId));
      }
    }
    return Map.of("label", "학생 " + inserted.size() + "명 등록", "inserted", inserted, "createdClasses", createdClasses);
  }

  @Override
  public void undo(String kind, JsonNode plan, JsonNode result) {
    long bid = plan.path("businessId").asLong();
    String blocked = "학생 또는 반에 다른 기록이나 변경이 있어 일괄 등록을 되돌릴 수 없습니다.";
    try {
      int index = 0;
      for (var saved : result.path("inserted")) {
        long id = saved.get("student").longValue();
        var student = students.findLockedByStudentId(id).orElseThrow(() -> new IllegalStateException(blocked));
        var row = plan.get("newRows").get(index++);
        if (!unchanged(student, row)) throw new IllegalStateException(blocked);
        // These links either cascade on delete or do not have a student FK. All remaining references restrict deletion.
        boolean linked = db.queryForObject("""
            SELECT EXISTS (SELECT 1 FROM easy_tuition_payments WHERE student_id=?)
                OR EXISTS (SELECT 1 FROM enrolled_signup_approvals WHERE student_id=?)
                OR EXISTS (SELECT 1 FROM student_invite_links WHERE student_id=?)
            """, Boolean.class, id, id, id);
        if (linked) throw new IllegalStateException(blocked);
        int removed = saved.has("member")
            ? db.update("DELETE FROM easy_class_members WHERE member_id=? AND student_id=? AND class_id=? AND released_on IS NULL",
                saved.get("member").longValue(), id, saved.get("class").longValue())
            : db.update("DELETE FROM easy_student_weekday_schedules WHERE schedule_id=? AND student_id=? AND business_id=? AND version=0",
                saved.get("schedule").longValue(), id, bid);
        if (removed != 1) throw new IllegalStateException(blocked);
        db.update("DELETE FROM easy_students WHERE student_id=?", id);
      }
      for (var entry : result.path("createdClasses").properties()) {
        if (db.update("""
            DELETE FROM easy_classes WHERE class_id=? AND business_id=? AND BINARY name=BINARY ?
              AND status='ACTIVE' AND weekdays IS NULL AND capacity IS NULL AND room IS NULL
              AND start_time IS NULL AND end_time IS NULL AND teacher_name IS NULL AND description IS NULL
            """, Long.valueOf(entry.getKey()), bid, entry.getValue().asText()) != 1)
          throw new IllegalStateException(blocked);
      }
    } catch (DataIntegrityViolationException ex) {
      throw new IllegalStateException(blocked);
    }
  }

  private static boolean unchanged(EasyStudent student, JsonNode row) {
    return student.getName().equals(text(row, "name")) && student.getSchool().equals(text(row, "school"))
        && student.getGrade() == row.path("grade").asInt(0) && student.getPhone() == null && student.getParentPhone() == null
        && student.getStatus().name().equals("ENROLLED")
        && Objects.equals(student.getMemo(), row.hasNonNull("memo") ? text(row, "memo") : null)
        && Objects.equals(student.getEnrolledOn(), text(row, "enrolledOn").isEmpty() ? null : LocalDate.parse(text(row, "enrolledOn")))
        && Objects.equals(student.getMonthlyFee(), row.hasNonNull("monthlyFee") ? row.get("monthlyFee").longValue() : null);
  }
}
