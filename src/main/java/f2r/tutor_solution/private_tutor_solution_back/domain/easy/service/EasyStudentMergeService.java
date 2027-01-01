package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 두 번 등록된 학생 합치기: 중복 학생의 기록을 남길 학생으로 모두 옮긴 뒤 중복 학생을 지운다.
 * 한 트랜잭션이라 겹치는 기록(같은 달 수납, 같은 시험 배정 등)이 있으면 아무것도 바뀌지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EasyStudentMergeService {

  /** 학생 번호({@code student_id})를 담는 표. 새 표를 만들면 여기에도 넣는다(MySQL 테스트가 빠진 표를 잡는다). */
  static final List<String> TABLES = List.of(
      "easy_tuition_payments", "easy_class_members", "easy_attendance_events", "easy_student_weekday_schedules",
      "easy_lesson_records", "easy_grading_records", "easy_student_weakness_notes", "student_app_codes",
      "student_exam_assignments", "student_exam_results", "easy_worksheet_assignments", "enrolled_signup_approvals",
      "tp_exam_assignment_students", "student_invite_links", "student_codi_profiles", "student_codi_push",
      "student_practice_tries", "student_codi_messages", "student_practice_opens", "easy_textbook_students",
      "member_students", "academy_student_links", "student_mirror_goals", "student_sheet_marks");

  /** 설정 성격의 표: 남길 학생에게 같은 항목이 있으면 중복 학생의 것은 버린다. 값은 항목을 가리는 열. */
  private static final Map<String, String> SETTINGS = Map.of(
      "easy_student_weekday_schedules", "business_id",
      "tp_exam_assignment_students", "assignment_id",
      "student_invite_links", "batch_id",
      "student_codi_profiles", "business_id",
      "student_practice_opens", "business_id, unit",
      "easy_textbook_students", "textbook_id",
      "student_mirror_goals", "business_id, kind, subject",
      "student_sheet_marks", "business_id, item_id, marked_on",
      "enrolled_signup_approvals", "student_id * 0");

  private final JdbcTemplate jdbc;

  public record Result(Long studentId, Long removedStudentId, Map<String, Integer> moved) {}

  @Transactional
  public Result merge(Long keepId, Long removeId) {
    if (removeId == null || Objects.equals(keepId, removeId)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "서로 다른 학생 두 명이 필요합니다.");
    }
    String keepName = name(keepId);
    if (!keepName.equals(name(removeId))) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "이름이 같은 학생만 합칠 수 있습니다.");
    }

    SETTINGS.forEach((table, key) -> jdbc.update("DELETE FROM " + table + " WHERE student_id = ? AND (" + key
        + ") IN (SELECT * FROM (SELECT " + key + " FROM " + table + " WHERE student_id = ?) kept)", removeId, keepId));
    // 같은 반에 둘 다 배정돼 있으면 중복 학생의 현재 배정은 버린다.
    jdbc.update("DELETE FROM easy_class_members WHERE student_id = ? AND released_on IS NULL AND class_id IN "
        + "(SELECT * FROM (SELECT class_id FROM easy_class_members WHERE student_id = ? AND released_on IS NULL) kept)",
        removeId, keepId);

    Map<String, Integer> moved = new LinkedHashMap<>();
    for (String table : TABLES) {
      try {
        int rows = jdbc.update("UPDATE " + table + " SET student_id = ? WHERE student_id = ?", keepId, removeId);
        if (rows > 0) moved.put(table, rows);
      } catch (DuplicateKeyException e) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
            "두 기록에 겹치는 항목이 있어 합치지 않았습니다(" + table + "). 아무것도 바뀌지 않았습니다.");
      }
    }
    // 학생 앱 응시의 주인은 -학생번호다.
    int attempts = jdbc.update("UPDATE tp_attempts SET user_id = ? WHERE user_id = ?", -keepId, -removeId);
    if (attempts > 0) moved.put("tp_attempts", attempts);

    fillBlanks(keepId, removeId);
    jdbc.update("DELETE FROM easy_students WHERE student_id = ?", removeId);
    log.info("학생 합치기: {} <- {} (삭제), 옮긴 기록 {}", keepId, removeId, moved);
    return new Result(keepId, removeId, moved);
  }

  private String name(Long studentId) {
    return jdbc.queryForList("SELECT name FROM easy_students WHERE student_id = ? FOR UPDATE", String.class, studentId)
        .stream().findFirst().map(String::strip)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "학생을 찾을 수 없습니다: " + studentId));
  }

  /** 남길 학생에게 비어 있는 값만 중복 학생에게서 채운다. */
  private void fillBlanks(Long keepId, Long removeId) {
    Map<String, Object> from = jdbc.queryForMap("SELECT * FROM easy_students WHERE student_id = ?", removeId);
    Map<String, Object> to = jdbc.queryForMap("SELECT * FROM easy_students WHERE student_id = ?", keepId);
    for (String column : List.of("school", "phone", "monthly_fee", "enrolled_on")) {
      if (blank(to.get(column)) && !blank(from.get(column))) set(keepId, column, from.get(column));
    }
    if (blank(to.get("grade")) || ((Number) to.get("grade")).intValue() == 0) {
      if (from.get("grade") != null) set(keepId, "grade", from.get("grade"));
    }
    if (blank(to.get("parent_phone")) && to.get("parent_phone_enc") == null) {
      for (String column : List.of("parent_phone", "parent_phone_enc", "parent_phone_last4", "parent_phone_hash",
          "parent_phone_source", "parent_phone_consent", "parent_phone_consent_at", "parent_phone_updated_at")) {
        set(keepId, column, from.get(column));
      }
    }
  }

  private void set(Long studentId, String column, Object value) {
    jdbc.update("UPDATE easy_students SET " + column + " = ? WHERE student_id = ?", value, studentId);
  }

  private static boolean blank(Object value) {
    return value == null || value instanceof String s && s.isBlank();
  }
}
