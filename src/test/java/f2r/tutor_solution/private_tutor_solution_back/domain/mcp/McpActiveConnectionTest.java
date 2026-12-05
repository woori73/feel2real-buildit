package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

class McpActiveConnectionTest {
  @Test
  void givenMultipleAccountsAndOldCredentials_whenRequestingStatus_thenReturnOnlyOwnSafeHistory() {
    // given
    var db = new JdbcTemplate(new DriverManagerDataSource(
        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
    db.execute("CREATE TABLE users(user_id BIGINT, role VARCHAR(16))");
    db.execute("CREATE TABLE mcp_clients(id VARCHAR(10), name VARCHAR(24))");
    db.execute("CREATE TABLE mcp_grants(id VARCHAR(10), client_id VARCHAR(10), user_id BIGINT,"
        + " revoked BOOLEAN, expires_at TIMESTAMP, created_at TIMESTAMP, user_role VARCHAR(16), credential_stamp VARCHAR(24))");
    db.update("INSERT INTO users VALUES (1,'TUTOR'),(2,'ADMIN')");
    db.update("INSERT INTO mcp_clients VALUES ('c','코디')");
    db.update("""
        INSERT INTO mcp_grants VALUES
        ('other','c',2,FALSE,'2030-01-01','2029-12-06','ADMIN','current'),
        ('valid','c',1,FALSE,'2030-01-01','2029-12-05','TUTOR','current'),
        ('revoked','c',1,TRUE,'2030-01-01','2029-12-04','TUTOR','current'),
        ('old-role','c',1,FALSE,'2030-01-01','2029-12-03','ADMIN','current'),
        ('old-stamp','c',1,FALSE,'2030-01-01','2029-12-02','TUTOR','previous')
        """);
    var stamps = mock(AdminSessionValidator.class);
    when(stamps.stampFor(1L)).thenReturn("current");
    var controller = new McpOAuthController(new McpOAuth(db, null, stamps, null), null);
    // when
    var response = controller.connectionStatus(new AuthenticatedPrincipal(1L, "owner", "TUTOR"));
    var rows = response.getBody();
    // then
    assertEquals(4, rows.size());
    assertEquals("valid", rows.getFirst().id());
    assertFalse(rows.getFirst().revoked());
    assertTrue(rows.subList(1, 4).stream().allMatch(McpConnectionStatus::revoked));
    assertEquals("no-store", response.getHeaders().getCacheControl());
    var json = new ObjectMapper().valueToTree(rows.getFirst());
    assertEquals(rows.getFirst().expires_at(), Instant.parse(json.get("expires_at").asString()));
    var fields = json.propertyNames();
    assertEquals(java.util.Set.of("id","name","revoked","created_at","expires_at"), java.util.Set.copyOf(fields));
  }

  @Test
  void givenNoSession_whenRequestingHistory_thenUnauthorized() {
    // given
    var controller = new McpOAuthController(new McpOAuth(null, null, null, null), null);
    // when
    var error = assertThrows(ResponseStatusException.class, () -> controller.connectionStatus(null));
    // then
    assertEquals(401, error.getStatusCode().value());
  }

  @Test
  void givenSlidingExpiryAndHardLimit_whenDisplayingStatus_thenUseKoreanDateAndSevenDayBoundary() {
    // given
    var start = Instant.parse("2026-01-01T16:00:00Z");
    var limit = start.plus(180, ChronoUnit.DAYS);
    var recent = new McpConnectionStatus("1", "코디", false, start, start.plus(30, ChronoUnit.DAYS));
    var renewed = new McpConnectionStatus("2", "코디", false, start, limit);
    var revoked = new McpConnectionStatus("3", "코디", true, start, limit);
    // when / then
    assertEquals(new McpConnectionStatus.Display("연결됨", "2월 1일까지 유지(쓰면 자동 연장)", false), recent.displayAt(start));
    assertEquals("끊김", recent.displayAt(recent.expires_at()).label());
    assertEquals("연결됨", renewed.displayAt(limit.minus(7, ChronoUnit.DAYS).minusSeconds(1)).label());
    assertEquals(new McpConnectionStatus.Display("곧 다시 연결", "7일 뒤 다시 연결 필요", true),
        renewed.displayAt(limit.minus(7, ChronoUnit.DAYS)));
    assertEquals("1일 뒤 다시 연결 필요", renewed.displayAt(limit.minusMillis(1)).detail());
    assertEquals("끊김", renewed.displayAt(limit).label());
    assertTrue(revoked.displayAt(start).reconnect());
  }
}
