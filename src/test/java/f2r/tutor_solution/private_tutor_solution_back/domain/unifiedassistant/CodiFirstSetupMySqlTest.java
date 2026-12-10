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
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiBatchAttendance;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {
    "buildit.unified-assistant.write-enabled=true", "server.address=127.0.0.1", "server.port=18176", "app.jwt.secret=12345678901234567890123456789012",
    "spring.datasource.url=${CODI_ONBOARDING_TEST_URL:jdbc:mysql://127.0.0.1:3318/f2r_studio_test}",
    "spring.datasource.username=${CODI_ONBOARDING_TEST_USER:f2r_test}", "spring.datasource.password=${CODI_ONBOARDING_TEST_PASSWORD:isolated_test_password}",
    "spring.flyway.locations=classpath:db/migration", "app.jwt.secure-cookie=false",
    "app.security.admin-session-binding.enabled=false", "buildit.unified-assistant.allowed-origins=http://127.0.0.1:18176",
    "app.mcp.enabled=true", "app.mcp.allowed-scopes=coord:draft", "app.mcp.public-base-url=http://127.0.0.1:18176",
    // 이 시험은 Claude 경로(CodiMessages)를 흉내 낸다. 운영 기본(chatgpt)과 별개로 고정한다.
    "codi.default-brain=claude"
})
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class CodiFirstSetupMySqlTest {
  @Autowired UserService users;
  @Autowired AcademyRepository academies;
  @Autowired JdbcTemplate db;
  @Autowired CodiAppAccess access;
  @Autowired JwtTokenProvider tokens;
  @Autowired CodiFirstSetup setup;
  @Autowired SocialAccountRepository socialAccounts;
  @Autowired CodiBatchAttendance batches;
  @Autowired CodiWorkAgent workAgent;
  @Autowired EasyAttendanceService attendance;
  @Autowired EasyStudentRepository students;
  @Autowired CoordinatorService coordinator;
  @Autowired CoordIdentityRepository identities;
  @MockitoBean AcademyAssistantAdapter externalAcademy;
  @MockitoBean CodiMessages messages;
  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp bridge;
  @Autowired tools.jackson.databind.ObjectMapper json;
  @MockitoBean f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AccountMailService accountMail;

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
    when(externalAcademy.context(any(AuthenticatedPrincipal.class))).thenAnswer(call -> {
      AuthenticatedPrincipal p = call.getArgument(0);
      return com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode()
          .put("role", "ACADEMY_OWNER").put("academyId", p.userId().equals(owner.userId()) ? academy : away);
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
    // Mock only the paid model transport. The browser grants access and the real engine makes a draft.
    org.mockito.stubbing.Answer<CodiMessages.Reply> attendanceDraft = invocation -> {
      var turn = invocation.<f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp.Turn>getArgument(3);
      Long business = db.queryForObject("SELECT business_id FROM academy_easy_business_links WHERE academy_id=?", Long.class, academy);
      var results = json.valueToTree(bridge.call(turn, "f2r_student_search",
          json.createObjectNode().put("businessId", business).put("query", "호○")));
      var student = results.path("matches").required(0);
      bridge.call(turn, "f2r_attendance_mark", json.createObjectNode()
          .put("requestId", UUID.randomUUID().toString())
          .put("businessId", business).put("studentId", student.path("studentId").asLong())
          .put("studentRef", student.path("studentRef").asText()).put("eventType", "CHECK_IN")
          .put("occurredAt", LocalDate.now(KstTime.ZONE) + "T16:00:00"));
      return new CodiMessages.Reply("출석 기록을 준비했습니다.", "fixture-model");
    };
    when(messages.answer(any(), org.mockito.ArgumentMatchers.eq("호준 출석"), any(), any(), any()))
        .thenAnswer(attendanceDraft);
    when(messages.answer(any(), org.mockito.ArgumentMatchers.eq("호준 출석"), any(), any(), any(), any()))
        .thenAnswer(attendanceDraft);

    // when: the browser drives the production page, API and MySQL. Tokens stay in the child process environment.
    var process = new ProcessBuilder("node", "e2e/unified-assistant/first-setup-browser.cjs");
    process.environment().put("SETUP_OWNER_TOKEN", tokens.issue(owner.userId(), owner.loginId(), owner.role()));
    process.environment().put("SETUP_OTHER_TOKEN", tokens.issue(other.userId(), other.loginId(), other.role()));
    process.environment().put("SETUP_EVIDENCE",folder.toString());
    process.environment().put("SETUP_TEST_PASSWORD", "sample-Test-123");
    CodiBrowserProcess.run(process, "first-setup", 180);

    // then: one link was provisioned, the new account waits, and the withdrawn student is retained.
    var biz = db.queryForList("SELECT business_id FROM academy_easy_business_links WHERE academy_id=?", Long.class, academy);
    assertThat(biz).hasSize(1);
    assertThat(db.queryForObject("SELECT pending_billing_bank_name FROM easy_businesses WHERE business_id=?", String.class, biz.getFirst())).isEqualTo("시험은행");
    assertThat(db.queryForObject("""
        SELECT s.status FROM easy_students s JOIN easy_class_members m USING(student_id) JOIN easy_classes c USING(class_id)
        WHERE c.business_id=? AND s.name='연습생'
        """, String.class,biz.getFirst())).isEqualTo("WITHDRAWN");
  }

  @Test void givenOwnerAccount_whenReauthRequiredAndChangeCancelled_thenOnlyVerifiedRequestNotifies() {
    // given
    var owner = signup("수납 계좌 시험 학원");
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    var scoped = owner.forCodiAcademy(academy);
    when(externalAcademy.codiOwnerAcademyId(scoped)).thenReturn(academy);
    setup.saveProfile(scoped, new CodiFirstSetup.ProfileInput("수납 계좌 시험 학원"));
    String fixture = "0".repeat(6) + "5678";
    // when / then
    assertThatThrownBy(() -> setup.requestBillingAccount(scoped,
        new CodiFirstSetup.AccountChange("시험은행", fixture, "가명 학원", "wrong-test-password"), false))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    assertThat(setup.details(scoped).profile().pendingAccount()).isNull();
    org.mockito.Mockito.verifyNoInteractions(accountMail);
    var request = new CodiFirstSetup.AccountChange("시험은행", fixture, "가명 학원", "sample-Test-123");
    setup.requestBillingAccount(scoped, request, false);
    setup.requestBillingAccount(scoped, request, false);
    org.mockito.Mockito.verify(accountMail).sendNotice(
        org.mockito.ArgumentMatchers.eq(owner.loginId() + "@example.test"),
        org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.argThat(body -> !body.contains(fixture)));
    assertThat(setup.details(scoped).profile().billingReauthMethod()).isEqualTo("PASSWORD");
    assertThat(setup.details(scoped).profile().account()).isNull();
    assertThat(setup.details(scoped).profile().pendingAccount().maskedNumber()).isEqualTo("****5678");
    setup.cancelBillingAccount(scoped);
    assertThat(setup.details(scoped).profile().pendingAccount()).isNull();
  }

  @Test void givenNaverOwnerWithoutEmail_whenRecentlyVerified_thenChangeAndInAppNoticeArePersisted() {
    // given
    var owner = naverOwnerWithoutEmail();
    var request = new CodiFirstSetup.AccountChange("시험은행", "0".repeat(6) + "2468", "가명 학원", null);
    // when
    setup.requestBillingAccount(owner, request, true);
    // then
    var profile = setup.details(owner).profile();
    assertThat(profile.billingReauthMethod()).isEqualTo("NAVER");
    assertThat(profile.account()).isNull();
    assertThat(profile.pendingAccount().maskedNumber()).isEqualTo("****2468");
    assertThat(profile.billingAccountRequestedAt().plusHours(24)).isEqualTo(profile.pendingEffectiveAt());
    org.mockito.Mockito.verifyNoInteractions(accountMail);
    setup.cancelBillingAccount(owner);
    assertThat(setup.details(owner).profile().billingAccountRequestedAt()).isEqualTo(profile.billingAccountRequestedAt());
  }

  @Test void givenNaverOwnerWithoutRecentVerification_whenRequestingEvenWithAPassword_thenNothingIsScheduled() {
    // given
    var owner = naverOwnerWithoutEmail();
    var request = new CodiFirstSetup.AccountChange("시험은행", "0".repeat(6) + "9753", "가명 학원", "sample-Test-123");
    // when / then
    assertThatThrownBy(() -> setup.requestBillingAccount(owner, request, false))
        .isInstanceOf(CodiFirstSetup.BillingReauthRequired.class).hasMessageContaining("5분");
    var profile = setup.details(owner).profile();
    assertThat(profile.pendingAccount()).isNull();
    assertThat(profile.billingAccountRequestedAt()).isNull();
    org.mockito.Mockito.verifyNoInteractions(accountMail);
  }

  private AuthenticatedPrincipal naverOwnerWithoutEmail() {
    var owner = signup("네이버 수납 시험 학원");
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    var scoped = owner.forCodiAcademy(academy);
    when(externalAcademy.codiOwnerAcademyId(scoped)).thenReturn(academy);
    setup.saveProfile(scoped, new CodiFirstSetup.ProfileInput("네이버 수납 시험 학원"));
    db.update("UPDATE users SET email=NULL WHERE user_id=?", owner.userId());
    socialAccounts.save(new SocialAccount(owner.userId(), SocialProvider.NAVER, UUID.randomUUID().toString(), null));
    return scoped;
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
    setup.saveProfile(scoped, new CodiFirstSetup.ProfileInput("묶음 정리 시험 학원"));
    setup.saveProfile(otherScoped, new CodiFirstSetup.ProfileInput("묶음 정리 다른 학원"));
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

  @Test void givenThreeStudents_whenLastEntryConflicts_thenRollbackAndRetryWithDuplicateExcludedAndUndoOnlyNewEvents() {
    // given: each call commits independently in the isolated MySQL database.
    var owner = signup("묶음 출결 시험 학원");
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    var p = owner.forCodiAcademy(academy);
    when(externalAcademy.codiOwnerAcademyId(p)).thenReturn(academy);
    setup.saveProfile(p, new CodiFirstSetup.ProfileInput("묶음 출결 시험 학원"));
    long bid = db.queryForObject("SELECT business_id FROM academy_easy_business_links WHERE academy_id=?", Long.class, academy);
    var clazz = attendance.createClass(bid, new EasyAttendanceService.ClassForm("3반",null,null,List.of(),null,null,null,null));
    var entries = new ArrayList<CodiBatchAttendance.Entry>();
    for (String name : List.of("민수","지우","하늘")) {
      long id = students.save(EasyStudent.builder().name(name).grade((byte)2).build()).getStudentId();
      attendance.assign(bid,clazz.classId(),id);
      entries.add(new CodiBatchAttendance.Entry(id,null,name.equals("하늘") ? "ABSENT" : "CHECK_IN",null));
    }
    var unlinked = students.save(EasyStudent.builder().name("외부시험생").grade((byte)2).build());
    assertThatThrownBy(() -> batches.preview(p,bid,List.of(new CodiBatchAttendance.Entry(
        unlinked.getStudentId(),null,"ABSENT",null)),List.of())).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("대상 학생");
    var spoken = workAgent.sendInAcademy(owner, academy,
        new CodiWorkAgent.Request(UUID.randomUUID(),null,"3반 전원 출석, 하늘만 결석",null),null);
    assertThat(spoken.cards()).singleElement().satisfies(card -> {
      assertThat(card.type()).isEqualTo("ATTENDANCE_BATCH");
      assertThat(card.rows()).hasSize(3).filteredOn(row -> row.studentId() == entries.getLast().studentId())
          .extracting(CodiBatchAttendance.Row::eventType).containsExactly("ABSENT");
    });
    var plan = batches.preview(p,bid,entries,List.of());
    assertThat(attendanceCount(bid,false)).isZero();
    var firstReceipt = batches.decide(p,plan.decision(),false,List.of());
    assertThat(firstReceipt.studentIds()).hasSize(3);
    assertThat(batches.decide(p,plan.decision(),false,List.of())).isEqualTo(firstReceipt);
    assertThat(attendanceCount(bid,false)).isEqualTo(3);
    var partial = batches.undoOne(p,plan.decision(),entries.get(1).studentId());
    assertThat(partial.status()).isEqualTo("partially_cancelled");
    assertThat(partial.studentIds()).containsExactly(entries.getFirst().studentId(),entries.getLast().studentId());
    assertThat(batches.undoOne(p,plan.decision(),entries.get(1).studentId())).isEqualTo(partial);
    assertThat(attendanceCount(bid,false)).isEqualTo(2);
    batches.decide(p,plan.decision(),true,List.of());
    assertThat(attendanceCount(bid,true)).isEqualTo(3);
    assertThat(attendanceCount(bid,false)).isZero();
    // when: another screen records the last student after preview and before confirmation.
    var next = batches.preview(p,bid,entries,List.of());
    var last = entries.getLast();
    attendance.record(bid,new EasyAttendanceService.RecordForm(null,last.studentId(),"ABSENT",null,null));
    assertThatThrownBy(() -> batches.decide(p,next.decision(),false,List.of())).hasMessageContaining("전체를 기록하지 않았습니다");
    // then: writes for the first two students and the job status were rolled back.
    assertThat(attendanceCount(bid,false)).isOne();
    assertThat(db.queryForObject("SELECT status FROM coord_jobs WHERE job_id=?",String.class,next.decision().jobId()))
        .isEqualTo("review_required");
    var retry = batches.preview(p,bid,entries,List.of());
    assertThat(retry.plan().rows()).extracting(CodiBatchAttendance.Row::recorded).containsExactly(false,false,true);
    var result = batches.decide(p,retry.decision(),false,List.of(entries.get(1).studentId()));
    assertThat(result.studentIds()).containsExactly(entries.getFirst().studentId());
    batches.decide(p,retry.decision(),true,List.of());
    assertThat(attendanceCount(bid,false)).isOne();
    assertThat(attendanceCount(bid,true)).isEqualTo(4);
    var expired = batches.preview(p,bid,entries,List.of());
    batches.decide(p,expired.decision(),false,List.of());
    db.update("UPDATE coord_jobs SET updated_at=DATE_SUB(updated_at, INTERVAL 11 MINUTE) WHERE job_id=?",expired.decision().jobId());
    assertThatThrownBy(() -> batches.decide(p,expired.decision(),true,List.of())).hasMessageContaining("10분");
    assertThat(attendanceCount(bid,false)).isEqualTo(3);
  }

  private int attendanceCount(long businessId, boolean superseded) {
    return db.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE business_id=? AND superseded=?",
        Integer.class,businessId,superseded);
  }

  private AuthenticatedPrincipal signup(String name) {
    String login = "setup" + UUID.randomUUID().toString().substring(0,8);
    var u = users.createTutor(new CreateTutorRequest(login, "sample-Test-123", "시험원장",login, login+"@example.test",null,name));
    return new AuthenticatedPrincipal(u.userId(),login,"TUTOR");
  }
}
