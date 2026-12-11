package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.access.AccessDeniedException;

class VaultBackupTest {
  static final String KEY_VALUE = "fake-anthropic-value-0001";
  static final String SITE_PASSWORD = "fake-site-password-0002";
  static final String REPO = "owner/private-worker";
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "owner", "ADMIN", null);

  final CodiVaultCipher cipher = new CodiVaultCipher(CodiVaultCipherTest.TEST_KEY);
  final FakeGitHub gh = new FakeGitHub();

  static JdbcTemplate emptyDb() {
    DriverManagerDataSource ds = new DriverManagerDataSource(
        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
    JdbcTemplate db = new JdbcTemplate(ds);
    db.execute("CREATE TABLE service_keys (key_name VARCHAR(64) PRIMARY KEY, key_version INT NOT NULL, cipher_text TEXT NULL,"
        + " updated_by BIGINT NOT NULL, updated_at DATETIME(6) NOT NULL, github_synced_at DATETIME(6) NULL, github_status VARCHAR(200) NULL)");
    db.execute("CREATE TABLE codi_vault_items (id VARCHAR(36) PRIMARY KEY, academy_id BIGINT NOT NULL, kind VARCHAR(16) NOT NULL,"
        + " label VARCHAR(60) NOT NULL, hint VARCHAR(40) NOT NULL, expires_on DATE NULL, key_version INT NOT NULL,"
        + " cipher_text MEDIUMTEXT NOT NULL, created_by BIGINT NOT NULL, created_at DATETIME(6) NOT NULL, last_used_at DATETIME(6) NULL,"
        + " field VARCHAR(32) NULL, site VARCHAR(100) NULL, expires_at DATETIME(6) NULL, updated_at DATETIME(6) NULL, site_code VARCHAR(24) NULL)");
    return db;
  }

  JdbcTemplate seededDb() {
    JdbcTemplate db = emptyDb();
    db.update("INSERT INTO service_keys VALUES (?,?,?,?,?,NULL,NULL)", "ANTHROPIC_API_KEY", 1,
        cipher.seal(KEY_VALUE.getBytes(StandardCharsets.UTF_8), ServiceKeySecret.aad("ANTHROPIC_API_KEY")), 1L,
        "2026-12-11 10:00:00");
    db.update("INSERT INTO codi_vault_items (id,academy_id,kind,label,hint,expires_on,key_version,cipher_text,created_by,created_at,site_code)"
            + " VALUES (?,?,?,?,?,?,?,?,?,?,?)", "item-1", 12L, "PASSWORD", "홈택스", "아이디 ab***", "2027-01-31", 1,
        cipher.seal(("{\"password\":\"" + SITE_PASSWORD + "\"}").getBytes(StandardCharsets.UTF_8), "codi-vault:v1:12:PASSWORD:item-1"),
        1L, "2026-12-10 09:00:00", "HOMETAX");
    db.update("INSERT INTO codi_vault_items (id,academy_id,kind,label,hint,key_version,cipher_text,created_by,created_at)"
        + " VALUES ('s-1',12,'SESSION','로그인 유지','',1,'x',1,'2026-12-10 09:00:00')");
    return db;
  }

  VaultBackup backup(JdbcTemplate db) {
    gh.privateRepos.put(REPO, true);
    ServiceKeys keys = new ServiceKeys(mock(ServiceKeySecretRepository.class), cipher, REPO,
        name -> name.equals("F2R_WORKER_DISPATCH_TOKEN") ? "fake-env-token" : null, Clock.systemUTC());
    return new VaultBackup(db, cipher, new GithubPrivateRepo(gh), keys);
  }

  @Test
  @DisplayName("given 알려진 값을 넣은 금고 when 백업 파일을 만들면 then 그 값은 바이트 어디에도 없고 암호문·이름만 있다")
  void backupHasNoPlaintext() {
    // given
    VaultBackup backup = backup(seededDb());
    // when
    backup.pushQuietly();
    byte[] bytes = gh.files.get(REPO + ":" + VaultBackup.PATH);
    // then
    String text = new String(bytes, StandardCharsets.UTF_8);
    assertThat(text).doesNotContain(KEY_VALUE).doesNotContain(SITE_PASSWORD).doesNotContain("SESSION")
        .contains("ANTHROPIC_API_KEY").contains("홈택스");
    assertThat(new String(bytes, StandardCharsets.ISO_8859_1)).doesNotContain(KEY_VALUE);
    assertThat(Base64.getEncoder().encodeToString(bytes)).doesNotContain(Base64.getEncoder().encodeToString(
        KEY_VALUE.getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  @DisplayName("given 백업 파일 when 빈 DB에 되살리면 then 같은 마스터 키로 원래 값이 열리고 다시 해도 덮어쓰지 않는다")
  void restoreRoundTrip() {
    // given
    backup(seededDb()).pushQuietly();
    JdbcTemplate fresh = emptyDb();
    VaultBackup target = backup(fresh);
    // when
    VaultBackup.Restored restored = target.restoreFromGithub(ADMIN, null);
    VaultBackup.Restored again = target.restoreFromGithub(ADMIN, null);
    // then
    assertThat(restored).isEqualTo(new VaultBackup.Restored(1, 1, 0));
    assertThat(again).isEqualTo(new VaultBackup.Restored(0, 0, 2));
    String key = fresh.queryForObject("SELECT cipher_text FROM service_keys WHERE key_name='ANTHROPIC_API_KEY'", String.class);
    assertThat(new String(cipher.open(key, ServiceKeySecret.aad("ANTHROPIC_API_KEY")), StandardCharsets.UTF_8)).isEqualTo(KEY_VALUE);
    Map<String, Object> item = fresh.queryForMap("SELECT * FROM codi_vault_items WHERE id='item-1'");
    assertThat(new String(cipher.open((String) item.get("CIPHER_TEXT"), "codi-vault:v1:12:PASSWORD:item-1"), StandardCharsets.UTF_8))
        .contains(SITE_PASSWORD);
    assertThat(item.get("SITE_CODE")).isEqualTo("HOMETAX");
  }

  @Test
  @DisplayName("given 다른 마스터 키의 서버 when 되살리기 then 한 줄도 넣지 않는다")
  void restoreRefusesOtherMasterKey() {
    // given
    backup(seededDb()).pushQuietly();
    JdbcTemplate fresh = emptyDb();
    CodiVaultCipher other = new CodiVaultCipher(Base64.getEncoder().encodeToString(new byte[] {
        1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32}));
    ServiceKeys keys = new ServiceKeys(mock(ServiceKeySecretRepository.class), other, REPO,
        name -> "fake-env-token", Clock.systemUTC());
    VaultBackup target = new VaultBackup(fresh, other, new GithubPrivateRepo(gh), keys);
    // when / then
    assertThatThrownBy(() -> target.restoreFromGithub(ADMIN, null)).isInstanceOf(IllegalArgumentException.class);
    assertThat(fresh.queryForObject("SELECT COUNT(*) FROM service_keys", Integer.class)).isZero();
  }

  @Test
  @DisplayName("given 작업자 저장소가 공개 when 백업 then 올리지 않고 이유를 남긴다")
  void backupRefusesPublicRepo() {
    // given
    VaultBackup backup = backup(seededDb());
    gh.privateRepos.put(REPO, false);
    // when
    String status = backup.pushQuietly();
    // then
    assertThat(status).contains(GithubPrivateRepo.REASON_PUBLIC);
    assertThat(gh.puts()).isZero();
    assertThat(gh.files).isEmpty();
  }

  @Test
  @DisplayName("given DB에 남은 예전 Claude 구독 토큰 줄 when 백업 파일을 만들면 then 그 줄은 이름·암호문 모두 빠진다")
  void backupExcludesClaudeSubscriptionToken() {
    // given
    JdbcTemplate db = seededDb();
    String sealed = cipher.seal("fake-claude-oauth-0003".getBytes(StandardCharsets.UTF_8),
        ServiceKeySecret.aad("CLAUDE_CODE_OAUTH_TOKEN"));
    db.update("INSERT INTO service_keys VALUES (?,?,?,?,?,NULL,NULL)", "CLAUDE_CODE_OAUTH_TOKEN", 1, sealed, 1L,
        "2026-12-11 10:00:00");
    VaultBackup backup = backup(db);
    // when
    backup.pushQuietly();
    String text = new String(gh.files.get(REPO + ":" + VaultBackup.PATH), StandardCharsets.UTF_8);
    // then
    assertThat(text).doesNotContain("CLAUDE_CODE_OAUTH_TOKEN").doesNotContain(sealed).contains("ANTHROPIC_API_KEY");
  }

  @Test
  @DisplayName("given 예전 백업에 Claude 구독 토큰 줄이 있음 when 되살리기 then 그 줄은 넣지 않고 건너뛴다")
  void restoreSkipsClaudeSubscriptionToken() {
    // given
    String sealed = cipher.seal("fake-claude-oauth-0004".getBytes(StandardCharsets.UTF_8),
        ServiceKeySecret.aad("CLAUDE_CODE_OAUTH_TOKEN"));
    String old = "{\"format\":\"" + VaultBackup.FORMAT + "\",\"version\":1,\"service_keys\":[{\"key_name\":"
        + "\"CLAUDE_CODE_OAUTH_TOKEN\",\"key_version\":1,\"cipher_text\":\"" + sealed + "\",\"updated_by\":1,"
        + "\"updated_at\":\"2026-12-11T10:00\"}],\"codi_vault_items\":[]}";
    JdbcTemplate fresh = emptyDb();
    // when
    VaultBackup.Restored restored = backup(fresh).restore(old.getBytes(StandardCharsets.UTF_8));
    // then
    assertThat(restored).isEqualTo(new VaultBackup.Restored(0, 0, 1));
    assertThat(fresh.queryForObject("SELECT COUNT(*) FROM service_keys", Integer.class)).isZero();
  }

  @Test
  @DisplayName("given 관리자가 아님 when 되살리기·상태 then 거절된다")
  void nonAdminDenied() {
    VaultBackup backup = backup(emptyDb());
    AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(2L, "t", "TUTOR", null);
    assertThatThrownBy(() -> backup.restoreFromGithub(tutor, null)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> backup.status(tutor)).isInstanceOf(AccessDeniedException.class);
  }
}
