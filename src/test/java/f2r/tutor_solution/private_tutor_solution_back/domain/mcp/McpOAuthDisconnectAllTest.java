package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

/** 「모든 연결 끊기」의 OAuth 폐기와, 원장·코디를 사칭하는 클라이언트 이름 막기. */
class McpOAuthDisconnectAllTest {
  final JdbcTemplate db = mock(JdbcTemplate.class);
  final McpOAuth oauth = new McpOAuth(db, mock(UserRepository.class), mock(AdminSessionValidator.class),
      JsonMapper.builder().build());
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");

  @Test
  void givenTwoOpenOutsideGrants_whenDisconnectingAll_thenBothRevokedForOwnerExceptCodiApp() {
    // given
    when(db.queryForList(contains("FROM mcp_grants"), eq(String.class), eq(7L), eq(CodiAgentConsent.CLIENT)))
        .thenReturn(List.of("g1", "g2"));
    when(db.update(startsWith("UPDATE mcp_grants"), anyString(), anyLong())).thenReturn(1);

    // when
    int count = oauth.disconnectAll(owner);

    // then
    assertThat(count).isEqualTo(2);
    verify(db).update(startsWith("UPDATE mcp_grants SET revoked=TRUE"), eq("g1"), eq(7L));
    verify(db).update(startsWith("UPDATE mcp_grants SET revoked=TRUE"), eq("g2"), eq(7L));
    verify(db, times(2)).update(startsWith("INSERT INTO mcp_audit"), any(), eq(7L), eq("oauth_revoke_all"), isNull(),
        eq("ALLOW"), eq(0L));
  }

  @Test
  void givenGrantAlreadyRevokedMeanwhile_whenDisconnectingAll_thenNotCounted() {
    // given
    when(db.queryForList(contains("FROM mcp_grants"), eq(String.class), eq(7L), eq(CodiAgentConsent.CLIENT)))
        .thenReturn(List.of("g1"));
    when(db.update(startsWith("UPDATE mcp_grants"), anyString(), anyLong())).thenReturn(0);

    // when / then
    assertThat(oauth.disconnectAll(owner)).isZero();
  }

  @Test
  void givenNoLogin_whenDisconnectingAll_thenUnauthorized() {
    // given / when / then
    assertThatThrownBy(() -> oauth.disconnectAll(null)).hasMessageContaining("401");
    verifyNoInteractions(db);
  }

  @Test
  void givenReservedClientName_whenRegistering_thenRejected() {
    // given
    ReflectionTestUtils.setField(oauth, "enabled", true);
    ReflectionTestUtils.setField(oauth, "redirects", List.of("https://claude.ai/api/mcp/auth_callback"));
    when(db.queryForObject(anyString(), eq(Long.class))).thenReturn(0L);

    // when / then
    for (String name : List.of("원장님", "코디", "Codi", "OWNER", "코디 전달")) {
      assertThatThrownBy(() -> oauth.register(Map.of("client_name", name,
          "redirect_uris", List.of("https://claude.ai/api/mcp/auth_callback"))))
          .hasMessageContaining("invalid_client_metadata");
    }
    verify(db, never()).update(startsWith("INSERT INTO mcp_clients"), anyString(), anyString(), anyString());
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenStoredReservedName_whenReadingClientName_thenShownAsMcpClient() {
    // given
    when(db.query(contains("SELECT c.name"), any(RowMapper.class), eq("g1"))).thenReturn(List.of("원장"));
    when(db.query(contains("SELECT c.name"), any(RowMapper.class), eq("g2"))).thenReturn(List.of("코디 앱"));

    // when / then
    assertThat(oauth.clientName("g1")).isEqualTo("MCP client");
    assertThat(oauth.clientName("g2")).isEqualTo("코디 앱");
  }
}
