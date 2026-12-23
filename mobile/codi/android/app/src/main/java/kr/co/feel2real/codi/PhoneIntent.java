package kr.co.feel2real.codi;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 휴대폰 기본 기능(phone_action 의 ALARM·TIMER·CALENDAR·NAVIGATE·PHONE·SMS·EMAIL)을 Android 공식 intent 로 열기 위한 값.
 *
 * <p>화면을 조작하지 않고 접근성도 쓰지 않는다(시연·스토어 앱 공통). 서버 값을 그대로 믿지 않고 기기에서 다시 검사한다. 전화번호·메일 주소는 받지
 * 않는다: 받는 사람은 원장이 기기 연락처 선택 화면(ACTION_PICK)에서 고르고, 그 번호는 서버·Claude 로 가지 않는다. 통화·전송·저장 같은 마지막
 * 버튼은 기본 앱 화면에서 원장이 누른다.
 *
 * <p>minSdk 24 라 java.time·String.strip 등은 쓰지 않는다.
 */
final class PhoneIntent {
  enum Kind { ALARM, TIMER, CALENDAR, MAP_SEARCH, MAP_ROUTE, DIAL, SMS, EMAIL }

  /** 받는 사람을 연락처에서 골라야 하는 종류. */
  enum Pick { NONE, PHONE, EMAIL }

