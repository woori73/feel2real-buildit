package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

/** 바깥 AI 연결의 「마지막 사용」: 열쇠로 들어올 때 1분에 한 번만 남기고, 금고 화면이 연결마다 읽는다. 값은 모두 가짜다. */
class McpOAuthLastUsedTest {
  static final String TOUCH = "UPDATE mcp_grants SET last_used_at=?";
  final JdbcTemplate db = mock(JdbcTemplate.class);
  final UserRepository users = mock(UserRepository.class);
  final AdminSessionValidator stamps = mock(AdminSessionValidator.class);
  final McpOAuth oauth = new McpOAuth(db, users, stamps, JsonMapper.builder().build());
  final Instant now = Instant.parse("2026-12-13T00:30:00Z");

  @Test
  void givenFirstUse_whenTouching_thenWritesTimeOnlyIfOlderThanOneMinuteAndKeepsExpiry() {
    // given / when
    oauth.touch("g1", now);

    // then
    verify(db).update(startsWith(TOUCH + ", expires_at=expires_at WHERE id=?"), eq(Timestamp.from(now)), eq("g1"),
        eq(Timestamp.from(now.minus(1, ChronoUnit.MINUTES))));
  }

  @Test
  void givenTouchedSecondsAgo_whenTouchingAgain_thenNoSecondWriteUntilAMinutePasses() {
    // given
    oauth.touch("g1", now);

    // when
    oauth.touch("g1", now.plusSeconds(30));
    oauth.touch("g2", now.plusSeconds(30));
    oauth.touch("g1", now.plusSeconds(61));

    // then
    verify(db, times(2)).update(startsWith(TOUCH), any(), eq("g1"), any());
    verify(db).update(startsWith(TOUCH), any(), eq("g2"), any());
  }

  @Test
  void givenDatabaseHiccup_whenTouching_thenConnectionIsNotBlocked() {
    // given
    when(db.update(startsWith(TOUCH), any(Object[].class))).thenThrow(new QueryTimeoutException("slow"));

    // when / then
    oauth.touch("g1", now);
  }

  @Test
  void givenValidAccessToken_whenAuthenticating_thenConnectionUseIsRecorded() {
    // given
    ReflectionTestUtils.setField(oauth, "enabled", true);
    when(db.queryForList(startsWith("SELECT grant_id FROM mcp_tokens"), any(Object[].class)))
        .thenReturn(List.of(Map.of("grant_id", "g1")));
    var grant = new HashMap<String, Object>();
    grant.put("id", "g1"); grant.put("user_id", 7L); grant.put("user_role", "TUTOR");
    grant.put("credential_stamp", "stamp-7"); grant.put("scopes", "studio:read"); grant.put("revoked", false);
    grant.put("expires_at", Timestamp.from(Instant.now().plus(10, ChronoUnit.DAYS)));
    grant.put("created_at", Timestamp.from(Instant.now().minus(1, ChronoUnit.DAYS)));
    when(db.queryForList(startsWith("SELECT * FROM mcp_grants"), any(Object[].class))).thenReturn(List.of(grant));
    when(users.findById(7L)).thenReturn(Optional.of(User.builder()
        .loginId("synthetic-owner").password("{synthetic}").name("테스트").nickname("t").role(Role.TUTOR).build()));
    when(stamps.stampFor(7L)).thenReturn("stamp-7");

    // when
    var identity = oauth.authenticate("Bearer synthetic-access");

    // then
    assertThat(identity.grantId()).isEqualTo("g1");
    verify(db).update(startsWith(TOUCH), any(), eq("g1"), any());
  }

  @Test
  void givenInvalidAccessToken_whenAuthenticating_thenNothingIsRecorded() {
    // given
    ReflectionTestUtils.setField(oauth, "enabled", true);
    when(db.queryForList(startsWith("SELECT grant_id FROM mcp_tokens"), any(Object[].class))).thenReturn(List.of());

    // when / then
    assertThatThrownBy(() -> oauth.authenticate("Bearer synthetic-wrong")).hasMessageContaining("401");
    verify(db, never()).update(startsWith(TOUCH), any(Object[].class));
  }

  @Test
  void givenOwnerWithUsedConnection_whenReadingLastUse_thenMapsConnectionIdToTime() throws Exception {
    // given
    ResultSet row = mock(ResultSet.class);
    when(row.getString("id")).thenReturn("g1");
    when(row.getTimestamp("last_used_at")).thenReturn(Timestamp.from(now));
    doAnswer(inv -> {
      ((RowCallbackHandler) inv.getArgument(1)).processRow(row);
      return null;
    }).when(db).query(startsWith("SELECT id, last_used_at FROM mcp_grants WHERE user_id=?"), any(RowCallbackHandler.class),
        eq(7L));

    // when
    Map<String, Instant> used = oauth.lastUsedAt(new AuthenticatedPrincipal(7L, "owner", "TUTOR"));

    // then
    assertThat(used).containsExactly(Map.entry("g1", now));
  }

  @Test
  void givenNoLogin_whenReadingLastUse_thenUnauthorized() {
    // given / when / then
    assertThatThrownBy(() -> oauth.lastUsedAt(null)).hasMessageContaining("401");
    verifyNoInteractions(db);
  }
}
