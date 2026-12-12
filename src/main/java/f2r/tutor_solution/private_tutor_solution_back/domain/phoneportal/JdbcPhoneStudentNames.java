package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 학원에 연결된 사업체마다 학생부 명단(f2r_student_search와 같은 기록 근거)의 이름을 모은다. */
@Component
class JdbcPhoneStudentNames implements PhoneStudentNames {
  private final JdbcTemplate db;
  private final CoordIdentityRepository roster;

  JdbcPhoneStudentNames(JdbcTemplate db, CoordIdentityRepository roster) {
    this.db = db;
    this.roster = roster;
  }

  @Override
  public List<String> names(long academyId) {
    var businesses = db.queryForList("SELECT business_id FROM academy_easy_business_links WHERE academy_id=?", Long.class,
        academyId);
    return businesses.stream().flatMap(bid -> roster.linkedNames(bid).stream())
        .filter(name -> name != null && !name.isBlank()).distinct().toList();
  }
}
