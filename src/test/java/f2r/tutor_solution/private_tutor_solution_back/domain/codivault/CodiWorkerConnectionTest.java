package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.goterl.lazysodium.interfaces.Box;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("CodiWorkerConnection — 자동 제작 연결: 두 값 봉인 저장·작업자 저장소 secret 동기화·연결 상태")
class CodiWorkerConnectionTest {
  static final String CLAUDE = "sk-ant-oat01-test-claude-token-value-0001";
  static final String GITHUB = "github_pat_test_token_value_0000000001";
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(7L, "owner", "ADMIN");
  static final JsonMapper JSON = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 11, 15, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  final List<String[]> calls = new ArrayList<>();
  final byte[] publicKey = new byte[Box.PUBLICKEYBYTES];
  final byte[] secretKey = new byte[Box.SECRETKEYBYTES];
  JdbcTemplate db;
  CodiVaultCipher cipher;
  ApplicationEventPublisher publisher;
  int keyStatus = 200;
  int putStatus = 201;

  @BeforeEach
  void setUp() {
    db = new JdbcTemplate(new DriverManagerDataSource(
        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
    db.execute("CREATE TABLE codi_worker_connections(user_id BIGINT PRIMARY KEY, claude_token_sealed TEXT, github_token_sealed TEXT,"
        + " status VARCHAR(20), status_reason VARCHAR(200), secret_synced_at TIMESTAMP, test_sent_at TIMESTAMP,"
        + " test_passed_at TIMESTAMP, updated_at TIMESTAMP)");
    byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    cipher = new CodiVaultCipher(Base64.getEncoder().encodeToString(key));
    publisher = mock(ApplicationEventPublisher.class);
    CodiWorkerConnection.Sodium.BOX.cryptoBoxKeypair(publicKey, secretKey);
  }

  CodiWorkerConnection connection(String envToken) {
    CodiWorkerConnection.GitHub github = (method, path, token, body) -> {
      calls.add(new String[] {method, path, token, body});
      if ("GET".equals(method))
        return new CodiWorkerConnection.GitHub.Reply(keyStatus,
            "{\"key_id\":\"kid-1\",\"key\":\"" + Base64.getEncoder().encodeToString(publicKey) + "\"}");
      return new CodiWorkerConnection.GitHub.Reply(putStatus, "");
    };
    return new CodiWorkerConnection(db, cipher, github, publisher, "woori73/f2r-worker", envToken, clock);
  }

  String openSealedBox(String encryptedValue) {
    byte[] sealed = Base64.getDecoder().decode(encryptedValue);
    byte[] plain = new byte[sealed.length - Box.SEALBYTES];
    assertThat(CodiWorkerConnection.Sodium.BOX.cryptoBoxSealOpen(plain, sealed, sealed.length, publicKey, secretKey)).isTrue();
    return new String(plain, StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName("given 두 토큰 / when 저장 / then DB에는 금고 암호문만 남고 화면 상태에는 값이 없다")
  void saveStoresCiphertextOnly() {
    // given
    var connection = connection("");

    // when
    var status = connection.save(ADMIN, CLAUDE, GITHUB);

    // then
    var row = db.queryForMap("SELECT * FROM codi_worker_connections WHERE user_id=7");
    String claudeSealed = (String) row.get("CLAUDE_TOKEN_SEALED");
    String githubSealed = (String) row.get("GITHUB_TOKEN_SEALED");
    assertThat(row.values().toString()).doesNotContain(CLAUDE).doesNotContain(GITHUB);
    assertThat(new String(cipher.open(claudeSealed, CodiWorkerConnection.aad(7L, "claude")), StandardCharsets.UTF_8)).isEqualTo(CLAUDE);
    assertThat(new String(cipher.open(githubSealed, CodiWorkerConnection.aad(7L, "github")), StandardCharsets.UTF_8)).isEqualTo(GITHUB);
    assertThat(status.connected()).isTrue();
    assertThat(status.label()).isEqualTo("연결됨");
    assertThat(status.toString()).doesNotContain(CLAUDE).doesNotContain(GITHUB);
  }

  @Test
  @DisplayName("given 저장소 공개키 / when 저장 / then GitHub secrets API에 sealed box로 암호화한 Claude 토큰을 넣고 남은 작업 재호출을 알린다")
  void secretSyncSendsEncryptedValue() {
    // given
    var connection = connection("");

    // when
    connection.save(ADMIN, CLAUDE, GITHUB);

    // then
    assertThat(calls).hasSize(2);
    assertThat(calls.get(0)[1]).isEqualTo("/repos/woori73/f2r-worker/actions/secrets/public-key");
    assertThat(calls.get(1)[0]).isEqualTo("PUT");
    assertThat(calls.get(1)[1]).isEqualTo("/repos/woori73/f2r-worker/actions/secrets/CLAUDE_CODE_OAUTH_TOKEN");
    assertThat(calls.get(1)[2]).isEqualTo(GITHUB);
    assertThat(calls.get(1)[3]).doesNotContain(CLAUDE);
    var body = JSON.readTree(calls.get(1)[3]);
    assertThat(body.path("key_id").asText()).isEqualTo("kid-1");
    assertThat(openSealedBox(body.path("encrypted_value").asText())).isEqualTo(CLAUDE);
    verify(publisher).publishEvent(new CodiWorkerConnection.Reconnected(7L));
  }

  @Test
  @DisplayName("given 만료된 GitHub 토큰(401) / when 저장 / then 끊김+이유 한 줄, 호출용 값 없음, 코디가 알릴 이유가 있다")
  void expiredGithubTokenShowsDisconnected() {
    // given
    var connection = connection("");
    keyStatus = 401;

    // when
    var status = connection.save(ADMIN, CLAUDE, GITHUB);

    // then
    assertThat(status.connected()).isFalse();
    assertThat(status.label()).isEqualTo("끊김");
    assertThat(status.reason()).isEqualTo(CodiWorkerConnection.REASON_GITHUB_AUTH);
    assertThat(connection.access()).isEmpty();
    assertThat(connection.brokenReason()).contains(CodiWorkerConnection.REASON_GITHUB_AUTH);
    verify(publisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("given 연결됨 / when 호출용 값을 꺼냄 / then 저장소·GitHub 토큰·연결 주인, 환경변수 토큰이 있으면 그 값이 이긴다")
  void accessUsesVaultUnlessEnvOverrides() {
    // given
    connection("").save(ADMIN, CLAUDE, GITHUB);

    // when
    var fromVault = connection("").access().orElseThrow();
    var fromEnv = connection("env-dispatch-token").access().orElseThrow();

    // then
    assertThat(fromVault).isEqualTo(new CodiWorkerConnection.Access("woori73/f2r-worker", GITHUB, 7L));
    assertThat(fromEnv.githubToken()).isEqualTo("env-dispatch-token");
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
  }

  @Test
  @DisplayName("given 처음 연결 / when 한 값만 / then 거부, 다시 연결 때는 빈 칸이 저장된 값을 그대로 쓴다")
  void firstSaveNeedsBothThenBlankKeepsStored() {
    // given
    var connection = connection("");
    assertThatThrownBy(() -> connection.save(ADMIN, CLAUDE, "")).isInstanceOf(ResponseStatusException.class);
    connection.save(ADMIN, CLAUDE, GITHUB);
    calls.clear();

    // when
    connection.save(ADMIN, "sk-ant-oat01-replaced-claude-token-0002", " ");

    // then
    assertThat(calls.get(1)[2]).isEqualTo(GITHUB);
    assertThat(openSealedBox(JSON.readTree(calls.get(1)[3]).path("encrypted_value").asText()))
        .isEqualTo("sk-ant-oat01-replaced-claude-token-0002");
  }

  @Test
  @DisplayName("given 관리자가 아닌 계정 / when 저장·상태 / then 403")
  void adminOnly() {
    // given
    var tutor = new AuthenticatedPrincipal(8L, "tutor", "TUTOR");
    var connection = connection("");

    // when + then
    assertThatThrownBy(() -> connection.save(tutor, CLAUDE, GITHUB)).isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("403");
    assertThatThrownBy(() -> connection.status(tutor)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 끊긴 연결 / when 시험 작업 성공 알림 / then 연결됨으로 돌리고 남은 작업 재호출을 알린다")
  void testPassedReconnects() {
    // given
    var connection = connection("");
    connection.save(ADMIN, CLAUDE, GITHUB);
    connection.markDisconnected(7L, CodiWorkerConnection.REASON_CLAUDE);

    // when
    connection.testPassed(7L);

    // then
    var status = connection.status(ADMIN);
    assertThat(status.connected()).isTrue();
    assertThat(status.testPassedAt()).isEqualTo("2026-12-11 15:00");
    verify(publisher, org.mockito.Mockito.times(2)).publishEvent(new CodiWorkerConnection.Reconnected(7L));
  }
}
