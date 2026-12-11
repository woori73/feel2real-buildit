package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@DisplayName("McpWorkerJobTokens — 작업 하나에만 쓰는 짧은 작업 열쇠")
class McpWorkerJobTokensTest {
  static final String JOB = "0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0";
  static final String OTHER = "1f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0";
  static final String OTHER_ACADEMY = "2f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0";
  final Instant start = LocalDateTime.of(2026, 12, 11, 15, 0).atZone(KstTime.ZONE).toInstant();
  JdbcTemplate db;
  UserRepository users;
  AdminSessionValidator stamps;

  @BeforeEach
  void setUp() {
    db = new JdbcTemplate(new DriverManagerDataSource(
        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
    db.execute("CREATE TABLE codi_worker_job_tokens(token_hash CHAR(64) PRIMARY KEY, grant_key VARCHAR(36), job_id VARCHAR(41),"
        + " kind VARCHAR(20), user_id BIGINT, academy_id BIGINT, expires_at TIMESTAMP, revoked_at TIMESTAMP, created_at TIMESTAMP)");
    db.execute("CREATE TABLE coord_jobs(job_id VARCHAR(36) PRIMARY KEY, status VARCHAR(20), plan_json VARCHAR(2000))");
    db.update("INSERT INTO coord_jobs VALUES (?,?,?),(?,?,?),(?,?,?)",
        JOB, "queued", "{\"academyId\":3}", OTHER, "queued", "{\"academyId\":3}", OTHER_ACADEMY, "queued", "{\"academyId\":4}");
    users = mock(UserRepository.class);
    stamps = mock(AdminSessionValidator.class);
    when(stamps.stampFor(anyLong())).thenReturn("stamp");
    owner(Role.ADMIN);
  }

  void owner(Role role) {
    when(users.findById(7L)).thenReturn(Optional.of(new User("owner", "pw", "원장", "원장", "owner@example.invalid", null, role)));
  }

  McpWorkerJobTokens at(Duration after) {
    return new McpWorkerJobTokens(db, users, stamps, Clock.fixed(start.plus(after), KstTime.ZONE));
  }

  @Test
  @DisplayName("given 작업 열쇠 / when 확인 / then 연결 주인 관리자로 열리고 서버에는 해시만 남는다")
  void mintAndVerify() {
    // given
    String token = at(Duration.ZERO).mint(7L, JOB, "PC_TASK", 3);

    // when
    var grant = at(Duration.ofMinutes(10)).verify("Bearer " + token);

    // then
    assertThat(token).startsWith("f2rj_");
    assertThat(grant.owner().userId()).isEqualTo(7L);
    assertThat(grant.owner().role()).isEqualTo("ADMIN");
    assertThat(grant.jobId()).isEqualTo(JOB);
    assertThat(McpWorkerJobTokens.isWorkerGrant(grant.grantKey())).isTrue();
    assertThat(db.queryForObject("SELECT COUNT(*) FROM codi_worker_job_tokens WHERE token_hash=?", Integer.class, token)).isZero();
  }

  @Test
  @DisplayName("given 학원 3 작업의 열쇠 / when 작업 id를 받는 도구 / then 같은 학원 작업만 허용하고 다른 학원 작업은 막는다")
  void onlyItsJobsAcademy() {
    // given
    var tokens = at(Duration.ZERO);
    var grant = tokens.verify("Bearer " + tokens.mint(7L, JOB, "PC_TASK", 3));

    // when + then
    assertThat(tokens.allowsJob(grant.grantKey(), JOB)).isTrue();
    assertThat(tokens.allowsJob(grant.grantKey(), OTHER)).isTrue();
    assertThat(tokens.allowsJob(grant.grantKey(), OTHER_ACADEMY)).isFalse();
    assertThat(tokens.allowsJob(grant.grantKey(), "no-such-job")).isFalse();
  }

  @Test
  @DisplayName("given 작업 열쇠 / when 3시간이 지남 / then 401")
  void expires() {
    // given
    String token = at(Duration.ZERO).mint(7L, JOB, "PC_TASK", 3);

    // when + then
    assertThatThrownBy(() -> at(Duration.ofHours(3).plusMinutes(1)).verify("Bearer " + token))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
  }

  @Test
  @DisplayName("given 작업 열쇠 / when 작업이 끝남(완료) / then 401이고 폐기 시각이 남는다")
  void revokedWhenJobCloses() {
    // given
    String token = at(Duration.ZERO).mint(7L, JOB, "PC_TASK", 3);
    db.update("UPDATE coord_jobs SET status='completed' WHERE job_id=?", JOB);

    // when + then
    assertThatThrownBy(() -> at(Duration.ofMinutes(5)).verify("Bearer " + token)).isInstanceOf(ResponseStatusException.class);
    assertThat(db.queryForObject("SELECT COUNT(*) FROM codi_worker_job_tokens WHERE revoked_at IS NOT NULL", Integer.class)).isOne();
  }

  @Test
  @DisplayName("given 작업 열쇠 / when 결과 알림 뒤 폐기·보내기 실패로 버림 / then 둘 다 401")
  void revokeAndDiscard() {
    // given
    var tokens = at(Duration.ZERO);
    String reported = tokens.mint(7L, JOB, "PC_TASK", 3);
    String unsent = tokens.mint(7L, OTHER, "PC_TASK", 3);

    // when
    tokens.revoke(tokens.verify("Bearer " + reported).grantKey());
    tokens.discard(unsent);

    // then
    assertThatThrownBy(() -> tokens.verify("Bearer " + reported)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> tokens.verify("Bearer " + unsent)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 연결 주인이 더는 관리자가 아님 / when 확인 / then 401")
  void ownerMustStillBeAdmin() {
    // given
    String token = at(Duration.ZERO).mint(7L, JOB, "PC_TASK", 3);
    owner(Role.TUTOR);

    // when + then
    assertThatThrownBy(() -> at(Duration.ZERO).verify("Bearer " + token)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 시험 실행 열쇠 / when 확인·작업 도구 / then 열리지만 실제 작업은 다루지 못한다")
  void testTokenTouchesNoRealJob() {
    // given
    var tokens = at(Duration.ZERO);
    String token = tokens.mint(7L, "TEST-" + UUID.randomUUID(), McpWorkerJobTokens.TEST_KIND, 0);

    // when
    var grant = tokens.verify("Bearer " + token);

    // then
    assertThat(grant.kind()).isEqualTo("TEST");
    assertThat(tokens.allowsJob(grant.grantKey(), JOB)).isFalse();
  }

  @Test
  @DisplayName("given 작업 열쇠 연결 / when MCP 신원을 만들면 / then 범위는 연결 주인의 일반 /mcp 연결과 같다(도구 목록이 같다)")
  void workerSeesSameScopesAsOwnersOAuthConnection() {
    // given
    var tokens = mock(McpWorkerJobTokens.class);
    var owner = new AuthenticatedPrincipal(7L, "owner", "ADMIN", "stamp");
    when(tokens.verify("Bearer f2rj_x")).thenReturn(new McpWorkerJobTokens.Grant("w-abc", JOB, "PC_TASK", 3, owner));
    var oauth = new McpOAuth(db, null, stamps, null);
    ReflectionTestUtils.setField(oauth, "enabled", true);
    ReflectionTestUtils.setField(oauth, "jobTokens", tokens);

    // when
    var identity = oauth.authenticateWorker("Bearer f2rj_x");

    // then
    assertThat(identity.principal()).isEqualTo(owner);
    assertThat(identity.scopes()).isEqualTo(Set.copyOf(oauth.scopes(owner))).isNotEmpty();
  }

  @Test
  @DisplayName("given 작업 열쇠 연결 / when 다른 학원 작업 id로 도구 호출 / then 막고, 일반 연결·작업 id 없는 호출은 그대로")
  void controllerChecksJobAcademyOnly() {
    // given
    var tokens = mock(McpWorkerJobTokens.class);
    when(tokens.allowsJob("w-abc", OTHER_ACADEMY)).thenReturn(false);
    when(tokens.allowsJob("w-abc", JOB)).thenReturn(true);
    var controller = new McpController(null, null, null, null, null);
    ReflectionTestUtils.setField(controller, "jobTokens", tokens);
    var owner = new AuthenticatedPrincipal(7L, "owner", "ADMIN");
    var worker = new McpOAuth.Identity("w-abc", owner, Set.of());
    var normal = new McpOAuth.Identity("grant-1", owner, Set.of());
    var json = tools.jackson.databind.json.JsonMapper.builder().build();

    // when + then
    assertThat(controller.workerJobAllowed(worker, json.createObjectNode().put("jobId", OTHER_ACADEMY))).isFalse();
    assertThat(controller.workerJobAllowed(worker, json.createObjectNode().put("jobId", JOB))).isTrue();
    assertThat(controller.workerJobAllowed(worker, json.createObjectNode())).isTrue();
    assertThat(controller.workerJobAllowed(normal, json.createObjectNode().put("jobId", OTHER_ACADEMY))).isTrue();
  }
}
