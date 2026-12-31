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

  static final String APP = "kr.co.feel2real.codi";
  static final double[] SPOT = {37.5172363, 127.0473248}; // 가상의 목적지 좌표

  @Test
  public void givenNavigate_thenKindsAndEncodedGeoUri() {
    var route = of("NAVIGATE", "ROUTE", "예시 학원 A동", "", "", "");
    assertEquals(PhoneIntent.Kind.MAP_ROUTE, route.kind);
    assertFalse(route.mapUri().contains(" "));
    assertEquals(PhoneIntent.Kind.MAP_SEARCH, of("NAVIGATE", "SEARCH", "카페", "", "", "").kind);
  }

  @Test
  public void givenBothKoreanMapsInstalled_whenRouteWithCoordinates_thenNaverRouteFirstThenKakaoThenGeo() {
    // given
    var route = of("NAVIGATE", "ROUTE", "예시 학원", "", "", "");
    // when
    var routes = route.routes(SPOT, APP, pkg -> true);
    // then: 네이버 지도 → 카카오맵 → geo:, 구글 길 안내는 쓰지 않는다
    assertEquals(3, routes.size());
    assertEquals(PhoneIntent.NAVER_MAP, routes.get(0).pkg);
    assertTrue(routes.get(0).uri.startsWith("nmap://route/car?dlat=37.5172363&dlng=127.0473248&dname="));
    assertTrue(routes.get(0).uri.endsWith("&appname=" + APP));
    assertEquals(PhoneIntent.KAKAO_MAP, routes.get(1).pkg);
    assertEquals("kakaomap://route?ep=37.5172363,127.0473248&by=CAR", routes.get(1).uri);
    assertNull(routes.get(2).pkg);
    assertTrue(routes.get(2).uri.startsWith("geo:0,0?q="));
    for (var r : routes) assertFalse(r.uri.contains("google.navigation"));
  }

  @Test
  public void givenOnlyKakaoInstalled_whenRoute_thenKakaoFirst() {
    var routes = of("NAVIGATE", "ROUTE", "예시 학원", "", "", "").routes(SPOT, APP, PhoneIntent.KAKAO_MAP::equals);
    assertEquals(2, routes.size());
    assertEquals(PhoneIntent.KAKAO_MAP, routes.get(0).pkg);
    assertNull(routes.get(1).pkg);
  }

  @Test
  public void givenNoKoreanMap_whenRoute_thenGeoSearchOnly() {
    var routes = of("NAVIGATE", "ROUTE", "예시 학원", "", "", "").routes(SPOT, APP, pkg -> false);
    assertEquals(1, routes.size());
    assertTrue(routes.get(0).uri.startsWith("geo:0,0?q="));
  }

  @Test
  public void givenNoCoordinates_whenRoute_thenEachAppOpensSearchForDestination() {
    // given: 기기 Geocoder 가 목적지를 못 찾음 → 길 안내 주소(좌표 필요) 대신 검색 화면
    var routes = of("NAVIGATE", "ROUTE", "예시 학원", "", "", "").routes(null, APP, pkg -> true);
    // then
    assertTrue(routes.get(0).uri.startsWith("nmap://search?query="));
    assertTrue(routes.get(0).uri.contains("&appname=" + APP));
    assertTrue(routes.get(1).uri.startsWith("kakaomap://search?q="));
    assertTrue(routes.get(2).uri.startsWith("geo:0,0?q="));
    assertFalse(routes.get(0).uri.contains(" "));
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

  @Test
  public void givenCodiChatPaths_whenTrusted_thenOnlyOwnerAndStudentCodiScreens() {
    // then
    assertTrue(PhoneIntent.trustedPath("/codi"));
    assertTrue(PhoneIntent.trustedPath("/naesintest/app/codi"));
    assertTrue(PhoneIntent.trustedPath("/student"));
    assertFalse(PhoneIntent.trustedPath("/naesintest/app"));
    assertFalse(PhoneIntent.trustedPath("/codi/../admin"));
    assertFalse(PhoneIntent.trustedPath(null));
  }

  @Test
  public void givenDatedAlarm_whenValid_thenKeepsThatDay() {
    // when
    var alarm = of("ALARM", "SET", "이벤트 연락 확인", "", "2026-12-24T10:33", "");
    // then
    assertEquals(PhoneIntent.Kind.ALARM, alarm.kind);
    assertEquals(10, alarm.hour);
    assertEquals(33, alarm.minute);
    assertEquals(PhoneIntent.epochMillis("2026-12-24T10:33", SEOUL), alarm.beginMillis);
  }

  @Test
  public void givenTimeOnlyAlarm_thenNoDay() {
    // when
    var alarm = of("ALARM", "SET", "", "", "07:00", "");
    // then
    assertEquals(0, alarm.beginMillis);
  }
}