  private static final Pattern NUMBER =
      Pattern.compile("(?<!\\d)(01[016789]|0\\d{1,2})[-.\\s]?\\d{3,4}[-.\\s]?\\d{4}(?!\\d)");
  private static final Pattern MAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
  private static final Pattern TIME = Pattern.compile("(\\d{1,2}):(\\d{2})");
  private static final Pattern DATE_TIME =
      Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2})(:\\d{2})?");

  final Kind kind;
  /** 알람·타이머 이름, 일정 제목, 지도 검색어·목적지, 받는 사람을 부르는 말. */
  final String title;
  /** 문자·메일 본문, 일정 메모. */
  final String text;
  final String subject;
  final int hour, minute, seconds;
  final long beginMillis, endMillis;

  private PhoneIntent(Kind kind, String title, String text, String subject, int hour, int minute, int seconds,
      long beginMillis, long endMillis) {
    this.kind = kind;
    this.title = title;
    this.text = text;
    this.subject = subject;
    this.hour = hour;
    this.minute = minute;
    this.seconds = seconds;
    this.beginMillis = beginMillis;
    this.endMillis = endMillis;
  }

  /**
   * 기본 기능을 열어도 되는 코디 대화 화면 경로: 원장 코디(/codi)와 학생 앱(/student, 예전 주소 /naesintest/app/codi, 원장 결정 2026-12-10 — 학생도
   * 원장 앱의 휴대폰 기능을 같은 카드·같은 승인 규칙으로 쓴다).
   */
  static boolean trustedPath(String path) {
    return "/codi".equals(path) || "/student".equals(path) || "/naesintest/app/codi".equals(path);
  }

  /** 기본 기능 앱인가(이 클래스가 맡는가). */
  static boolean handles(String app) {
    switch (app == null ? "" : app) {
      case "ALARM":
      case "TIMER":
      case "CALENDAR":
      case "NAVIGATE":
      case "PHONE":
      case "SMS":
      case "EMAIL":
        return true;
      default:
        return false;
    }
  }

  /** 잘못된 값이면 null(아무것도 열지 않음). zone: 일정 시각을 해석할 기기 시간대. */
  static PhoneIntent of(String app, String action, String target, String message, String when, String minutes,
      String subject, TimeZone zone) {
    String a = action == null ? "" : action.toUpperCase(Locale.ROOT);
    String t = clean(target, 80), m = clean(message, 1000), s = clean(subject, 100);
    if (t == null || m == null || s == null || contact(t + " " + m + " " + s)) return null;
    int length = number(minutes);
    String w = when == null ? "" : when.trim();
    switch (app == null ? "" : app) {
      case "ALARM": {
        if (!a.equals("SET")) return null;
        // 날짜가 있으면 그날 그 시각(원장 2026-12-16 「12/24 10:33 알람」), 없으면 가장 가까운 그 시각.
        long at = 0;
        String clock = w;
        if (DATE_TIME.matcher(w).matches()) {
          at = epochMillis(w, zone);
          if (at < 0) return null;
          clock = w.substring(w.indexOf('T') + 1);
        }
        Matcher time = TIME.matcher(clock.length() > 5 ? clock.substring(0, 5) : clock);
        if (!time.matches()) return null;
        int h = Integer.parseInt(time.group(1)), min = Integer.parseInt(time.group(2));
        if (h > 23 || min > 59) return null;
        return new PhoneIntent(Kind.ALARM, t, "", "", h, min, 0, at, 0);
      }
      case "TIMER":
        if (!a.equals("START") || length < 1 || length > 1440) return null;
        return new PhoneIntent(Kind.TIMER, t, "", "", 0, 0, length * 60, 0, 0);
      case "CALENDAR": {
        if (!a.equals("ADD") || t.isEmpty()) return null;
        long begin = epochMillis(w, zone);
        int duration = length == 0 ? 60 : length;
        if (begin < 0 || duration < 1 || duration > 1440) return null;
        return new PhoneIntent(Kind.CALENDAR, t, m, "", 0, 0, 0, begin, begin + duration * 60_000L);
      }
      case "NAVIGATE":
        if (t.isEmpty() || !(a.equals("SEARCH") || a.equals("ROUTE"))) return null;
        return new PhoneIntent(a.equals("ROUTE") ? Kind.MAP_ROUTE : Kind.MAP_SEARCH, t, "", "", 0, 0, 0, 0, 0);
      case "PHONE":
        if (!a.equals("DIAL")) return null;
        return new PhoneIntent(Kind.DIAL, t, "", "", 0, 0, 0, 0, 0);
      case "SMS":
        if (!a.equals("COMPOSE") || m.isEmpty()) return null;
        return new PhoneIntent(Kind.SMS, t, m, "", 0, 0, 0, 0, 0);
      case "EMAIL":
        if (!a.equals("COMPOSE") || m.isEmpty()) return null;
        return new PhoneIntent(Kind.EMAIL, t, m, s, 0, 0, 0, 0, 0);
      default:
        return null;
    }
  }

  Pick pick() {
    switch (kind) {
      case DIAL:
      case SMS:
        return Pick.PHONE;
      case EMAIL:
        return Pick.EMAIL;
      default:
        return Pick.NONE;
    }
  }

  /** 지도에서 찾기(geo). 길 안내도 받는 앱이 없으면 이 주소로 연다. */
  String mapUri() {
    return "geo:0,0?q=" + encode(title);
  }

  static final String NAVER_MAP = "com.nhn.android.nmap";
  static final String KAKAO_MAP = "net.daum.android.map";

  /** 길 안내로 열 주소 하나. pkg 가 null 이면 받는 앱을 정하지 않는다(geo:). */
  static final class Route {
    final String pkg, uri;

    Route(String pkg, String uri) {
      this.pkg = pkg;
      this.uri = uri;
    }
  }

  /**
   * 길 안내 후보. 한국은 구글 길 안내가 제한적이라 설치된 앱 순서로 연다: 네이버 지도 → 카카오맵 → geo: 검색.
   *
   * <p>destination: 기기 Geocoder 로 찾은 목적지 좌표 {위도, 경도}, 못 찾으면 null. 두 앱의 길 안내 주소는 좌표가 있어야 해서, 좌표가 없으면
   * 각 앱의 검색 화면(목적지를 보여 주고 원장이 길찾기를 누름)으로 연다. 출발지는 정하지 않는다(앱이 현재 위치를 씀). appName: 네이버 지도가 요구하는
   * 호출 앱 패키지.
   */
  java.util.List<Route> routes(double[] destination, String appName, java.util.function.Predicate<String> installed) {
    var out = new java.util.ArrayList<Route>();
    String q = encode(title);
    if (installed.test(NAVER_MAP)) {
      String app = "&appname=" + encode(appName == null ? "" : appName);
      out.add(new Route(NAVER_MAP, destination == null
          ? "nmap://search?query=" + q + app
          : "nmap://route/car?dlat=" + coordinate(destination[0]) + "&dlng=" + coordinate(destination[1]) + "&dname=" + q + app));
    }
    if (installed.test(KAKAO_MAP))
      out.add(new Route(KAKAO_MAP, destination == null
          ? "kakaomap://search?q=" + q
          : "kakaomap://route?ep=" + coordinate(destination[0]) + "," + coordinate(destination[1]) + "&by=CAR"));
    out.add(new Route(null, mapUri()));
    return out;
  }

  private static String coordinate(double value) {
    return String.format(Locale.ROOT, "%.7f", value);
  }

  /** 연락처에서 고른 값으로 만드는 주소. 고른 번호·주소는 기기 안에서만 쓰인다. 값이 없으면 null. */
  String recipientUri(String picked) {
    String value = picked == null ? "" : picked.trim();
    switch (kind) {
      case DIAL: {
        String digits = value.replaceAll("[^0-9+#*]", "");
        return digits.isEmpty() ? null : "tel:" + digits;
      }
      case SMS: {
        String digits = value.replaceAll("[^0-9+]", "");
        return digits.isEmpty() ? null : "smsto:" + digits;
      }
      case EMAIL:
        return MAIL.matcher(value).matches() ? "mailto:" + encode(value).replace("%40", "@") : null;
      default:
        return null;
    }
  }

  /** 받는 사람 선택 전에 보일 안내. */
  String pickPrompt() {
    String who = title.isEmpty() ? "받는 사람" : "「" + title + "」";
    return who + "을 연락처에서 골라 주세요.";
  }

  /** yyyy-MM-ddTHH:mm 를 기기 시간대로 읽는다. 잘못되면 -1. */
  static long epochMillis(String when, TimeZone zone) {
    Matcher m = DATE_TIME.matcher(when == null ? "" : when.trim());
    if (!m.matches()) return -1;
    Calendar c = Calendar.getInstance(zone, Locale.KOREA);
    c.setLenient(false);
    c.clear();
    c.set(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) - 1, Integer.parseInt(m.group(3)),
        Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)), 0);
    try {
      return c.getTimeInMillis();
    } catch (IllegalArgumentException invalid) {
      return -1;
    }
  }

  private static String clean(String value, int max) {
    String v = value == null ? "" : value.trim();
    return v.length() > max ? null : v;
  }

  private static boolean contact(String text) {
    return NUMBER.matcher(text).find() || MAIL.matcher(text).find();
  }

  private static int number(String value) {
    if (value == null || value.trim().isEmpty()) return 0;
    try {
      return Integer.parseInt(value.trim());
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  private static String encode(String value) {
    try {
      return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
    } catch (UnsupportedEncodingException impossible) {
      throw new IllegalStateException(impossible);
    }
  }
}
