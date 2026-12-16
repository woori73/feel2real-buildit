package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;

import java.util.TimeZone;
import org.junit.Test;

public class CodiAlarmTest {
  private static final TimeZone SEOUL = TimeZone.getTimeZone("Asia/Seoul");

  @Test
  public void nextAtIsLaterTodayWhenStillAhead() {
    // given: 12/16 07:00
    long now = PhoneIntent.epochMillis("2026-12-16T07:00", SEOUL);
    // when
    long at = CodiAlarm.nextAt(now, 10, 33, SEOUL);
    // then
    assertEquals(PhoneIntent.epochMillis("2026-12-16T10:33", SEOUL), at);
  }

  @Test
  public void nextAtIsTomorrowWhenPassed() {
    // given: 12/16 11:00
    long now = PhoneIntent.epochMillis("2026-12-16T11:00", SEOUL);
    // when
    long at = CodiAlarm.nextAt(now, 10, 33, SEOUL);
    // then
    assertEquals(PhoneIntent.epochMillis("2026-12-17T10:33", SEOUL), at);
  }

  @Test
  public void labelShowsDayOfWeek() {
    // given / when
    String label = CodiAlarm.label(PhoneIntent.epochMillis("2026-12-24T10:33", SEOUL), SEOUL);
    // then
    assertEquals("12/24(목) 10:33", label);
  }
}
