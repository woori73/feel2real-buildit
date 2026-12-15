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

  /** codi://login?code=… 이면 앱 화면이 열 교환 주소, 아니면 null. */
  static String exchangeUrl(String link, String origin) {
    if (link == null || origin == null) return null;
    URI uri;
    try { uri = new URI(link); } catch (Exception e) { return null; }
    if (!"codi".equals(uri.getScheme()) || !"login".equals(uri.getHost()) || uri.getRawQuery() == null) return null;
    for (String part : uri.getRawQuery().split("&")) {
      if (part.startsWith("code=")) {
        String code = part.substring(5);
        return CODE.matcher(code).matches() ? origin + "/auth/app-login/exchange?code=" + code : null;
      }
    }
    return null;
  }
}
