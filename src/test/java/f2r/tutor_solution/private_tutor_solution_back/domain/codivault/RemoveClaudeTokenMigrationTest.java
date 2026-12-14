package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@DisplayName("V1214 — F2R DB에 남은 Claude 구독 토큰을 물리적으로 지운다")
class RemoveClaudeTokenMigrationTest {

  static JdbcTemplate beforeV1214() {
    DriverManagerDataSource ds = new DriverManagerDataSource(
        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
    JdbcTemplate db = new JdbcTemplate(ds);
    db.execute("CREATE TABLE users (user_id BIGINT PRIMARY KEY)");
    db.update("INSERT INTO users VALUES (7)");
    new ResourceDatabasePopulator(new ClassPathResource("db/migration/V1209__codi_worker_connection.sql"),
        new ClassPathResource("db/migration/V1211__service_keys.sql")).execute(ds);
    return db;
  }

  static void v1213(JdbcTemplate db) {
    new ResourceDatabasePopulator(new ClassPathResource("db/migration/V1214__remove_claude_token_from_f2r.sql"))
        .execute(db.getDataSource());
  }

  @Test
  @DisplayName("given 예전 Claude 토큰 줄(연결 칸·열쇠 한곳) / when V1214 / then 토큰 칸·줄은 사라지고 GitHub 토큰과 F2R이 넣은 마지막 시각만 남는다")
  void removesStoredClaudeToken() {
    // given
    JdbcTemplate db = beforeV1214();
    db.update("INSERT INTO codi_worker_connections(user_id,claude_token_sealed,github_token_sealed,status,secret_synced_at,updated_at)"
        + " VALUES (7,'sealed-claude-0001','sealed-github-0001','CONNECTED','2026-12-11 11:00:00','2026-12-11 11:00:00')");
    db.update("INSERT INTO service_keys(key_name,key_version,cipher_text,updated_by,updated_at,github_synced_at,github_status)"
        + " VALUES ('CLAUDE_CODE_OAUTH_TOKEN',1,'sealed-claude-0002',7,'2026-12-11 12:00:00','2026-12-11 12:00:00','GitHub에 넣음')");
    db.update("INSERT INTO service_keys(key_name,key_version,cipher_text,updated_by,updated_at)"
        + " VALUES ('ANTHROPIC_API_KEY',1,'sealed-anthropic-0003',7,'2026-12-11 12:00:00')");

    // when
    v1213(db);

    // then
    var connection = db.queryForMap("SELECT * FROM codi_worker_connections WHERE user_id=7");
    assertThat(connection).doesNotContainKeys("CLAUDE_TOKEN_SEALED", "SECRET_SYNCED_AT");
    assertThat(connection.get("GITHUB_TOKEN_SEALED")).isEqualTo("sealed-github-0001");
    assertThat(db.queryForList("SELECT key_name FROM service_keys", String.class)).containsExactly("ANTHROPIC_API_KEY");
    assertThat(db.queryForList("SELECT * FROM codi_worker_connections").toString()
        + db.queryForList("SELECT * FROM service_keys")).doesNotContain("sealed-claude");
    var legacy = db.queryForMap("SELECT * FROM codi_worker_legacy_claude_secret");
    assertThat(legacy.get("STATE")).isEqualTo("PENDING");
    assertThat(legacy.get("F2R_SYNCED_AT").toString()).startsWith("2026-12-11 12:00");
  }

  @Test
  @DisplayName("given F2R이 secret을 넣은 기록이 없음 / when V1214 / then 정리할 줄을 만들지 않는다")
  void nothingSyncedMeansNoCleanupRow() {
    // given
    JdbcTemplate db = beforeV1214();
    db.update("INSERT INTO codi_worker_connections(user_id,claude_token_sealed,github_token_sealed,status,updated_at)"
        + " VALUES (7,'sealed-claude-0001','sealed-github-0001','DISCONNECTED','2026-12-11 11:00:00')");

    // when
    v1213(db);

    // then
    assertThat(db.queryForObject("SELECT COUNT(*) FROM codi_worker_legacy_claude_secret", Integer.class)).isZero();
    assertThat(db.queryForMap("SELECT * FROM codi_worker_connections")).doesNotContainKey("CLAUDE_TOKEN_SEALED");
  }
}
