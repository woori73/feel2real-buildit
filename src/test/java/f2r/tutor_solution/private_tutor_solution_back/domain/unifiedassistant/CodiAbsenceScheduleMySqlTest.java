package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {"app.jwt.secret=12345678901234567890123456789012","app.jwt.expiration-seconds=86400"})
class CodiAbsenceScheduleMySqlTest {
  @Autowired UserRepository users;
  @Autowired AcademyRepository academies;
  @Autowired CodiAbsenceScheduleRepository schedules;

  @Test void givenAnExistingSchedule_whenRescheduledAndDelivered_thenUpdateOneRowAndAdvanceDueTime() {
    String key = "demo-" + UUID.randomUUID().toString().substring(0,8);
    var user = users.save(User.builder().loginId(key).name("시연 원장").nickname(key).password("fixture")
        .email(key+"@example.invalid").role(Role.TUTOR).build());
    var academy = academies.saveAndFlush(Academy.builder().tutor(user).name("가명 학원").slug(key).handle(key).build());
    long owner = user.getUserId(), school = academy.getAcademyId();
    var nine = LocalDateTime.parse("2026-12-07T09:00");
    schedules.schedule(owner,school,540,nine);
    schedules.schedule(owner,school,550,nine.plusMinutes(10));
    assertThat(schedules.due(school,nine)).isEmpty();
    var due = schedules.due(school,nine.plusMinutes(10));
    assertThat(due).hasSize(1);
    var row = schedules.lock(due.getFirst()).orElseThrow();
    row.report(nine.plusMinutes(10),0);
    schedules.flush();
    assertThat(schedules.due(school,nine.plusMinutes(11))).isEmpty();
    assertThat(schedules.findByOwnerIdAndAcademyId(owner,school).orElseThrow().getAbsentCount()).isZero();
    schedules.deleteByOwnerIdAndAcademyId(owner,school);
    assertThat(schedules.findByOwnerIdAndAcademyId(owner,school)).isEmpty();
  }
}
