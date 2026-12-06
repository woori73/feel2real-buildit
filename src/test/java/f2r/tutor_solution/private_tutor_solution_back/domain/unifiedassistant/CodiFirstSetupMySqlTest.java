package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.dto.CreateTutorRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.UserService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {
    "server.address=127.0.0.1", "server.port=18176", "app.jwt.secret=12345678901234567890123456789012",
    "spring.datasource.url=${CODI_ONBOARDING_TEST_URL:jdbc:mysql://127.0.0.1:3318/f2r_studio_test}",
    "spring.datasource.username=${CODI_ONBOARDING_TEST_USER:f2r_test}", "spring.datasource.password=${CODI_ONBOARDING_TEST_PASSWORD:isolated_test_password}",
    "spring.flyway.locations=classpath:db/migration", "app.jwt.secure-cookie=false",
    "app.security.admin-session-binding.enabled=false", "buildit.unified-assistant.allowed-origins=http://127.0.0.1:18176"
})
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class CodiFirstSetupMySqlTest {
  @Autowired UserService users;
  @Autowired AcademyRepository academies;
  @Autowired JdbcTemplate db;
  @Autowired CodiAppAccess access;
  @Autowired JwtTokenProvider tokens;
  @Autowired CodiFirstSetup setup;
  @Autowired EasyAttendanceService attendance;
  @Autowired EasyStudentRepository students;
  @Autowired CoordinatorService coordinator;
  @Autowired CoordIdentityRepository identities;
  @MockitoBean AcademyAssistantAdapter externalAcademy;

  @Test void givenTwoOwnersAndMissingLink_whenSettingUpInTheBrowser_thenOnlyOwnStudentsAndAttendanceDraftAreVisible() throws Exception {
    // given: isolated test DB. Only the external AcademyCraft owner lookup is replaced.
    var owner = signup("새봄 영어교실");
    var other = signup("다른 시험 학원");
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    long away = academies.findByTutor_UserId(other.userId()).orElseThrow().getAcademyId();
    ReflectionTestUtils.setField(access, "academyIds", Set.of(academy, away));
    when(externalAcademy.codiOwnerAcademyId(any())).thenAnswer(call -> {
      AuthenticatedPrincipal p = call.getArgument(0);
      return p.userId().equals(owner.userId()) ? academy : away;
    });
    db.update("DELETE FROM academy_easy_business_links WHERE academy_id=?", academy);
    db.update("DELETE FROM easy_businesses WHERE code=?", "ACADEMY-" + academy);
    var folder = Path.of("build/verification/codi-first-setup").toAbsolutePath();
    Files.createDirectories(folder);
    var excel = folder.resolve("synthetic.xlsx");
    try (var book = new XSSFWorkbook(); var out = Files.newOutputStream(excel)) {
      var sheet = book.createSheet("학생");
      String[][] values = {{"학생명","학년","반","월 수강료"}, {"호준","2","기초반","250000"}, {"연습생","3","기초반","200000"}, {"","25","",""}};
      for (int n=0;n<values.length;n++) {
        var row = sheet.createRow(n);
        for (int col=0;col<values[n].length;col++) row.createCell(col).setCellValue(values[n][col]);
      }
      book.write(out);
    }
    // when: the browser drives the production page, API and MySQL. Tokens stay in the child process environment.
    var process = new ProcessBuilder("node", "e2e/unified-assistant/first-setup-browser.cjs");
    process.environment().put("SETUP_OWNER_TOKEN", tokens.issue(owner.userId(), owner.loginId(), owner.role()));
    process.environment().put("SETUP_OTHER_TOKEN", tokens.issue(other.userId(), other.loginId(), other.role()));
    process.environment().put("SETUP_EVIDENCE",folder.toString());
    var browser = process.redirectErrorStream(true).redirectOutput(folder.resolve("browser.log").toFile()).start();
    if (!browser.waitFor(180, TimeUnit.SECONDS)) browser.destroyForcibly();
    assertThat(browser.exitValue()).as("browser flow: %s", Files.readString(folder.resolve("browser.log"))).isZero();

    // then: a single link was provisioned, the receiving account is saved and withdrawal retained the student.
    var biz = db.queryForList("SELECT business_id FROM academy_easy_business_links WHERE academy_id=?", Long.class, academy);
    assertThat(biz).hasSize(1);
    assertThat(db.queryForObject("SELECT billing_bank_name FROM easy_businesses WHERE business_id=?", String.class, biz.getFirst())).isEqualTo("시험은행");
    assertThat(db.queryForObject("""
        SELECT s.status FROM easy_students s JOIN easy_class_members m USING(student_id) JOIN easy_classes c USING(class_id)
        WHERE c.business_id=? AND s.name='연습생'
        """, String.class,biz.getFirst())).isEqualTo("WITHDRAWN");
  }

  @Test void givenLegacyWithdrawals_whenConfirmingCleanup_thenOnlyOwnAssignmentsAreReleasedWithoutLosingHistory() {
    var owner = signup("묶음 정리 시험 학원");
    var other = signup("묶음 정리 다른 학원");
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    long away = academies.findByTutor_UserId(other.userId()).orElseThrow().getAcademyId();
    var scoped = owner.forCodiAcademy(academy);
    var otherScoped = other.forCodiAcademy(away);
    when(externalAcademy.codiOwnerAcademyId(scoped)).thenReturn(academy);
    when(externalAcademy.codiOwnerAcademyId(otherScoped)).thenReturn(away);
    setup.saveProfile(scoped, new CodiFirstSetup.Profile("묶음 정리 시험 학원", null));
    setup.saveProfile(otherScoped, new CodiFirstSetup.Profile("묶음 정리 다른 학원", null));
    long bid = db.queryForObject("SELECT business_id FROM academy_easy_business_links WHERE academy_id=?", Long.class, academy);
    long otherBid = db.queryForObject("SELECT business_id FROM academy_easy_business_links WHERE academy_id=?", Long.class, away);
    var form = new EasyAttendanceService.ClassForm("시험용 진행표 전체", null, null, List.of(), null, null, null, null);
    var clazz = attendance.createClass(bid, form);
    var otherClass = attendance.createClass(otherBid, form);
    var name = "출결후보" + UUID.randomUUID().toString().substring(0, 8);
    var enrolled = students.save(EasyStudent.builder().name(name).grade((byte) 2).monthlyFee(250000L).build());
    var withdrawn = students.save(EasyStudent.builder().name(name).grade((byte) 3).monthlyFee(250000L).build());
    LocalDate today = LocalDate.now(KstTime.ZONE);
    attendance.assign(bid, clazz.classId(), enrolled.getStudentId());
    attendance.assign(bid, clazz.classId(), withdrawn.getStudentId());
    attendance.assign(otherBid, otherClass.classId(), withdrawn.getStudentId());
    var prior = attendance.record(bid, new EasyAttendanceService.RecordForm(clazz.classId(), withdrawn.getStudentId(),
        "CHECK_IN", today + "T14:00", null));
    String month = YearMonth.from(today).toString();
    db.update("""
        INSERT INTO easy_tuition_payments (business_id, student_id, target_month, billed_amount, paid_amount)
        VALUES (?, ?, ?, 250000, 250000)
        """, bid, withdrawn.getStudentId(), month);
    db.update("UPDATE easy_students SET status='WITHDRAWN' WHERE student_id=?", withdrawn.getStudentId());

    assertThat(setup.details(scoped).classes()).extracting(EasyAttendanceService.ClassView::memberCount).containsExactly(1);
    assertThat(attendance.members(bid, clazz.classId())).extracting(EasyAttendanceService.MemberView::studentId)
        .containsExactly(enrolled.getStudentId());
    var matches = (List<?>) coordinator.searchStudents(scoped, bid, name).get("matches");
    assertThat(matches).singleElement().satisfies(match ->
        assertThat(((Map<?, ?>) match).get("studentId")).isEqualTo(enrolled.getStudentId()));
    assertThat(identities.monthlyRoster(bid, month, LocalDateTime.now()))
        .extracting(CoordIdentityRepository.MonthlyRow::getStudentId).containsExactly(enrolled.getStudentId());

    var preview = setup.previewWithdrawnCleanup(scoped);
    assertThat(preview.students()).extracting(CodiFirstSetup.WithdrawnStudent::studentId).containsExactly(withdrawn.getStudentId());
    assertThat(preview.assignmentCount()).isOne();
    assertThatThrownBy(() -> setup.confirmWithdrawnCleanup(otherScoped, preview.planHash())).isInstanceOf(IllegalStateException.class);
    assertThat(setup.previewWithdrawnCleanup(scoped)).isEqualTo(preview);
    db.update("UPDATE easy_students SET status='ENROLLED' WHERE student_id=?", withdrawn.getStudentId());
    assertThatThrownBy(() -> setup.confirmWithdrawnCleanup(scoped, preview.planHash())).isInstanceOf(IllegalStateException.class);
    assertThat(attendance.members(bid, clazz.classId())).hasSize(2);
    db.update("UPDATE easy_students SET status='WITHDRAWN' WHERE student_id=?", withdrawn.getStudentId());
    assertThat(setup.confirmWithdrawnCleanup(scoped, setup.previewWithdrawnCleanup(scoped).planHash())).isOne();
    assertThat(setup.previewWithdrawnCleanup(scoped).students()).isEmpty();
    assertThatThrownBy(() -> setup.confirmWithdrawnCleanup(scoped, preview.planHash())).isInstanceOf(IllegalStateException.class);
    assertThat(setup.previewWithdrawnCleanup(otherScoped).assignmentCount()).isOne();

    assertThat(db.queryForMap("SELECT release_reason, updated_by FROM easy_class_members WHERE class_id=? AND student_id=?",
        clazz.classId(), withdrawn.getStudentId())).containsEntry("release_reason", "WITHDRAWN").containsEntry("updated_by", owner.loginId());
    assertThat(attendance.studentHistory(bid, withdrawn.getStudentId())).containsExactly(prior);
    assertThat(attendance.sheet(bid, clazz.classId(), today)).anySatisfy(row -> {
      assertThat(row.canRecord()).isFalse();
      assertThat(row.events()).containsExactly(prior);
    });
    assertThat(db.queryForObject("SELECT paid_amount FROM easy_tuition_payments WHERE business_id=? AND student_id=? AND target_month=?",
        Long.class, bid, withdrawn.getStudentId(), month)).isEqualTo(250000L);
  }

  private AuthenticatedPrincipal signup(String name) {
    String login = "setup" + UUID.randomUUID().toString().substring(0,8);
    var u = users.createTutor(new CreateTutorRequest(login, "sample-Test-123", "시험원장",login, login+"@example.test",null,name));
    return new AuthenticatedPrincipal(u.userId(),login,"TUTOR");
  }
}
