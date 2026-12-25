package kr.co.feel2real.codi;

import java.net.URI;
import java.util.regex.Pattern;

/**
 * 앱 간편 로그인(원장 2026-12-16: 보안보다 편의). 구글·카카오는 앱 안 화면에서 로그인을 막으므로 크롬에서 로그인하고,
 * 끝나면 서버가 한 번 쓰는 코드를 codi://login?code=… 로 돌려준다. 앱은 그 코드로 로그인 쿠키를 받는다.
 */
final class AppLogin {
  /** 서버가 「새 앱」인지 알아보는 표시(사용자 에이전트 끝에 붙인다). */
  static final String UA_MARK = "CodiApp/login1";
  static final String START_PATH = "/auth/app-login/start";
  private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]{20,100}");

  private AppLogin() {}

  /** 크롬으로 열어야 하는 로그인 시작 주소인가(우리 서버의 /auth/app-login/start 만). */
  static boolean isStart(String url, String origin) {
    if (url == null || origin == null) return false;
    return url.equals(origin + START_PATH) || url.startsWith(origin + START_PATH + "?");
  }

  /** 회원용 「F2R 채무조정」 표시. 서버가 이 표시를 보고 「네이버로 로그인」(브라우저에 된 로그인 쓰기) 화면을 준다. */
  static final String MEMBER_MARK = "F2RMember/2";

  /** 사용자 에이전트에 붙일 표시들. 이미 있으면 다시 붙이지 않는다. */
  static String userAgent(String before, boolean member) {
    String marked = before.contains(UA_MARK) ? before : before + " " + UA_MARK;
    return !member || marked.contains(MEMBER_MARK) ? marked : marked + " " + MEMBER_MARK;
  }

  /** codi://login?code=…(회원용은 f2rnewstart://login?code=…) 이면 앱 화면이 열 교환 주소, 아니면 null. 두 앱이 같이 깔려도 섞이지 않는다. */
  static String exchangeUrl(String link, String origin, boolean member) {
    if (link == null || origin == null) return null;
    URI uri;
    try { uri = new URI(link); } catch (Exception e) { return null; }
    if (!(member ? "f2rnewstart" : "codi").equals(uri.getScheme()) || !"login".equals(uri.getHost()) || uri.getRawQuery() == null) return null;
    for (String part : uri.getRawQuery().split("&")) {
      if (part.startsWith("code=")) {
        String code = part.substring(5);
        return CODE.matcher(code).matches() ? origin + "/auth/app-login/exchange?code=" + code + (member ? "&app=newstart" : "") : null;
      }
    }
    return null;
  }
}
