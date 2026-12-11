package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@DisplayName("CodiWorkerLegacySecretCleanup — 예전에 F2R이 넣은 Claude 토큰 secret은 F2R이 넣은 값 그대로일 때만 지운다")
class CodiWorkerLegacySecretCleanupTest {
  static final String REPO = "owner/private-worker";
  static final String SECRET = "/repos/" + REPO + "/actions/secrets/CLAUDE_CODE_OAUTH_TOKEN";
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 12, 9, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  final FakeGitHub gh = new FakeGitHub();
  JdbcTemplate db;
  CodiVaultCipher cipher;
  String envToken = "fake-github-env-token";

  @BeforeEach
  void setUp() {
    db = new JdbcTemplate(new DriverManagerDataSource(
        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
    db.execute("CREATE TABLE codi_worker_connections(user_id BIGINT PRIMARY KEY, github_token_sealed TEXT,"
        + " status VARCHAR(20), status_reason VARCHAR(200), test_sent_at TIMESTAMP, test_passed_at TIMESTAMP, updated_at TIMESTAMP)");
    db.execute("CREATE TABLE codi_worker_legacy_claude_secret(id TINYINT PRIMARY KEY, f2r_synced_at DATETIME NOT NULL,"
        + " state VARCHAR(20) NOT NULL, note VARCHAR(300), checked_at DATETIME)");
    byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    cipher = new CodiVaultCipher(Base64.getEncoder().encodeToString(key));
  }

  /** F2R이 마지막으로 secret을 넣은 시각: KST 12:00 = 03:00Z. */
  void f2rSynced() {
    db.update("INSERT INTO codi_worker_legacy_claude_secret(id,f2r_synced_at,state) VALUES (1,'2026-12-11 12:00:00','PENDING')");
  }

  CodiWorkerLegacySecretCleanup cleanup() {
    var connection = new CodiWorkerConnection(db, cipher, (m, p, t, b) -> new CodiWorkerConnection.GitHub.Reply(200, "{}"),
        mock(ApplicationEventPublisher.class), REPO, envToken, clock);
    var keys = new ServiceKeys(mock(ServiceKeySecretRepository.class), cipher, REPO, name -> null, clock);
    return new CodiWorkerLegacySecretCleanup(db, connection, keys, new GithubPrivateRepo(gh), clock);
  }

  @Test
  @DisplayName("given GitHub secret이 F2R이 넣은 그때 그대로 / when 정리 / then 지우고 「직접 다시 넣어 주세요」 한 줄, 다시 돌려도 더 하지 않는다")
  void deletesSecretF2rWrote() {
    // given
    f2rSynced();
    gh.secretUpdatedAt.put("CLAUDE_CODE_OAUTH_TOKEN", "2026-12-11T02:59:58Z");
    var cleanup = cleanup();

    // when
    String state = cleanup.run();
    String again = cleanup.run();

    // then
    assertThat(state).isEqualTo(CodiWorkerLegacySecretCleanup.DELETED);
    assertThat(again).isNull();
    assertThat(gh.calls).containsOnlyOnce("DELETE " + SECRET);
    assertThat(cleanup.current().get("note")).isEqualTo(CodiWorkerLegacySecretCleanup.NOTE_DELETED);
  }

  @Test
  @DisplayName("given 원장이 그 뒤에 GitHub에서 직접 바꾼 secret / when 정리 / then 건드리지 않고 안내도 없다")
  void keepsOwnerSecret() {
    // given
    f2rSynced();
    gh.secretUpdatedAt.put("CLAUDE_CODE_OAUTH_TOKEN", "2026-12-11T05:00:00Z");

    // when
    String state = cleanup().run();

    // then
    assertThat(state).isEqualTo(CodiWorkerLegacySecretCleanup.OWNER_KEPT);
    assertThat(gh.calls).noneMatch(c -> c.startsWith("DELETE"));
    assertThat(cleanup().current().get("note")).isNull();
  }

  @Test
  @DisplayName("given secret이 이미 없음 / when 정리 / then 할 일 없음(ABSENT)")
  void absentSecret() {
    // given
    f2rSynced();

    // when + then
    assertThat(cleanup().run()).isEqualTo(CodiWorkerLegacySecretCleanup.ABSENT);
    assertThat(gh.calls).noneMatch(c -> c.startsWith("DELETE"));
  }

  @Test
  @DisplayName("given Secrets 권한이 없는 새 GitHub 토큰(403) / when 정리 / then 자동으로 지우지 않고 원장에게 한 줄만 보인다")
  void cannotKnowShowsNote() {
    // given
    f2rSynced();
    gh.secretStatus = 403;

    // when
    String state = cleanup().run();

    // then
    assertThat(state).isEqualTo(CodiWorkerLegacySecretCleanup.UNKNOWN);
    assertThat(gh.calls).noneMatch(c -> c.startsWith("DELETE"));
    assertThat(cleanup().current().get("note")).isEqualTo(CodiWorkerLegacySecretCleanup.NOTE_UNKNOWN);
  }

  @Test
  @DisplayName("given GitHub 토큰이 아직 없음 / when 정리 / then 호출 없이 안내 한 줄을 남기고 다음에 다시 본다(PENDING)")
  void noTokenStaysPending() {
    // given
    f2rSynced();
    envToken = "";

    // when
    String state = cleanup().run();

    // then
    assertThat(state).isEqualTo(CodiWorkerLegacySecretCleanup.PENDING);
    assertThat(gh.calls).isEmpty();
    assertThat(cleanup().current().get("note")).isEqualTo(CodiWorkerLegacySecretCleanup.NOTE_UNKNOWN);
  }

  @Test
  @DisplayName("given F2R이 secret을 넣은 기록이 없음 / when 정리 / then GitHub를 부르지 않는다")
  void nothingRecordedDoesNothing() {
    // when + then
    assertThat(cleanup().run()).isNull();
    assertThat(gh.calls).isEmpty();
  }
}
