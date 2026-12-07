package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.dto.CreateTutorRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

@SpringBootTest(
    properties = {
      "app.mcp.enabled=true",
      "app.mcp.allowed-scopes=coord:draft",
      "app.jwt.secret=12345678901234567890123456789012",
      "spring.datasource.url=${CODI_AGENT_TEST_URL}",
      "spring.datasource.username=${CODI_ONBOARDING_TEST_USER:f2r_test}",
      "spring.datasource.password=${CODI_ONBOARDING_TEST_PASSWORD:isolated_test_password}",
      "spring.flyway.locations=classpath:db/migration"
    })
@EnabledIfEnvironmentVariable(named = "CODI_AGENT_TEST_URL", matches = ".+")
class CodiAgentAttendanceMySqlTest {
  @Autowired CodiAgentConversation pilot;
  @Autowired CodiAppAccess access;
  @Autowired CodiFirstSetup setup;
  @Autowired UserService users;
  @Autowired AcademyRepository academies;
  @Autowired AdminSessionValidator stamps;
  @Autowired EasyAttendanceService attendance;
  @Autowired JdbcTemplate db;
  @MockitoBean AcademyAssistantAdapter academyCraft;
  @MockitoBean CodiMessages messages;

  @Test
  void
      givenStudent46_whenOwnerSaysThreeAndApprovesOnce_thenOneRecordAtFifteenAndResumeSameConversation() {
    assertThat(db.queryForObject("SELECT DATABASE()", String.class)).startsWith("codi_agent_");
    var login = "pilot" + UUID.randomUUID().toString().substring(0, 8);
    var u =
        users.createTutor(
            new CreateTutorRequest(
                login, "sample-Test-123", "시험원장", login, login + "@example.test", null, "시험 학원"));
    var owner = new AuthenticatedPrincipal(u.userId(), login, "TUTOR", stamps.stampFor(u.userId()));
    var academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    when(academyCraft.codiOwnerAcademyId(any())).thenReturn(academy);
    ReflectionTestUtils.setField(access, "academyIds", Set.of(academy));
    setup.saveProfile(owner.forCodiAcademy(academy), new CodiFirstSetup.Profile("시험 학원", null));
    long bid =
        db.queryForObject(
            "SELECT business_id FROM academy_easy_business_links WHERE academy_id=?",
            Long.class,
            academy);
    var clazz =
        attendance.createClass(
            bid,
            new EasyAttendanceService.ClassForm(
                "시험반", null, null, List.of(), null, null, null, null));
    if (db.queryForObject("SELECT COUNT(*) FROM easy_students WHERE student_id=46", Integer.class)
        == 0)
      db.update(
          "INSERT INTO easy_students(student_id,name,school,grade,status,created_at,updated_at)"
              + " VALUES (46,'준호','코디 통합시험 전용',2,'ENROLLED',NOW(),NOW())");
    assertThat(
            db.queryForObject("SELECT school FROM easy_students WHERE student_id=46", String.class))
        .isEqualTo("코디 통합시험 전용");
    attendance.assign(bid, clazz.classId(), 46L);
    var grant = UUID.randomUUID().toString();
    db.update(
        "INSERT INTO mcp_grants(id,user_id,client_id,credential_stamp,user_role,scopes,expires_at)"
            + " VALUES (?,?,'f2r-codi-agent',?,'TUTOR','coord:draft',NOW()+INTERVAL 1 DAY)",
        grant,
        owner.userId(),
        owner.credentialStamp());
    db.update(
        "INSERT INTO codi_agent_rooms(id,owner_id,academy_id,grant_id) VALUES (?,?,?,?)",
        UUID.randomUUID().toString(),
        owner.userId(),
        academy,
        grant);

    long start = System.nanoTime();
    var draft =
        pilot.send(
            owner,
            academy,
            new CodiWorkAgent.Request(UUID.randomUUID(), null, "준호 3시에 왔어", null),
            null);
    long draftMs = (System.nanoTime() - start) / 1_000_000;
    assertThat(draft.message()).isEqualTo("준호 15:00 등원 초안입니다.");
    assertThat(draft.cards()).hasSize(1);
    assertThat(count(bid)).isZero();
    String id = draft.cards().getFirst().id();
    var button =
        new CodiWorkAgent.Request(
            UUID.randomUUID(),
            draft.conversationId(),
            null,
            new CodiWorkAgent.Action("APPROVE", id, null));
    long approving = System.nanoTime();
    pilot.send(owner, academy, button, null);
    System.out.printf(
        "Synthetic attendance timings: draftMs=%d, approveMs=%d%n",
        draftMs, (System.nanoTime() - approving) / 1_000_000);
    pilot.send(owner, academy, button, null);
    assertThat(count(bid)).isOne();
    assertThat(
            db.queryForObject(
                "SELECT DATE_FORMAT(occurred_at,'%H:%i') FROM easy_attendance_events WHERE"
                    + " business_id=? AND student_id=46",
                String.class, bid))
        .isEqualTo("15:00");
    assertThat(pilot.resume(owner, academy).getFirst().turns()).hasSize(2);
    verifyNoInteractions(messages);
  }

  private int count(long bid) {
    return db.queryForObject(
        "SELECT COUNT(*) FROM easy_attendance_events WHERE business_id=? AND student_id=46",
        Integer.class,
        bid);
  }
}
