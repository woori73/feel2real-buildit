package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.List;

/** Pure rules for the home-screen widget text and deep link. No Android types so JVM unit tests can run. */
final class CodiWidgetLines {
    static final int MAX_LINES = 3;
    static final String VOICE_LINK = "codi://voice";
    static final String TODAY_PATH = "/api/dashboard/codi-widget/today";
    static final String DEFAULT_ORIGIN = "https://feel2real.co.kr";
    static final String LOGIN = "앱을 열어 로그인해 주세요.";
    static final String OFFLINE = "연결되면 오늘 할 일을 보여 드려요.";
    static final String EMPTY = "눌러서 코디에게 말해 보세요.";

    private CodiWidgetLines() {}

    /** Lines to show after a fetch. {@code cached} is what the widget showed last time. */
    static List<String> display(int httpStatus, List<String> serverLines, List<String> cached) {
        if (httpStatus == 401 || httpStatus == 403) return List.of(LOGIN);
        if (httpStatus == 200) return clip(serverLines);
        return cached == null || cached.isEmpty() ? List.of(OFFLINE) : clip(cached);
    }

    static List<String> clip(List<String> lines) {
        List<String> out = new ArrayList<>();
        if (lines != null) {
            for (String line : lines) {
                if (line == null || line.isBlank()) continue;
                out.add(line.strip());
                if (out.size() == MAX_LINES) break;
            }
        }
        return out.isEmpty() ? List.of(EMPTY) : List.copyOf(out);
    }

    /** 음성 대화를 바로 열 요청: 위젯·앱 바로가기(codi://voice) 또는 기본 디지털 비서 호출(ACTION_ASSIST). */
    static boolean opensVoice(String action, String uri) {
        return ASSIST.equals(action) || isVoiceLink(uri);
    }

    /** android.intent.action.ASSIST (Intent.ACTION_ASSIST). 순수 시험을 위해 문자열로 둔다. */
    static final String ASSIST = "android.intent.action.ASSIST";

    static boolean isVoiceLink(String uri) {
        return uri != null && (uri.equals(VOICE_LINK) || uri.startsWith(VOICE_LINK + "?") || uri.startsWith(VOICE_LINK + "/"));
    }

    /** The app may only load its single build-time HTTPS host (capacitor.config allowNavigation). */
    static String origin(String[] allowNavigation) {
        if (allowNavigation != null) {
            for (String host : allowNavigation) {
                if (host != null && host.matches("[a-z0-9.-]+")) return "https://" + host;
            }
        }
        return DEFAULT_ORIGIN;
    }

    static String voiceUrl(String origin) {
        return origin + "/codi?voice=1";
    }
}
