package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class McpOAuthRenewalTest {
  static final Instant CREATED = Instant.parse("2026-12-01T00:00:00Z");

  @Test
  void givenRecentConnection_whenRefreshed_thenExpiryMovesToThirtyDaysFromNow() {
    // given
    Instant now = CREATED.plus(Duration.ofDays(40));
    // when
    Instant expiry = McpOAuth.slidingExpiry(CREATED, now);
    // then
    assertEquals(now.plus(Duration.ofDays(30)), expiry);
  }

  @Test
  void givenConnectionNearMaxLifetime_whenRefreshed_thenExpiryCappedAt180Days() {
    // given
    Instant now = CREATED.plus(Duration.ofDays(170));
    // when
    Instant expiry = McpOAuth.slidingExpiry(CREATED, now);
    // then
    assertEquals(CREATED.plus(Duration.ofDays(180)), expiry);
  }

  @Test
  void givenMoreThanSevenDaysLeft_whenNoticeChecked_thenNoNotice() {
    // given
    Instant now = CREATED.plus(Duration.ofDays(172)).minusSeconds(1);
    // when
    String notice = McpOAuth.renewalNotice(CREATED, now);
    // then
    assertNull(notice);
  }

  @Test
  void givenThreeDaysLeft_whenNoticeChecked_thenNoticeSaysThreeDaysAndHowToReconnect() {
    // given
    Instant now = CREATED.plus(Duration.ofDays(177));
    // when
    String notice = McpOAuth.renewalNotice(CREATED, now);
    // then
    assertNotNull(notice);
    assertTrue(notice.contains("3일 뒤"));
    assertTrue(notice.contains("다시 연결"));
  }

  @Test
  void givenLessThanOneDayLeft_whenNoticeChecked_thenRoundsUpToOneDay() {
    // given
    Instant now = CREATED.plus(Duration.ofDays(180)).minus(Duration.ofHours(2));
    // when
    String notice = McpOAuth.renewalNotice(CREATED, now);
    // then
    assertTrue(notice.contains("1일 뒤"));
  }

  @Test
  void givenMaxLifetimePassed_whenNoticeChecked_thenNoNotice() {
    // given
    Instant now = CREATED.plus(Duration.ofDays(181));
    // when
    String notice = McpOAuth.renewalNotice(CREATED, now);
    // then
    assertNull(notice);
  }
}
