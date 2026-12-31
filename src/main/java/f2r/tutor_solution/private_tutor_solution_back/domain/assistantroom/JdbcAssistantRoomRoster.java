package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneStudentNames;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 원장 계정의 학원(academies.tutor_user_id)마다 휴대폰 개인정보 확인과 같은 학생 명단({@link PhoneStudentNames},
 * f2r_student_search와 같은 기록 근거)을 모은다. 명단 근거를 새로 만들지 않고 그대로 쓴다.
 * 운영자(ADMIN)는 학원을 갖지 않고 모든 사업체를 보므로 출결부 학생 모두의 이름을 가린다(2026-12-25 비서방에 재원생 이름이 그대로 보임).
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
    // 원장 본인 이름도 가린다(2026-12-15 원장: 비서방 글에 내 이름이 그대로 올라감).
    var own = db.queryForList("SELECT name FROM users WHERE user_id=?", String.class, ownerUserId);
    var everyone = db.queryForList("SELECT s.name FROM easy_students s JOIN users u ON u.user_id=? AND u.role='ADMIN'",
        String.class, ownerUserId);
    var known = java.util.stream.Stream.concat(own.stream(), everyone.stream()).filter(java.util.Objects::nonNull);
    return java.util.stream.Stream.concat(known, academies.stream().flatMap(id -> {
      var names = students.names(id);
      if (names == null) throw new IllegalStateException("roster_unknown");
      return names.stream();
    })).distinct().toList();
  }
}
