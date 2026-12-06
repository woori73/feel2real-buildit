package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class McpConnectionDisconnectedTest {
  @Test
  void givenSameRoleAndStamp_whenChecked_thenConnected() {
    // given
    boolean revoked = false;
    // when
    boolean result = McpOAuth.disconnected(revoked, "ADMIN", "ADMIN", "s1", "ADMIN", "s1");
    // then
    assertFalse(result);
  }

  @Test
  void givenRevokedGrant_whenChecked_thenDisconnected() {
    // given
    boolean revoked = true;
    // when
    boolean result = McpOAuth.disconnected(revoked, "ADMIN", "ADMIN", "s1", "ADMIN", "s1");
    // then
    assertTrue(result);
  }

  @Test
  void givenPasswordChanged_whenChecked_thenDisconnected() {
    // given: 비밀번호를 바꾸면 현재 stamp가 달라진다
    String currentStamp = "s2";
    // when
    boolean result = McpOAuth.disconnected(false, "TUTOR", "TUTOR", "s1", "TUTOR", currentStamp);
    // then
    assertTrue(result);
  }

  @Test
  void givenRoleChanged_whenChecked_thenDisconnected() {
    // given
    String currentRole = "STUDENT";
    // when
    boolean result = McpOAuth.disconnected(false, "TUTOR", currentRole, "s1", "TUTOR", "s1");
    // then
    assertTrue(result);
  }

  @Test
  void givenMissingStamp_whenChecked_thenDisconnected() {
    // given
    String currentStamp = null;
    // when
    boolean result = McpOAuth.disconnected(false, "TUTOR", "TUTOR", "s1", "TUTOR", currentStamp);
    // then
    assertTrue(result);
  }
}
