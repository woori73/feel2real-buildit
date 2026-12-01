package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/** Only the disposable CI MySQL schema; all fixtures and OAuth grants roll back. */
@SpringBootTest
@Transactional
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(
    named = "SPRING_DATASOURCE_URL", matches = "jdbc:mysql://localhost:3306/f2r_test\\?.*")
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.mcp.enabled=true", "app.mcp.allowed-scopes=coord:draft parent-notice:draft offline_access",
    "app.mcp.tutor-user-ids=9160001"
})
class McpTutorPilotMySqlTest {
  @Autowired McpOAuth oauth;
  @Autowired McpGateway gateway;
  @Autowired EntityManager em;
  @Autowired JdbcTemplate jdbc;
  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyStudentRepository students;
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final AuthenticatedPrincipal PILOT = new AuthenticatedPrincipal(9160001L, "mcp-ci-pilot", "TUTOR");

  private EasyStudent student(String name, int grade, EasyBusiness business) {
    var row = students.save(EasyStudent.builder().name(name).grade((byte) grade).status(EasyStudentStatus.ENROLLED).build());
    if (business != null) em.persist(new EasyStudentWeekdaySchedule(business, row));
    return row;
  }

  private McpOAuth.Identity consent() {
    String redirect = "https://claude.ai/api/mcp/auth_callback";
    String client = (String) oauth.register(Map.of("client_name", "CI pilot", "redirect_uris", List.of(redirect))).get("client_id");
    String verifier = "v".repeat(43);
    String nonce = oauth.pending(PILOT, Map.of("client_id", client, "redirect_uri", redirect,
        "response_type", "code", "code_challenge_method", "S256", "code_challenge", McpOAuth.challenge(verifier),
        "state", "ci-pilot-state", "resource", oauth.resource(), "scope", "coord:draft"));
    String callback = oauth.authorize(PILOT, nonce, Set.of(McpOAuth.COORD_DRAFT), true);
    String code = callback.substring(callback.indexOf("?code=") + 6, callback.indexOf("&state="));
    var token = oauth.token(Map.of("grant_type", "authorization_code", "code", code,
        "code_verifier", verifier, "client_id", client, "redirect_uri", redirect, "resource", oauth.resource()));
    return oauth.authenticate("Bearer " + token.get("access_token"));
  }

  @Test
  void givenRealOwnerOAuth_whenSelectingDraftingConfirmingAndRevoking_thenOwnBusinessOnly() throws Exception {
    // given: a real TUTOR owns one active academy; same-name students elsewhere are not visible.
    jdbc.update("INSERT INTO users(user_id,login_id,password,name,nickname,role) VALUES (9160001,'mcp-ci-pilot','test-hash','시험원장','시험원장','TUTOR')");
    var active = businesses.findAllByActiveTrueOrderBySortOrderAsc();
    var mine = active.getFirst();
    var away = active.get(1);
    var academy = Academy.builder().tutor(em.find(User.class, PILOT.userId())).slug("mcp-ci-" + UUID.randomUUID())
        .name("MCP 시험학원").logoStorageKey("unit-only").intro("CI").build();
    em.persist(academy);
    var link = new AcademyEasyBusinessLink(academy, mine);
    em.persist(link);
    String name = "가명시험김민수";
    var second = student(name, 2, mine);
    student(name, 3, mine);
    student(name, 2, away);
    student(name, 3, null);
    em.flush();
    var previous = SecurityContextHolder.getContext();
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(PILOT, null));
    SecurityContextHolder.setContext(context);
    try {
      var identity = consent();
      assertThat(identity.principal().role()).isEqualTo("TUTOR");
      assertThat(identity.scopes()).containsExactly(McpOAuth.COORD_DRAFT);
      // when: an OAuth bearer (without a browser session) searches and drafts attendance.
      SecurityContextHolder.clearContext();
      var found = JSON.valueToTree(gateway.execute(identity, "f2r_student_search",
          JSON.createObjectNode().put("businessId", mine.getBusinessId()).put("query", name)));
      assertThat(found.path("matches").size()).isEqualTo(2);
      assertThat(found.toString()).doesNotContain(name);
      var chosen = found.path("matches").valueStream().filter(n -> n.path("studentId").asLong() == second.getStudentId()).findFirst().orElseThrow();
      var args = JSON.createObjectNode().put("requestId", UUID.randomUUID().toString()).put("businessId", mine.getBusinessId())
          .put("studentId", second.getStudentId()).put("studentRef", chosen.path("studentRef").asString()).put("eventType", "CHECK_IN");
      var draft = JSON.valueToTree(gateway.execute(identity, "f2r_attendance_mark", args));
      assertThat(draft.path("status").asString()).isEqualTo("review_required");
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, second.getStudentId())).isZero();
      var decision = JSON.createObjectNode().put("jobId", draft.path("jobId").asString()).put("planHash", draft.path("planHash").asString());
      var done = JSON.valueToTree(gateway.execute(identity, "f2r_confirm", decision));
      assertThat(done.path("status").asString()).isEqualTo("completed");
      gateway.execute(identity, "f2r_confirm", decision);
      em.flush();
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, second.getStudentId())).isOne();
      // then: arbitrary business IDs and ownership revoked after drafting cannot write.
      assertThatThrownBy(() -> gateway.execute(identity, "f2r_student_search",
          JSON.createObjectNode().put("businessId", away.getBusinessId()).put("query", name)))
          .isInstanceOf(AccessDeniedException.class);
      var stale = JSON.valueToTree(gateway.execute(identity, "f2r_attendance_mark", args.deepCopy()
          .put("requestId", UUID.randomUUID().toString()).put("eventType", "ABSENT")));
      em.remove(link);
      em.flush();
      assertThatThrownBy(() -> gateway.execute(identity, "f2r_confirm", JSON.createObjectNode()
          .put("jobId", stale.path("jobId").asString()).put("planHash", stale.path("planHash").asString())))
          .isInstanceOf(AccessDeniedException.class);
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_attendance_events WHERE student_id=?", Integer.class, second.getStudentId())).isOne();
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }
}
