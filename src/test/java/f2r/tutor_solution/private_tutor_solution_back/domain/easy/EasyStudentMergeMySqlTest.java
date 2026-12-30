package f2r.tutor_solution.private_tutor_solution_back.domain.easy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.ClassForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStudentMergeService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

/** 중복 학생 합치기를 실제 MySQL에서 검증한다(롤백 트랜잭션). 이름은 가짜다. */
@SpringBootTest
@Transactional
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
@DisplayName("학생 합치기 MySQL")
class EasyStudentMergeMySqlTest {

  @Autowired EasyStudentMergeService service;
  @Autowired EasyAttendanceService attendance;
  @Autowired EasyStudentRepository students;
  @Autowired EasyBusinessRepository businesses;
  @Autowired JdbcTemplate jdbc;

  @Test
  @DisplayName("given 같은 이름 두 학생 when 합치기 then 반·요일 기록이 옮겨지고 중복 학생은 삭제된다")
  void movesRecordsAndDeletesDuplicate() {
    // given
    Long biz = businesses.findAll().stream().filter(b -> "ACADEMY".equals(b.getCode())).findFirst().orElseThrow().getBusinessId();
    Long keep = student("합치기 합성학생");
    Long remove = student("합치기 합성학생");
    Long classId = attendance.createClass(biz, new ClassForm("합치기 합성반", null, null, List.of("MON"), "15:00", "16:00", null, 5)).classId();
    attendance.assign(biz, classId, keep);
    attendance.assign(biz, classId, remove);
    // when
    var result = service.merge(keep, remove);
    // then
    assertThat(result.removedStudentId()).isEqualTo(remove);
    assertThat(count("easy_students", remove)).isZero();
    assertThat(count("easy_class_members", keep)).isEqualTo(1);
  }

  @Test
  @DisplayName("given 이름이 다른 학생 when 합치기 then 거절하고 그대로 둔다")
  void rejectsDifferentNames() {
    // given
    Long keep = student("합성학생 가");
    Long remove = student("합성학생 나");
    // when / then
    assertThatThrownBy(() -> service.merge(keep, remove)).hasMessageContaining("이름이 같은");
    assertThat(count("easy_students", remove)).isEqualTo(1);
  }

  @Test
  @DisplayName("given 스키마 when student_id 열이 있는 표를 찾으면 then 모두 합치기 대상에 있다")
  void coversEveryStudentTable() {
    // given: 회원(students) 계열 표는 학원 학생 번호가 아니다
    List<String> webStudentTables = List.of("students", "conversations", "student_answers", "student_scores",
        "tutor_student_map", "learning_materials", "lesson_applications", "lms_enrollments", "easy_students");
    // when
    List<String> tables = jdbc.queryForList("SELECT c.table_name FROM information_schema.columns c "
        + "JOIN information_schema.tables t ON t.table_schema = c.table_schema AND t.table_name = c.table_name "
        + "WHERE c.table_schema = DATABASE() AND c.column_name = 'student_id' AND t.table_type = 'BASE TABLE'", String.class);
    // then
    var expected = tables.stream().map(String::toLowerCase).filter(t -> !webStudentTables.contains(t)).toList();
    var covered = (List<?>) org.springframework.test.util.ReflectionTestUtils.getField(EasyStudentMergeService.class, "TABLES");
    assertThat(covered).map(Object::toString).containsAll(expected);
  }

  private long count(String table, Long studentId) {
    return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE student_id = ?", Long.class, studentId);
  }

  private Long student(String name) {
    return students.saveAndFlush(EasyStudent.builder().name(name).grade((byte) 8).status(EasyStudentStatus.ENROLLED).build())
        .getStudentId();
  }
}
