package kr.co.feel2real.codi;

import java.util.Locale;
import java.util.regex.Pattern;

/** Local safety state. Calling the model never creates or consumes a human approval. */
final class PhoneGuard {
  static final int LIMIT = 40;
  private static final Pattern PRIVATE =
      Pattern.compile(
          "비밀\\s*번호|인증\\s*(번호|코드|암호)|본인\\s*인증|간편\\s*인증|생체\\s*인증|지문\\s*인증|주민\\s*등록|자동화\\s*감지|보안\\s*문자|password|passcode|one["
              + " _-]?time|otp|captcha|verification["
              + " _-]?code|biometric|(?:^|[^a-z])pin(?:[^a-z]|$)|2단계 인증",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern FINAL =
      Pattern.compile(
          "보내|전송|결제|구매|주문|신청|제출|송금|이체|예약|삭제|탈퇴|등록|게시|확정|send|pay|purchase|submit|confirm|delete|transfer|checkout",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern NUMBER =
      Pattern.compile(
          "(?<!\\d)(?:\\+?82[ .-]?1|01)\\d(?:[ .()-]*\\d){7,8}(?!\\d)|\\d{6}[-"
              + " ]?[1-8]\\d{6}|(?:\\d[ -]*){7,}");
  private boolean running;
  private int steps;
  private String target;

  void start() {
    stop();
    running = true;
    steps = 0;
  }

  void stop() {
    running = false;
    target = null;
  }

  boolean next() {
    if (!running || ++steps > LIMIT) {
      stop();
      return false;
    }
    return true;
  }

  void await(String exactTarget) {
    target = running ? exactTarget : null;
  }

  boolean approve(String currentTarget) {
    boolean matches = running && target != null && target.equals(currentTarget);
    target = null;
    return matches;
  }

  static boolean sensitive(String label) {
    return PRIVATE.matcher(label).find();
  }

  static boolean finalAction(String label) {
    return FINAL.matcher(label.toLowerCase(Locale.ROOT)).find();
  }

  static boolean observedPlaces(String result, java.util.Set<String> evidence, String query) {
    String[] places = result.trim().split("\\R");
    if (places.length != 3) return false;
    var distinct = new java.util.HashSet<String>();
    for (String raw : places) {
      String place = raw.trim();
      if (place.length() < 2
          || !distinct.add(place)
          || !place.equals(redact(place))
          || place.equals("카페")
          || place.equals(query)
          || !evidence.contains(place)) return false;
    }
    return true;
  }

  static String redact(String text) {
    return NUMBER.matcher(text).replaceAll("가림");
  }
}
