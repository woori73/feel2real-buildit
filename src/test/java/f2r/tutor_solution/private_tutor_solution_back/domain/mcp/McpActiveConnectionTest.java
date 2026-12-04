package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.server.ResponseStatusException;

class McpActiveConnectionTest {
  @Test
  void givenCurrentAndInvalidGrants_whenCheckingOwnAccount_thenOnlyAnActiveGrantCounts() {
    // given
    var db = new JdbcTemplate(new DriverManagerDataSource(
        "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
    db.execute("CREATE TABLE mcp_grants(user_id BIGINT, revoked BOOLEAN, expires_at TIMESTAMP,"
        + " user_role VARCHAR(12), credential_stamp VARCHAR(24))");
    db.update("""
        INSERT INTO mcp_grants VALUES
        (2,FALSE,'2099-01-01','TUTOR','current'), (1,TRUE,'2099-01-01','TUTOR','current'),
        (1,FALSE,'2000-01-01','TUTOR','current'), (1,FALSE,'2099-01-01','ADMIN','current'),
        (1,FALSE,'2099-01-01','TUTOR','old')
        """);
    var stamps = mock(AdminSessionValidator.class);
    when(stamps.stampFor(1L)).thenReturn("current");
    var controller = new McpOAuthController(new McpOAuth(db, null, stamps, null), null);
    var principal = new AuthenticatedPrincipal(1L, "owner", "TUTOR");

    // when
    var before = controller.activeConnection(principal);
    db.update("INSERT INTO mcp_grants VALUES (1,FALSE,'2099-01-01','TUTOR','current')");
    var after = controller.activeConnection(principal);

    // then
    assertEquals(Boolean.FALSE, before.getBody());
    assertEquals(Boolean.TRUE, after.getBody());
    assertEquals("no-store", after.getHeaders().getCacheControl());
  }

  @Test
  void givenNoSession_whenCheckingConnection_thenUnauthorized() {
    // given
    var controller = new McpOAuthController(new McpOAuth(null, null, null, null), null);
    // when
    var error = assertThrows(ResponseStatusException.class, () -> controller.activeConnection(null));
    // then
    assertEquals(401, error.getStatusCode().value());
  }
}
