package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.regex.Pattern;

/**
 * 모델 없이 바로 하는 뻔한 휴대폰 명령(원장 2026-12-16 「freefall처럼 간단한 명령은 모델 없이 바로」).
 * 목표 글 전체가 한 가지 명령일 때만 고른다. 그 밖의 말(조건·이어지는 일 포함)은 null → 두뇌가 맡는다.
 */
record PhoneInstant(Kind kind, String arg) {

  enum Kind { SCROLL, BACK, NOTIFICATIONS, QUICK_SETTINGS, OPEN_APP }

  private static final String TAIL = "\\s*(해\\s*줘|해\\s*주세요|줘|주세요|라|요)?[.!~\\s]*";
  private static final Pattern SCROLL_DOWN = Pattern.compile("(화면\\s*)?(아래로|밑으로|내려)\\s*(스크롤|넘겨|내려|가)?" + TAIL
      + "|스크롤\\s*(아래로|내려)" + TAIL);
  private static final Pattern SCROLL_UP = Pattern.compile("(화면\\s*)?(위로|올려)\\s*(스크롤|넘겨|올려|가)?" + TAIL
      + "|스크롤\\s*(위로|올려)" + TAIL);
  private static final Pattern BACK = Pattern.compile("(뒤로|이전\\s*화면으로)\\s*(가|가기|돌아가)?" + TAIL);
  private static final Pattern NOTIFICATIONS = Pattern.compile("알림\\s*창?\\s*(열어|내려|보여)?" + TAIL);
  private static final Pattern QUICK = Pattern.compile("빠른\\s*설정\\s*창?\\s*(열어|내려|보여)?" + TAIL);
  /** 「유튜브 열어」「카톡 앱 켜」「유튜브 열기」. 「켜」는 「앱」이 붙을 때만(「알람 켜」「불 켜」는 앱 열기가 아님). */
  private static final Pattern OPEN_APP = Pattern.compile("(.{1,20}?)\\s*(?:(?:앱을?|어플을?)\\s*(?:열어|열기|켜|실행해|실행)"
      + "|(?:을|를)?\\s*(?:열어|열기|실행해|실행))" + TAIL);

  /** 목표 글이 뻔한 명령 하나면 그 명령, 아니면 null. */
  static PhoneInstant parse(String goal) {
    if (goal == null) return null;
    String g = goal.strip();
    if (g.isEmpty() || g.length() > 30 || g.contains("\n")) return null;
    if (SCROLL_DOWN.matcher(g).matches()) return new PhoneInstant(Kind.SCROLL, "down");
    if (SCROLL_UP.matcher(g).matches()) return new PhoneInstant(Kind.SCROLL, "up");
    if (BACK.matcher(g).matches()) return new PhoneInstant(Kind.BACK, null);
    if (QUICK.matcher(g).matches()) return new PhoneInstant(Kind.QUICK_SETTINGS, null);
    if (NOTIFICATIONS.matcher(g).matches()) return new PhoneInstant(Kind.NOTIFICATIONS, null);
    var app = OPEN_APP.matcher(g);
    if (app.matches()) {
      String name = app.group(1).strip();
      // 「~에서 ~ 열어」처럼 일이 더 붙은 말은 두뇌에게
      if (!name.isEmpty() && !name.contains(" 에서") && !name.contains("에서 ") && !name.matches(".*\\s.*\\s.*"))
        return new PhoneInstant(Kind.OPEN_APP, name);
    }
    return null;
  }

  /** 끝났을 때 보여 줄 한 줄. */
  String done() {
    return switch (kind) {
      case SCROLL -> "up".equals(arg) ? "완료 · 위로 넘겼어요." : "완료 · 아래로 넘겼어요.";
      case BACK -> "완료 · 뒤로 갔어요.";
      case NOTIFICATIONS -> "완료 · 알림창을 열었어요.";
      case QUICK_SETTINGS -> "완료 · 빠른 설정창을 열었어요.";
      case OPEN_APP -> "완료 · " + arg + "을(를) 열었어요.";
    };
  }
}
