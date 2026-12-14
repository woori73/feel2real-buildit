package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.server.ResponseStatusException;

@DisplayName("CodiWorkerConnection — 자동 제작 연결: GitHub 호출 토큰만 봉인 저장, Claude 토큰은 받지 않는다")
class CodiWorkerConnectionTest {
  static final String CLAUDE = "sk-ant-oat01-test-claude-token-value-0001";
  static final String GITHUB = "github_pat_test_token_value_0000000001";
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(7L, "owner", "ADMIN");
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 11, 15, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  final List<String[]> calls = new ArrayList<>();
  JdbcTemplate db;
  CodiVaultCipher cipher;
  ApplicationEventPublisher publisher;
  int repoStatus = 200;

  @BeforeEach
  void setUp() {
    db = new JdbcTemplate(new DriverManagerDataSource(
        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
    // V1214 이후 스키마: Claude 토큰 칸이 없다.
    db.execute("CREATE TABLE codi_worker_connections(user_id BIGINT PRIMARY KEY, github_token_sealed TEXT,"
        + " status VARCHAR(20), status_reason VARCHAR(200), test_sent_at TIMESTAMP,"
        + " test_passed_at TIMESTAMP, updated_at TIMESTAMP)");
    db.execute("CREATE TABLE codi_worker_legacy_claude_secret(id TINYINT PRIMARY KEY, f2r_synced_at DATETIME NOT NULL,"
        + " state VARCHAR(20) NOT NULL, note VARCHAR(300), checked_at DATETIME)");
    byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    cipher = new CodiVaultCipher(Base64.getEncoder().encodeToString(key));
    publisher = mock(ApplicationEventPublisher.class);
  }

  CodiWorkerConnection connection(String envToken) {
    CodiWorkerConnection.GitHub github = (method, path, token, body) -> {
      calls.add(new String[] {method, path, token, body});
      return new CodiWorkerConnection.GitHub.Reply(repoStatus, "{\"private\":true}");
    };
    return new CodiWorkerConnection(db, cipher, github, publisher, "woori73/f2r-worker", envToken, clock);
  }

  @Test
  @DisplayName("given GitHub 토큰 / when 저장 / then DB에는 그 토큰의 금고 암호문만, GitHub에는 저장소 확인(GET) 한 번뿐 secret 쓰기는 없다")
  void saveStoresGithubTokenOnlyAndWritesNoSecret() {
    // given
    var connection = connection("");

    // when
    var status = connection.save(ADMIN, Map.of("githubToken", GITHUB));

    // then
    var row = db.queryForMap("SELECT * FROM codi_worker_connections WHERE user_id=7");
    assertThat(row).doesNotContainKey("CLAUDE_TOKEN_SEALED");
    assertThat(row.values().toString()).doesNotContain(GITHUB);
    assertThat(new String(cipher.open((String) row.get("GITHUB_TOKEN_SEALED"), CodiWorkerConnection.aad(7L, "github")),
        StandardCharsets.UTF_8)).isEqualTo(GITHUB);
    assertThat(calls).hasSize(1);
    assertThat(calls.get(0)[0]).isEqualTo("GET");
    assertThat(calls.get(0)[1]).isEqualTo("/repos/woori73/f2r-worker");
    assertThat(calls).noneMatch(c -> c[1].contains("/actions/secrets"));
    assertThat(status.connected()).isTrue();
    assertThat(status.claudeNote()).isEqualTo("Claude 토큰은 GitHub에서 직접 관리합니다");
    assertThat(status.toString()).doesNotContain(GITHUB);
    verify(publisher).publishEvent(new CodiWorkerConnection.Reconnected(7L));
  }

  @Test
  @DisplayName("given Claude 토큰이 섞인 요청 / when 연결 API 저장 / then 400으로 거절하고 아무것도 저장·호출하지 않는다")
  void rejectsClaudeTokenField() {
    // given
    var connection = connection("");
    Map<String, Object> camel = Map.of("claudeToken", CLAUDE, "githubToken", GITHUB);
    Map<String, Object> envName = Map.of("CLAUDE_CODE_OAUTH_TOKEN", CLAUDE, "githubToken", GITHUB);

    // when + then
    for (Map<String, Object> body : List.of(camel, envName)) {
      assertThatThrownBy(() -> connection.save(ADMIN, body)).isInstanceOf(ResponseStatusException.class)
          .hasMessageContaining("400").hasMessageContaining("GitHub").hasMessageNotContaining(CLAUDE);
    }
    assertThat(db.queryForObject("SELECT COUNT(*) FROM codi_worker_connections", Integer.class)).isZero();
    assertThat(calls).isEmpty();
  }

  @Test
  @DisplayName("given 빈 Claude 토큰 칸(예전 화면) / when 연결 API 저장 / then 빈 칸은 무시하고 GitHub 토큰만 저장한다")
  void ignoresBlankClaudeField() {
    // given
    var connection = connection("");
    Map<String, Object> body = new HashMap<>();
    body.put("claudeToken", " ");
    body.put("githubToken", GITHUB);

    // when
    var status = connection.save(ADMIN, body);

    // then
    assertThat(status.connected()).isTrue();
    assertThat(db.queryForMap("SELECT * FROM codi_worker_connections WHERE user_id=7").values().toString()).doesNotContain(CLAUDE);
  }

  @Test
  @DisplayName("given 만료된 GitHub 토큰(401) / when 저장 / then 끊김+이유 한 줄, 호출용 값 없음, 코디가 알릴 이유가 있다")
  void expiredGithubTokenShowsDisconnected() {
    // given
    var connection = connection("");
    repoStatus = 401;

    // when
    var status = connection.save(ADMIN, GITHUB);

    // then
    assertThat(status.connected()).isFalse();
    assertThat(status.reason()).isEqualTo(CodiWorkerConnection.REASON_GITHUB_AUTH);
    assertThat(connection.access()).isEmpty();
    assertThat(connection.brokenReason()).contains(CodiWorkerConnection.REASON_GITHUB_AUTH);
    verify(publisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("given 연결됨 / when 호출용 값을 꺼냄 / then 저장소·GitHub 토큰·연결 주인, 환경변수 토큰이 있으면 그 값이 이긴다")
  void accessUsesVaultUnlessEnvOverrides() {
    // given
    connection("").save(ADMIN, GITHUB);

    // when
    var fromVault = connection("").access().orElseThrow();
    var fromEnv = connection("env-dispatch-token").access().orElseThrow();

    // then
    assertThat(fromVault).isEqualTo(new CodiWorkerConnection.Access("woori73/f2r-worker", GITHUB, 7L));
    assertThat(fromEnv.githubToken()).isEqualTo("env-dispatch-token");
    assertThat(connection("").anyGithubToken()).contains(GITHUB);
  }

  @Test
  @DisplayName("given 금고 설정 없음 / when 호출용 값을 꺼냄 / then 비어 있고(호출 안 함) 코디가 알릴 끊김도 없다")
  void noVaultConfigMeansNoAccess() {
    // given
    var connection = connection("env-dispatch-token");

    // when + then
    assertThat(connection.access()).isEmpty();
    assertThat(connection.brokenReason()).isEmpty();
    assertThat(connection.status(ADMIN).label()).isEqualTo("끊김");
    assertThat(connection.status(ADMIN).claudeNote()).isEqualTo(CodiWorkerConnection.CLAUDE_NOTE);
  }

  @Test
  @DisplayName("given 처음 연결 / when 빈 값 / then 거부, 다시 연결 때는 빈 칸이 저장된 값을 그대로 쓴다")
  void firstSaveNeedsTokenThenBlankKeepsStored() {
    // given
    var connection = connection("");
    assertThatThrownBy(() -> connection.save(ADMIN, "")).isInstanceOf(ResponseStatusException.class);
    connection.save(ADMIN, GITHUB);
    calls.clear();

    // when
    var status = connection.save(ADMIN, " ");

    // then
    assertThat(status.connected()).isTrue();
    assertThat(calls.get(0)[2]).isEqualTo(GITHUB);
  }

  @Test
  @DisplayName("given 관리자가 아닌 계정 / when 저장·상태 / then 403")
  void adminOnly() {
    // given
    var tutor = new AuthenticatedPrincipal(8L, "tutor", "TUTOR");
    var connection = connection("");

    // when + then
    assertThatThrownBy(() -> connection.save(tutor, GITHUB)).isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("403");
    assertThatThrownBy(() -> connection.status(tutor)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 예전 Claude 토큰을 지웠다는 안내 / when 상태를 보고 시험 성공 / then 안내 한 줄이 보이다가 시험 성공 뒤 사라진다")
  void legacyNoteShownUntilTestPasses() {
    // given
    var connection = connection("");
    connection.save(ADMIN, GITHUB);
    connection.markDisconnected(7L, CodiWorkerConnection.REASON_CLAUDE_MISSING);
    db.update("INSERT INTO codi_worker_legacy_claude_secret(id,f2r_synced_at,state,note) VALUES (1,'2026-12-11 10:00:00',?,?)",
        CodiWorkerLegacySecretCleanup.DELETED, CodiWorkerLegacySecretCleanup.NOTE_DELETED);
    assertThat(connection.status(ADMIN).legacyNote()).isEqualTo(CodiWorkerLegacySecretCleanup.NOTE_DELETED);

    // when
    connection.testPassed(7L);

    // then
    var status = connection.status(ADMIN);
    assertThat(status.connected()).isTrue();
    assertThat(status.testPassedAt()).isEqualTo("2026-12-11 15:00");
    assertThat(status.legacyNote()).isNull();
    verify(publisher, org.mockito.Mockito.times(2)).publishEvent(new CodiWorkerConnection.Reconnected(7L));
  }
}
