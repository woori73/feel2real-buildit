package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.TimeZone;
import org.junit.Test;

/** 휴대폰 기본 기능(공식 intent) 값 검사. 시험 값은 모두 가명이고 실제 번호·주소는 쓰지 않는다. */
public class PhoneIntentTest {
  static final TimeZone SEOUL = TimeZone.getTimeZone("Asia/Seoul");
  static final String TEXT = "내일 수업은 휴강입니다. 보강 일정은 따로 안내드릴게요.";

  static PhoneIntent of(String app, String action, String target, String message, String when, String minutes) {
    return PhoneIntent.of(app, action, target, message, when, minutes, "", SEOUL);
  }

  @Test
  public void givenAlarmAndTimer_whenValid_thenClockValues() {
    // when
    var alarm = of("ALARM", "SET", "등원 준비", "", "7:30", "");
    var timer = of("TIMER", "START", "", "", "", "5");
    // then
    assertEquals(PhoneIntent.Kind.ALARM, alarm.kind);
    assertEquals(7, alarm.hour);
    assertEquals(30, alarm.minute);
    assertEquals("등원 준비", alarm.title);
    assertEquals(300, timer.seconds);
    assertEquals(PhoneIntent.Pick.NONE, alarm.pick());
  }

  @Test
  public void givenCalendar_whenLocalTime_thenSeoulMillisAndDefaultHour() {
    var event = of("CALENDAR", "ADD", "예시 상담", "메모", "2026-12-11T15:00", "");
    // 2026-12-11 15:00 KST = 06:00 UTC
    assertEquals(1796968800000L, event.beginMillis);
    assertEquals(event.beginMillis + 3_600_000L, event.endMillis);
    assertEquals("메모", event.text);
    assertEquals(-1, PhoneIntent.epochMillis("2026-02-30T15:00", SEOUL));
  }

  @Test
  public void givenNavigate_whenOpened_thenKoreanMapsFirstThenGeo() {
    // given
    var route = of("NAVIGATE", "ROUTE", "예시 학원 A동", "", "", "");
    // when
    var uris = route.mapUris("kr.co.feel2real.codi");
    // then
    assertEquals(PhoneIntent.Kind.MAP_ROUTE, route.kind);
    assertEquals(3, uris.size());
    assertTrue(uris.get(0).startsWith("nmap://search?query="));
    assertTrue(uris.get(0).endsWith("&appname=kr.co.feel2real.codi"));
    assertTrue(uris.get(1).startsWith("kakaomap://search?q="));
    assertTrue(uris.get(2).startsWith("geo:0,0?q="));
    for (String uri : uris) assertFalse(uri.contains(" "));
    assertFalse(String.join("", uris).contains("google.navigation"));
    assertEquals(PhoneIntent.Kind.MAP_SEARCH, of("NAVIGATE", "SEARCH", "카페", "", "", "").kind);
  }

  @Test
  public void givenDialSmsEmail_thenRecipientPickedOnDeviceAndUsedOnlyInUri() {
    // given: 서버 값에는 받는 사람을 부르는 말만 있다
    var dial = of("PHONE", "DIAL", "예시 어머님", "", "", "");
    var sms = of("SMS", "COMPOSE", "예시 어머님", TEXT, "", "");
    var mail = PhoneIntent.of("EMAIL", "COMPOSE", "예시 학부모", TEXT, "", "", "설명회 안내", SEOUL);
    // then: 연락처 선택으로 고른다
    assertEquals(PhoneIntent.Pick.PHONE, dial.pick());
    assertEquals(PhoneIntent.Pick.PHONE, sms.pick());
    assertEquals(PhoneIntent.Pick.EMAIL, mail.pick());
    assertTrue(dial.pickPrompt().contains("예시 어머님"));
    // 고른 값(기기 안)으로만 주소를 만든다
    assertEquals("tel:0100000000", dial.recipientUri("010-000-0000"));
    assertEquals("smsto:0100000000", sms.recipientUri("010 000 0000"));
    assertEquals("mailto:someone@example.com", mail.recipientUri("someone@example.com"));
    assertNull(sms.recipientUri(""));
    assertNull(mail.recipientUri("주소 아님"));
    assertEquals("설명회 안내", mail.subject);
  }

  @Test
  public void givenServerValues_whenNumberAddressOrInvalid_thenNothingOpens() {
    assertNull(of("SMS", "COMPOSE", "010-0000-0000", TEXT, "", ""));
    assertNull(of("SMS", "COMPOSE", "예시", "someone@example.com 로 보내요", "", ""));
    assertNull(of("PHONE", "DIAL", "01000000000", "", "", ""));
    assertNull(of("SMS", "COMPOSE", "예시", "", "", ""));
    assertNull(of("ALARM", "SET", "", "", "25:00", ""));
    assertNull(of("ALARM", "SET", "", "", "아침", ""));
    assertNull(of("TIMER", "START", "", "", "", "0"));
    assertNull(of("CALENDAR", "ADD", "", "", "2026-12-11T15:00", ""));
    assertNull(of("CALENDAR", "ADD", "상담", "", "금요일", ""));
    assertNull(of("NAVIGATE", "ROUTE", "", "", "", ""));
    assertNull(of("KAKAOTALK", "SEND", "방", TEXT, "", ""));
    assertFalse(PhoneIntent.handles("KAKAOTALK"));
    assertTrue(PhoneIntent.handles("SMS"));
  }
}
