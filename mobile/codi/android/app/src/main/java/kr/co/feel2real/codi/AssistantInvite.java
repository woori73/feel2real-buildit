package kr.co.feel2real.codi;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * 「비서 모으기」 기기 쪽 규칙(안드로이드 의존 없음). 설치 확인은 매니페스트 &lt;queries&gt;에 적은 비서 앱({@link CodiHandoff#KNOWN_ASSISTANTS})만
 * 한다(모든 앱 목록 권한을 쓰지 않는다). 초대 지시문은 그 비서 앱의 공유 화면에 채워 열고, 보내기는 사용자가 누른다.
 * 지시문은 한 줄·짧게·비밀값 없이. 비밀번호는 어느 쪽으로도 넘기지 않는다.
 */
final class AssistantInvite {
  static final int MAX_TEXT = 600;
  private static final Pattern SECRET = Pattern.compile(
      "(?i)((비밀번호|암호|password|api[ _-]?key|secret)\\s*[:=])|sk-[A-Za-z0-9_-]{16,}|AKIA[A-Z0-9]{16}");

  private AssistantInvite() {}

  /** 기기가 설치 여부를 알려 줄 수 있는 앱인가(매니페스트에 적은 비서 앱만). */
  static boolean checkable(String pkg) {
    return pkg != null && CodiHandoff.KNOWN_ASSISTANTS.contains(pkg);
  }

  /** 요청한 패키지 가운데 확인할 수 있는 것만 설치 여부를 돌려준다. 나머지는 모름(웹에서 사용자에게 묻는다). */
  static Map<String, Boolean> installed(Collection<String> requested, Predicate<String> present) {
    Map<String, Boolean> out = new LinkedHashMap<>();
    if (requested == null) return out;
    for (String pkg : requested) if (checkable(pkg) && !out.containsKey(pkg)) out.put(pkg, present.test(pkg));
    return out;
  }

  /** 사이드 메뉴 「설치」: 알려진 비서 앱의 Play 스토어 화면 주소(market://, 없으면 https). 그 밖의 앱은 null. */
  static String storeUri(String pkg, boolean market) {
    if (!checkable(pkg)) return null;
    return (market ? "market://details?id=" : "https://play.google.com/store/apps/details?id=") + pkg;
  }

  /** 초대 지시문을 넘겨도 되는가: 알려진 비서 앱, 비어 있지 않은 한 줄, 600자 이내, 비밀값 모양 없음. */
  static boolean allowed(String pkg, String text) {
    if (!checkable(pkg) || text == null) return false;
    String line = text.trim();
    return !line.isEmpty() && line.length() <= MAX_TEXT && line.indexOf('\n') < 0 && line.indexOf('\r') < 0
        && !SECRET.matcher(line).find();
  }
}
