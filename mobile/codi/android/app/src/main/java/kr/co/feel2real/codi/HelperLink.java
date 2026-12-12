package kr.co.feel2real.codi;

import java.net.URI;
import java.net.URISyntaxException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * 「코디 도우미」(휴대폰 조작 앱)와의 연결 규칙. 안드로이드 화면 없이 시험할 수 있게 순수 Java 로 둔다.
 *
 * <p>코디 앱은 도우미 코드를 품지 않고, 설치 권한(REQUEST_INSTALL_PACKAGES)도 쓰지 않는다. 설치는 브라우저·스토어가 하고, 연결은
 * 도우미 포크가 공개하는 연결 화면(명시적 intent) 하나로만 한다. 그 화면은 코디 서명인지 확인한 뒤 「코디와 연결할까요?」를 묻는다.
 * 코디 쪽도 받는 앱의 서명 지문을 빌드 설정과 대조하고, 지문이 비어 있으면 자동 연결을 끄고 복사 연결로 안내한다.
 */
final class HelperLink {
  private HelperLink() {}

  /** 우리가 공개 배포하는 도우미 포크(자동 연결 지원). */
  static final String FORK_PACKAGE = "kr.co.feel2real.codi.helper";
  static final String FORK_CONNECT_ACTIVITY = FORK_PACKAGE + ".ConnectFromCodiActivity";
  static final String EXTRA_URL = "url";
  static final String EXTRA_TOKEN = "token";
  /** 원본 오픈소스 앱(자동 연결 통로가 없어 복사 연결). */
  static final String UPSTREAM_PACKAGE = "com.mobilerun.portal";

  /** 설치 화면으로 열어도 되는 주소: https 의 Play 스토어·GitHub 릴리스·코디 서버만. */
  static boolean installUrl(String url, String origin) {
    URI uri = parse(url);
    if (uri == null || !"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getPort() != -1) return false;
    String host = uri.getHost().toLowerCase(Locale.ROOT);
    return host.equals("play.google.com") || host.equals("github.com")
        || (origin != null && origin.equals("https://" + host));
  }

  /** 도우미에 넘겨도 되는 연결 주소: 코디 서버의 wss /ws/phone-portal 만. */
  static boolean socketUrl(String url, String origin) {
    URI uri = parse(url);
    if (uri == null || origin == null) return false;
    return "wss".equals(uri.getScheme()) && uri.getHost() != null && uri.getPort() == -1 && uri.getQuery() == null
        && origin.equals("https://" + uri.getHost().toLowerCase(Locale.ROOT))
        && "/ws/phone-portal".equals(uri.getPath());
  }

  private static URI parse(String url) {
    if (url == null || url.length() > 500) return null;
    try {
      URI uri = new URI(url);
      return uri.getUserInfo() == null ? uri : null;
    } catch (URISyntaxException wrong) {
      return null;
    }
  }

  static boolean token(String token) {
    return token != null && token.matches("f2rp_[A-Za-z0-9_-]{20,90}");
  }

  /** 서명 인증서 바이트의 SHA-256(대문자 16진수, 콜론 없음). */
  static String certDigest(byte[] cert) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(cert);
      StringBuilder hex = new StringBuilder();
      for (byte b : digest) hex.append(String.format(Locale.ROOT, "%02X", b));
      return hex.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** 빌드 설정의 지문(콜론·소문자 허용)과 같은가. 설정이 비어 있으면 늘 거짓(자동 연결 꺼짐). */
  static boolean trustedCert(String pinned, String actual) {
    if (pinned == null || actual == null) return false;
    String want = pinned.replace(":", "").trim().toUpperCase(Locale.ROOT);
    return want.length() == 64 && want.equals(actual.toUpperCase(Locale.ROOT));
  }
}
