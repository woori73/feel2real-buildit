package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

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
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "CODI_AGENT_TEST_URL", matches = "jdbc:mysql://(127\\.0\\.0\\.1|localhost):[0-9]+/codi_agent_[^?]+.*")
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "spring.datasource.url=${CODI_AGENT_TEST_URL}",
    "spring.datasource.username=${CODI_ONBOARDING_TEST_USER:f2r_test}",
    "spring.datasource.password=${CODI_ONBOARDING_TEST_PASSWORD:isolated_test_password}",
    "spring.flyway.locations=classpath:db/migration"
})
class CodiAbsenceScheduleMySqlTest {
  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyStudentRepository students;
  @Autowired EasyAttendanceEventRepository events;
  @Autowired UserRepository users;
  @Autowired AcademyRepository academies;
  @Autowired CodiAbsenceScheduleRepository schedules;

  @Test void givenAnExistingSchedule_whenRescheduledAndDelivered_thenUpdateOneRowAndAdvanceDueTime() {
    var academy = academy();
    var user = academy.getTutor();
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

  @Test void givenClosedApp_whenTimerReachesNine_thenReopeningReadsStoredReport() {
    var time = new AtomicReference<>(Instant.parse("2026-12-06T23:59:59Z"));
    var app = mock(CodiAppAccess.class);
    var allowed = mock(EasyTutorAccessService.class);
    var service = new CodiScheduledAbsences(app,users,allowed,events,schedules,time::get);
    var academy = academy();
    long id = academy.getAcademyId();
    ReflectionTestUtils.setField(service,"demoAcademy",id);
    var user = academy.getTutor();
    var owner = new AuthenticatedPrincipal(user.getUserId(),user.getLoginId(),"TUTOR");
    when(app.requireAcademy(owner)).thenReturn(id);
    when(app.enabledAcademy(owner)).thenReturn(id);
    var business = business();
    when(allowed.allowedBusinesses(owner.forCodiAcademy(id))).thenReturn(List.of(EasyBusinessResponse.from(business)));
    absent(business,student("가명 학생"),LocalDateTime.parse("2026-12-07T08:59"));
    service.apply(owner,id,JsonMapper.builder().build().createObjectNode().put("action","SET").put("time","09:00"));
    var timer = new CodiAbsenceTimer(service);
    timer.tick();
    assertThat(service.status(owner).getFirst().absentCount()).isNull();
    time.set(Instant.parse("2026-12-07T00:00:00Z"));
    timer.tick();
    assertThat(service.status(owner).getFirst()).isEqualTo(new CodiScheduledAbsences.View("09:00",
        LocalDateTime.parse("2026-12-08T09:00"), LocalDateTime.parse("2026-12-07T09:00"),1));
  }

  private Academy academy() {
    String key = "demo-" + UUID.randomUUID().toString().substring(0,8);
    var user = users.save(User.builder().loginId(key).name("시연 원장").nickname(key).password("fixture")
        .email(key+"@example.invalid").role(Role.TUTOR).build());
    return academies.saveAndFlush(Academy.builder().tutor(user).name("가명 학원").slug(key).handle(key)
        .logoStorageKey("fixtures/demo-logo").intro("예약 알림을 검증하는 가명 학원입니다.").build());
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
