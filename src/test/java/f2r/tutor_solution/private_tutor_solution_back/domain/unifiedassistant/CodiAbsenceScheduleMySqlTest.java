package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.*;
import java.time.LocalDateTime;
import java.util.List;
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
  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyStudentRepository students;
  @Autowired EasyAttendanceEventRepository events;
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

  @Test void givenDuplicateCorrectedFutureAndOtherAcademyAbsences_whenCounting_thenOnlyCurrentStudentsAreCounted() {
    var now = LocalDateTime.parse("2026-12-07T09:00");
    var business = business();
    var other = business();
    var present = student("가명 하나");
    var excluded = student("가명 둘");
    absent(business,present,now.minusMinutes(2));
    absent(business,present,now);
    absent(business,excluded,now).supersede();
    absent(business,excluded,now.plusMinutes(1));
    absent(other,excluded,now);
    events.flush();
    assertThat(events.countAbsentStudents(List.of(business.getBusinessId()),now.toLocalDate(),now)).isOne();
  }

  private EasyAttendanceEvent absent(EasyBusiness business, EasyStudent student, LocalDateTime time) {
    return events.save(EasyAttendanceEvent.builder().business(business).student(student)
        .occurredAt(time).eventType(EasyAttendanceEvent.Type.ABSENT).build());
  }

  private EasyStudent student(String name) {
    return students.save(EasyStudent.builder().name(name).grade((byte)0).status(EasyStudentStatus.ENROLLED).build());
  }

  private EasyBusiness business() {
    return businesses.save(EasyBusiness.builder().code("QA"+UUID.randomUUID().toString().substring(0,8))
        .name("시연 사업체").active(true).sortOrder(99).build());
  }
}
