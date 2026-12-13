package kr.co.feel2real.codi;

import java.net.URI;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

/**
 * 코디 앱에서 F2R 화면을 열다 실패했을 때의 판단(안드로이드 클래스 없이 JVM에서 시험한다).
 *
 * <p>2026-12-13 실기기: 코디 카드 「열기」로 연 화면이 「웹페이지를 사용할 수 없음 · net::ERR_INVALID_RESPONSE」만 남기고
 * 돌아갈 길이 없어 앱을 껐다 켜야 했다. 우리 서버 화면(메인 프레임)이 실패하면 앱 안의 한국어 안내 화면
 * (「다시 시도」·「코디로 돌아가기」)을 보여 준다.
 */
final class CodiErrorPage {
    /** 앱 안에 함께 넣은 안내 화면(www/load-error.html). */
    static final String PAGE = "load-error.html";

    /** 서버가 HTTP 오류를 돌려줬을 때 할 일. */
    enum HttpAction {
        /** 서버가 준 오류 화면(text/html)을 그대로 보여 준다(서버 화면에 「코디로 돌아가기」가 있다). */
        SHOW_SERVER_PAGE,
        /** 배포 중 재시작(502·503·504): 기존 연결 안내(offline.html, 자동 다시 연결)로 넘긴다. */
        RECONNECT,
        /** 그릴 수 없는 오류 응답(빈 본문·HTML 아님): 앱 안내 화면을 보여 준다. */
        SHOW_APP_PAGE
    }

    private CodiErrorPage() {}

    /** 이 실패를 코디가 맡는가: 화면 전체(메인 프레임) 이동이고 우리 서버 주소일 때만. */
    static boolean handles(String url, String origin, boolean mainFrame) {
        return mainFrame && sameOrigin(url, origin);
    }

    static HttpAction onHttpError(int status, String mimeType) {
        if (status == 502 || status == 503 || status == 504) return HttpAction.RECONNECT;
        if (mimeType != null && mimeType.toLowerCase(java.util.Locale.ROOT).startsWith("text/html")) {
            return HttpAction.SHOW_SERVER_PAGE;
        }
        return HttpAction.SHOW_APP_PAGE;
    }

    /** 앱 안내 화면 주소. 다시 시도할 주소는 우리 서버 주소일 때만 싣는다. */
    static String pageUrl(String localUrl, String failedUrl, String origin) {
        String page = localUrl + "/" + PAGE;
        if (!sameOrigin(failedUrl, origin)) return page;
        try {
            // URLEncoder.encode(String, Charset)는 Android 13+ 전용이라 이름으로 부른다(최소 Android 7).
            return page + "?retry=" + URLEncoder.encode(failedUrl, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return page;
        }
    }

    /** 지금 보이는 화면이 앱 안내 화면인가. */
    static boolean isShowing(String currentUrl, String localUrl) {
        if (currentUrl == null || localUrl == null) return false;
        String page = localUrl + "/" + PAGE;
        return currentUrl.equals(page) || currentUrl.startsWith(page + "?");
    }

    static boolean sameOrigin(String url, String origin) {
        if (url == null || origin == null) return false;
        try {
            URI a = URI.create(url);
            URI b = URI.create(origin);
            return "https".equalsIgnoreCase(a.getScheme())
                && "https".equalsIgnoreCase(b.getScheme())
                && a.getHost() != null
                && a.getHost().equalsIgnoreCase(b.getHost())
                && a.getRawUserInfo() == null
                && effectivePort(a) == effectivePort(b);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static int effectivePort(URI uri) {
        return uri.getPort() == -1 ? 443 : uri.getPort();
    }
}
