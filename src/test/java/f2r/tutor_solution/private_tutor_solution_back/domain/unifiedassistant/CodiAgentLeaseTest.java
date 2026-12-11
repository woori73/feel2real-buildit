package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRateLimit;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.InstantSource;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** 몇 분 걸리는 턴(사진 나눠 읽기)도 끝까지 자기 차례를 지킨다. 차례를 다른 요청이 가져가면 늘리지 않는다. */
class CodiAgentLeaseTest {
  private static final Instant NOW = Instant.parse("2026-12-11T05:00:00Z");

  private static CodiAgentConversation conversation(JdbcTemplate db) {
    return new CodiAgentConversation(mock(CodiMemories.class), mock(DashboardAttendanceService.class),
        mock(CodiMessages.class), mock(CodiAgentMcp.class), mock(McpRateLimit.class),
        mock(tools.jackson.databind.ObjectMapper.class), db, mock(TransactionTemplate.class), InstantSource.fixed(NOW));
  }

  @Test
  void givenTurnStillHoldsLease_whenRenewing_thenLeaseExtendsFiveMinutesFromNow() {
    // given
    var db = mock(JdbcTemplate.class);
    var room = UUID.randomUUID();
    String sql = "UPDATE codi_agent_rooms SET inflight_until=? WHERE id=? AND inflight_id=?";
    when(db.update(eq(sql), eq(Timestamp.from(NOW.plusSeconds(300))), eq(room.toString()), eq("lease-1"))).thenReturn(1);
    // when
    boolean renewed = conversation(db).renewLease(room, "lease-1");
    // then
    assertThat(renewed).isTrue();
    verify(db).update(sql, Timestamp.from(NOW.plusSeconds(300)), room.toString(), "lease-1");
    assertThat(CodiAgentConversation.LEASE_RENEW).isLessThan(java.time.Duration.ofSeconds(300));
  }

  @Test
  void givenLeaseTakenOrDatabaseDown_whenRenewing_thenNothingChangesAndTurnKeepsRunning() {
    // given
    var db = mock(JdbcTemplate.class);
    var room = UUID.randomUUID();
    when(db.update(anyString(), eq(Timestamp.from(NOW.plusSeconds(300))), eq(room.toString()), eq("old-lease"))).thenReturn(0);
    when(db.update(anyString(), eq(Timestamp.from(NOW.plusSeconds(300))), eq(room.toString()), eq("broken")))
        .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("down"));
    // when / then
    assertThat(conversation(db).renewLease(room, "old-lease")).isFalse();
    assertThat(conversation(db).renewLease(room, "broken")).isFalse();
  }
}
