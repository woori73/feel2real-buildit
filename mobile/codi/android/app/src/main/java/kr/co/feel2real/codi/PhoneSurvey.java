package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 「휴대폰 알아보기」(원장 2026-12-18)의 판단 부품(안드로이드 API 없음, 시험 가능). 사용자가 동의 카드의 「알아보기」를 눌렀을 때만
 * {@link CodiPhoneSurveyPlugin}이 기기 값을 읽어 여기로 넘긴다. 결과는 코디 서버의 사용자 금고(본인만)로만 간다.
 */
final class PhoneSurvey {
  private PhoneSurvey() {}

  /** 서버 CodiPhoneSurveySummary.BUILT_INS 와 같은 열쇠 → 후보 패키지(하나라도 있으면 있음). */
  static final Map<String, String[]> BUILT_IN_PACKAGES = new LinkedHashMap<>();

  static {
    BUILT_IN_PACKAGES.put("samsungNotes", new String[] {"com.samsung.android.app.notes"});
    BUILT_IN_PACKAGES.put("samsungMessages", new String[] {"com.samsung.android.messaging"});
    BUILT_IN_PACKAGES.put("contacts", new String[] {"com.samsung.android.app.contacts", "com.google.android.contacts",
        "com.android.contacts"});
    BUILT_IN_PACKAGES.put("phone", new String[] {"com.samsung.android.dialer", "com.google.android.dialer",
        "com.android.dialer"});
    BUILT_IN_PACKAGES.put("calendar", new String[] {"com.samsung.android.calendar", "com.google.android.calendar"});
    BUILT_IN_PACKAGES.put("bixby", new String[] {"com.samsung.android.bixby.agent"});
    BUILT_IN_PACKAGES.put("gemini", new String[] {"com.google.android.apps.bard"});
  }

  /**
   * 삼성 시스템 값 ro.build.version.oneui(예: 70000, 60100) → 「7.0」「6.1」. 형식이 다르거나 없으면 null(삼성이 아니면 값이 없다).
   */
  static String oneUi(String raw) {
    if (raw == null) return null;
    String value = raw.trim();
    if (!value.matches("\\d{5,6}")) return null;
    int number = Integer.parseInt(value);
    int major = number / 10000, minor = (number / 100) % 100;
    if (major < 1 || major > 30) return null;
    return major + "." + minor;
  }

  static boolean samsung(String manufacturer, String brand) {
    return contains(manufacturer, "samsung") || contains(brand, "samsung");
  }

  private static boolean contains(String value, String word) {
    return value != null && value.toLowerCase(Locale.ROOT).contains(word);
  }

  /** Galaxy AI는 One UI 6.1부터 들어왔다. 삼성이고 One UI가 6.1 이상이면 true(설정에 Galaxy AI 화면이 있을 수 있다). */
  static boolean galaxyAi(boolean samsung, String oneUi) {
    if (!samsung || oneUi == null) return false;
    String[] parts = oneUi.split("\\.");
    int major = Integer.parseInt(parts[0]), minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
    return major > 6 || (major == 6 && minor >= 1);
  }

  /** 설치된 패키지로 내장 앱·기능 표시(있는 것만 true). */
  static Map<String, Boolean> builtIns(Set<String> installed, boolean samsung, String oneUi) {
    Map<String, Boolean> out = new LinkedHashMap<>();
    for (Map.Entry<String, String[]> entry : BUILT_IN_PACKAGES.entrySet())
      for (String pkg : entry.getValue())
        if (installed.contains(pkg)) {
          out.put(entry.getKey(), true);
          break;
        }
    if (galaxyAi(samsung, oneUi)) out.put("galaxyAi", true);
    return out;
  }

  /** 런처 앱 [이름, 패키지] 목록: 코디 자신·빈 패키지는 빼고, 같은 패키지는 한 번, 이름 순서로 최대 500개. */
  static List<String[]> apps(Collection<String[]> launcher, String self) {
    Map<String, String[]> unique = new LinkedHashMap<>();
    for (String[] app : launcher) {
      if (app == null || app.length < 2 || app[1] == null || app[1].isEmpty() || app[1].equals(self)) continue;
      String label = app[0] == null || app[0].trim().isEmpty() ? app[1] : app[0].trim();
      unique.putIfAbsent(app[1], new String[] {label, app[1]});
    }
    List<String[]> out = new ArrayList<>(unique.values());
    out.sort((a, b) -> a[0].compareToIgnoreCase(b[0]));
    return out.size() > 500 ? new ArrayList<>(out.subList(0, 500)) : out;
  }
}
