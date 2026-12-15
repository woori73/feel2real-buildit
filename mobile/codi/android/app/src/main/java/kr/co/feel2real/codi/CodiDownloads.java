package kr.co.feel2real.codi;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.widget.Toast;

/**
 * 코디 화면의 「내려받기」(비서방 첨부·영상 조각 등). WebView는 내려받기를 스스로 하지 않아 단추를 눌러도 아무 일이 없었다
 * (원장 실사용 2026-12-15). 우리 서버 주소만 휴대폰 「다운로드」 폴더로 받는다. 로그인 쿠키를 함께 보내 원장 권한 그대로 받는다.
 */
final class CodiDownloads {
    static final String STARTED = "내려받는 중이에요. 다 받으면 알림과 「다운로드」 폴더에 있어요.";
    static final String FAILED = "내려받지 못했어요. 잠시 뒤 다시 눌러 주세요.";

    private CodiDownloads() {}

    /** 우리 서버(코디 주소와 같은 출처)의 https 주소만 받는다. 다른 곳 주소는 받지 않는다. */
    static boolean allowed(String url, String origin) {
        if (url == null || origin == null || origin.isEmpty()) return false;
        if (!url.startsWith("https://") && !url.startsWith("http://localhost")) return false;
        return url.equals(origin) || url.startsWith(origin + "/");
    }

    /** 서버가 한글 이름을 filename*=UTF-8''... 로 줄 때 그 이름(기본 함수는 이 꼴을 읽지 못해 숫자 이름이 된다). 없으면 null. */
    static String utf8Name(String disposition) {
        if (disposition == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("filename\\*=(?i:UTF-8)''([^;]+)").matcher(disposition);
        if (!m.find()) return null;
        try {
            String name = java.net.URLDecoder.decode(m.group(1).trim().replace("+", "%2B"), "UTF-8");
            name = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
            return name.isEmpty() ? null : name;
        } catch (java.io.UnsupportedEncodingException | IllegalArgumentException e) {
            return null;
        }
    }

    static void start(Context context, String origin, String url, String userAgent, String disposition, String mime) {
        if (!allowed(url, origin)) return;
        try {
            String name = utf8Name(disposition);
            if (name == null) name = URLUtil.guessFileName(url, disposition, mime);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url))
                .setMimeType(mime)
                .setTitle(name)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) request.addRequestHeader("Cookie", cookie);
            if (userAgent != null) request.addRequestHeader("User-Agent", userAgent);
            DownloadManager manager = context.getSystemService(DownloadManager.class);
            if (manager == null) throw new IllegalStateException("no download manager");
            manager.enqueue(request);
            Toast.makeText(context, STARTED, Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            Toast.makeText(context, FAILED, Toast.LENGTH_LONG).show();
        }
    }
}
