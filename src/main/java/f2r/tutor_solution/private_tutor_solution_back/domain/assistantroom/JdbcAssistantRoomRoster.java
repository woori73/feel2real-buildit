package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneStudentNames;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 원장 계정의 학원(academies.tutor_user_id)마다 휴대폰 개인정보 확인과 같은 학생 명단({@link PhoneStudentNames},
 * f2r_student_search와 같은 기록 근거)을 모은다. 명단 근거를 새로 만들지 않고 그대로 쓴다.
 */
@Component
class JdbcAssistantRoomRoster implements AssistantRoomRoster {
  private final JdbcTemplate db;
  private final PhoneStudentNames students;

  JdbcAssistantRoomRoster(JdbcTemplate db, PhoneStudentNames students) {
    this.db = db;
    this.students = students;
  }

  @Override
  public List<String> names(long ownerUserId) {
    var academies = db.queryForList("SELECT academy_id FROM academies WHERE tutor_user_id=?", Long.class, ownerUserId);
    return academies.stream().flatMap(id -> {
      var names = students.names(id);
      if (names == null) throw new IllegalStateException("roster_unknown");
      return names.stream();
    }).distinct().toList();
  }
}
