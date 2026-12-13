package kr.co.feel2real.codi;

import java.net.URI;
import java.net.URISyntaxException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * 「코디 도우미」(휴대폰 조작 앱)와의 연결 규칙. 안드로이드 화면 없이 시험할 수 있게 순수 Java 로 둔다.
 *
 * <p>코디 앱은 도우미 코드를 품지 않는다. 설치(원장 확정 2026-12-12, 설치 단계 줄이기): 서명 지문이 빌드 설정에 있으면 코디가 도우미
 * APK 하나만 직접 받아 서명 지문을 대조한 뒤 시스템 설치 창(PackageInstaller 세션)을 띄운다(「설치」는 사람). 지문이 비어 있거나
 * 설치 권한이 없으면 예전처럼 브라우저·스토어가 설치한다. 연결은 도우미 포크가 공개하는 연결 화면(명시적 intent) 하나로만 한다.
 * 그 화면은 코디 서명인지 확인한 뒤 「코디와 연결할까요?」를 묻는다. 지문이 비어 있으면 자동 연결을 끄고 복사 연결로 안내한다.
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
  /** 도우미의 접근성 서비스(포크는 코드 패키지를 원본 그대로 둔다). */
  static final String ACCESSIBILITY_SERVICE = FORK_PACKAGE + "/com.mobilerun.portal.service.MobilerunAccessibilityService";
  /** 도우미의 「코디에서 연결하기」가 여는 링크 → 코디의 「내 폰 연결」 화면. */
  static final String PHONE_LINK = "codi://phone";
  /** 코디가 직접 받는 APK 크기 상한(도우미 릴리스는 수십 MB). */
  static final long MAX_APK_BYTES = 120L * 1024 * 1024;

  /** 설치 화면으로 열어도 되는 주소: https 의 Play 스토어·GitHub 릴리스·코디 서버만. */
  static boolean installUrl(String url, String origin) {
    URI uri = parse(url);
    if (uri == null || !"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getPort() != -1) return false;
    String host = uri.getHost().toLowerCase(Locale.ROOT);
    return host.equals("play.google.com") || host.equals("github.com")
        || (origin != null && origin.equals("https://" + host));
  }

  /** 코디가 직접 받아 설치할 APK 주소: https 의 GitHub 릴리스 또는 코디 서버의 .apk 만(Play 는 스토어가 설치). 받은 뒤 서명 지문을 다시 본다. */
  static boolean apkUrl(String url, String origin) {
    URI uri = parse(url);
    if (!installUrl(url, origin) || uri.getPath() == null || !uri.getPath().endsWith(".apk")) return false;
    return !"play.google.com".equals(uri.getHost().toLowerCase(Locale.ROOT));
  }

  /** 「도우미 업데이트」가 받는 유일한 주소: 도우미 포크의 최신 서명 릴리스(원장 2026-12-13). 화면이 주소를 넘기지 않는다. */
  static final String UPDATE_URL = "https://github.com/woori73/codi-helper/releases/latest/download/codi-helper.apk";
  private static final String UPDATE_RELEASES_PATH = "/woori73/codi-helper/releases/";
  /** 업데이트 받기가 따라갈 수 있는 넘겨주기(redirect) 횟수. GitHub 은 릴리스 → 태그 주소 → 파일 저장소로 두세 번 넘긴다. */
  static final int MAX_UPDATE_HOPS = 5;

  /**
   * 업데이트 받기에서 거쳐도 되는 주소인가: https 의 github.com 도우미 릴리스 경로, 또는 GitHub 릴리스 파일 저장소
   * (objects.githubusercontent.com·release-assets.githubusercontent.com)만. 받은 뒤 서명 지문을 다시 본다.
   */
  static boolean updateHop(String url) {
    URI uri = parse(url);
    if (uri == null || !"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getPort() != -1) return false;
    String host = uri.getHost().toLowerCase(Locale.ROOT);
    if (host.equals("github.com")) return uri.getPath() != null && uri.getPath().startsWith(UPDATE_RELEASES_PATH);
    return host.equals("objects.githubusercontent.com") || host.equals("release-assets.githubusercontent.com");
  }

  /** 넘겨주기 응답의 Location 을 지금 주소 기준으로 풀어 낸 절대 주소(풀 수 없으면 null). */
  static String redirectTarget(String current, String location) {
    URI base = parse(current);
    if (base == null || location == null || location.isEmpty()) return null;
    try {
      return base.resolve(new URI(location)).toString();
    } catch (URISyntaxException | IllegalArgumentException wrong) {
      return null;
    }
  }

  /**
   * 설정의 ENABLED_ACCESSIBILITY_SERVICES(「패키지/클래스」를 ':'로 이은 글)에 도우미 서비스가 켜져 있는가.
   * 클래스는 짧은 꼴(.service.X)로 적히기도 해서 패키지로만 본다(도우미 접근성 서비스는 하나뿐).
   */
  static boolean accessibilityOn(String enabledServices) {
    if (enabledServices == null) return false;
    for (String entry : enabledServices.split(":")) {
      if (entry.trim().startsWith(FORK_PACKAGE + "/")) return true;
    }
    return false;
  }

  static boolean isPhoneLink(String uri) {
    return uri != null && (uri.equals(PHONE_LINK) || uri.startsWith(PHONE_LINK + "?") || uri.startsWith(PHONE_LINK + "/"));
  }

  static String phoneUrl(String origin) {
    return origin + "/codi/phone";
  }

  /** 이미 「내 폰 연결」 화면이면 새로 읽지 않는다(설치·연결을 이어 가던 화면 상태를 지킨다). */
  static boolean onPhonePage(String current, String origin) {
    String page = phoneUrl(origin);
    return current != null && (current.equals(page) || current.startsWith(page + "?") || current.startsWith(page + "#"));
  }

  /** 도우미에 넘겨도 되는 연결 주소: 코디 서버의 wss /ws/phone-portal 만. */
  static boolean socketUrl(String url, String origin) {
    URI uri = parse(url);
    if (uri == null || origin == null) return false;
    return "wss".equals(uri.getScheme()) && uri.getHost() != null && uri.getPort() == -1 && uri.getQuery() == null
        && origin.equals("https://" + uri.getHost().toLowerCase(Locale.ROOT))
        && "/ws/phone-portal".equals(uri.getPath());
  }

  /** 도우미 버튼을 받아도 되는 화면: 코디 서버의 /codi 또는 /codi/phone(웹뷰 주소는 메인 스레드에서 읽어 넘긴다). */
  static boolean trustedPage(String location, String origin) {
    URI uri = parse(location);
    if (uri == null || origin == null || uri.getScheme() == null || uri.getRawAuthority() == null) return false;
    String path = uri.getPath() == null ? "" : uri.getPath();
    return origin.equals(uri.getScheme() + "://" + uri.getRawAuthority()) && (path.equals("/codi") || path.equals("/codi/phone"));
  }

  static final String PAGE_UNTRUSTED = "코디 화면에서 다시 눌러 주세요.";
  static final String NATIVE_FAILED = "휴대폰에서 처리하지 못했어요. 다시 눌러 주세요.";
  static final String NO_TOKEN = "연결 열쇠가 없어요. 「다시 연결하기」를 눌러 주세요.";
  static final String BAD_URL = "연결 주소를 확인하지 못했어요. 화면을 새로 열어 주세요.";
  static final String NOT_INSTALLED = "「코디 도우미」가 설치돼 있지 않아요. 먼저 설치해 주세요.";
  static final String UPSTREAM_ONLY = "원본 앱이 설치돼 있어 자동 연결이 안 돼요. 아래 주소와 열쇠를 복사해 넣어 주세요.";
  static final String NO_PIN = "이 코디 앱에는 도우미 서명 정보가 없어 자동 연결이 안 돼요. 아래 주소와 열쇠를 복사해 넣어 주세요.";
  static final String CERT_MISMATCH = "설치된 코디 도우미의 서명이 코디와 달라요. 도우미를 지우고 다시 설치해 주세요.";
  static final String NO_CONNECT_SCREEN = "코디 도우미가 오래된 버전이에요. 도우미를 다시 설치해 주세요.";
  static final String HELPER_DECLINED =
      "코디 도우미가 연결을 받지 않았어요(취소했거나 도우미가 코디 서명을 확인하지 못했어요). 아래 주소와 열쇠를 복사해 넣어 주세요.";

  /** 연결 요청 자체가 잘못됐으면 그 이유, 괜찮으면 null. */
  static String connectProblem(boolean pageTrusted, String url, String token, String origin) {
    if (!pageTrusted) return PAGE_UNTRUSTED;
    if (!token(token)) return NO_TOKEN;
    if (!socketUrl(url, origin)) return BAD_URL;
    return null;
  }

  /** 도우미에게 넘길 수 없는 이유(설치·서명), 넘길 수 있으면 null. installedPackage 는 설치된 도우미 패키지(없으면 null). */
  static String handoffProblem(String installedPackage, String pinnedCert, boolean certMatches) {
    if (installedPackage == null) return NOT_INSTALLED;
    if (!FORK_PACKAGE.equals(installedPackage)) return UPSTREAM_ONLY;
    if (pinnedCert == null || pinnedCert.trim().isEmpty()) return NO_PIN;
    if (!certMatches) return CERT_MISMATCH;
    return null;
  }

  // ---------- 통화 중 떠 있는 코디(도우미가 띄움) — 원장 2026-12-12, 도우미 쪽은 woori73/codi-helper #7 ----------
  // 코디 통화 중 다른 앱으로 가면 도우미의 ContentProvider 에 SHOW_CODI_BUBBLE(reason=call), 통화가 끝나면 HIDE_CODI_BUBBLE.
  // 코디로 돌아오면 도우미가 스스로 숨긴다. 도우미는 호출한 앱(Binder 호출자)이 코디 서명인지 보고, 아니면 error=untrusted_caller.
  static final String BUBBLE_AUTHORITY = FORK_PACKAGE + ".bubble";
  static final String BUBBLE_URI = "content://" + BUBBLE_AUTHORITY;
  static final String METHOD_SHOW_BUBBLE = "SHOW_CODI_BUBBLE";
  static final String METHOD_HIDE_BUBBLE = "HIDE_CODI_BUBBLE";
  static final String EXTRA_REASON = "reason";
  static final String RESULT = "result";
  static final String RESULT_OK = "ok";
  static final String RESULT_ERROR = "error";
  /** 도우미가 돌려주는 error 값: untrusted_caller · bad_request · accessibility_off · not_ready. */
  static final String RESULT_ERROR_KEY = "error";
  /** 떠 있는 코디를 띄우는 까닭. 지금은 통화(call) 하나뿐. */
  static final String REASON_CALL = "call";

  /** 화면이 넘긴 까닭을 정리: 아는 값(call)만, 없으면 call, 모르는 값은 null(보내지 않음). */
  static String bubbleReason(String reason) {
    if (reason == null || reason.trim().isEmpty()) return REASON_CALL;
    return REASON_CALL.equals(reason.trim()) ? REASON_CALL : null;
  }

  /**
   * 그 주소(authority)를 가진 앱에게 부탁해도 되는가: 주소의 주인이 우리 도우미 포크이고, 빌드에 서명 지문이 있으면 그것까지 맞을 때.
   * (지문이 비어 있는 시험 빌드는 패키지 이름만 본다 — 넘기는 것은 까닭 「call」 하나뿐이다.)
   */
  static boolean canAskBubble(String providerPackage, String pinnedCert, boolean certMatches) {
    if (!FORK_PACKAGE.equals(providerPackage)) return false;
    return pinnedCert == null || pinnedCert.trim().isEmpty() || certMatches;
  }

  /** 도우미 답(Bundle 의 result·error)을 화면에 줄 한 줄로: ok 면 null, 아니면 error 값(없으면 "error"). */
  static String bubbleError(String result, String error) {
    if (RESULT_OK.equals(result)) return null;
    return error == null || error.isEmpty() ? RESULT_ERROR : error;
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
