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
    webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
    properties = {
      "CODI_MEMORY_ENCRYPTION_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
      "server.address=127.0.0.1",
      "server.port=18179",
      "app.jwt.secure-cookie=false",
      "buildit.unified-assistant.allowed-origins=http://127.0.0.1:18179",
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
  @Autowired CodiMemory memory;

  @Test
  void givenDisabledThenConsentedContact_whenRememberingAndOpeningAgain_thenOwnerCanRecallAndErase() {
    // given — synthetic owner and contact only; no model, student or production writes.
    var owner=new AuthenticatedPrincipal(804600L,"memory-fixture","TUTOR");
    long academy=804600L;
    var kind=CodiMemory.Category.CONTACT;
    String synthetic="민수 어머님 연락처 010-0000-0046 기억해";
    assertThatThrownBy(()->pilot.send(owner,academy,new CodiWorkAgent.Request(UUID.randomUUID(),null,synthetic,null),null))
        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    assertThat(memory.export(owner.userId(),academy,kind)).isEmpty();
    assertThatThrownBy(()->memory.update(owner.userId(),academy,kind,true,false,false)).hasMessageContaining("400");
    // when
    memory.update(owner.userId(),academy,kind,true,true,false);
    var saved=pilot.send(owner,academy,new CodiWorkAgent.Request(UUID.randomUUID(),null,synthetic,null),null);
    var recall=new CodiWorkAgent.Request(UUID.randomUUID(),null,"민수 어머님 연락처 알려줘",null);
    // then — new conversation request, owner boundary, no plaintext transcript; disable+erase
    assertThat(pilot.send(owner,academy,recall,null).message()).contains("010-0000-0046");
    assertThat(memory.export(owner.userId(),academy+1,kind)).isEmpty();
    assertThat(db.queryForObject("SELECT COUNT(*) FROM codi_agent_turns WHERE room_id=? AND CONCAT(question,reply) LIKE '%010-0000-0046%'",Integer.class,saved.conversationId().toString())).isZero();
    memory.update(owner.userId(),academy,kind,false,false,true);
    assertThat(memory.export(owner.userId(),academy,kind)).isEmpty();
    verifyNoInteractions(messages);
  }

  @Autowired CodiAppAccess access;
  @Autowired f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider tokens;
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
      givenStudent46_whenOwnerSaysThreeAndApprovesOnce_thenOneRecordAtFifteenAndResumeSameConversation()
          throws Exception {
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

    browser(owner, academy, "draft");
    assertThat(count(bid)).isZero();
    // A fresh browser reopens the stored card, approves once, and retries the same request.
    browser(owner, academy, "approve");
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

  private void browser(AuthenticatedPrincipal owner, long academy, String phase) throws Exception {
    var process =
        new ProcessBuilder("node", "e2e/unified-assistant/codi-agent-acceptance.cjs", phase);
    process
        .environment()
        .put("CODI_TEST_SESSION", tokens.issue(owner.userId(), owner.loginId(), owner.role()));
    process.environment().put("CODI_TEST_SETUP", owner.userId() + "-" + academy);
    process.environment().put("CODI_TEST_PORT", "18179");
    var browser = process.redirectErrorStream(true).start();
    if (!browser.waitFor(60, java.util.concurrent.TimeUnit.SECONDS))
      browser.destroyForcibly().waitFor();
    String output =
        new String(
            browser.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    assertThat(browser.exitValue()).as(output).isZero();
    System.out.print(output);
  }

  private int count(long bid) {
    return db.queryForObject(
        "SELECT COUNT(*) FROM easy_attendance_events WHERE business_id=? AND student_id=46",
        Integer.class,
        bid);
  }
}
