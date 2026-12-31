package kr.co.feel2real.codi;

import java.util.Locale;

/** 앱 안 브라우저(CodiBrowserPlugin)의 안드로이드 없는 규칙: 열 수 있는 주소, 페이지에 보낼 스크립트 호출 글. */
final class BrowserScript {
    private BrowserScript() {}

    /** 앱 안 브라우저가 열거나 따라갈 수 있는 주소인가(http·https만). intent:·market:·javascript:·file: 등은 열지 않는다. */
    static boolean webUrl(String url) {
        if (url == null) return false;
        String lower = url.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    /** 사용자가 화면을 만진 지 이 시간 안에만 페이지가 인증 앱을 열 수 있다. */
    static final long APP_OPEN_WINDOW_MS = 120_000;

    /**
     * 본인인증처럼 다른 앱을 여는 주소인가(intent:·kakaotalk: 등). 사용자가 방금 화면을 만졌을 때만 연다.
     * 파일·스크립트·앱 안 자료를 가리키는 주소와 전화·문자는 열지 않는다.
     */
    static boolean appUrl(String url, long sinceTouchMs) {
        if (url == null || sinceTouchMs < 0 || sinceTouchMs > APP_OPEN_WINDOW_MS || webUrl(url)) return false;
        String lower = url.trim().toLowerCase(Locale.ROOT);
        if (!lower.matches("(?s)[a-z][a-z0-9+.-]*:.+")) return false;
        return !lower.matches("(?s)(file|content|javascript|data|blob|about|filesystem|chrome|tel|sms|smsto|mailto|android-app):.*");
    }

    /**
     * 브라우저 창 높이. 평소에는 위쪽 42%(아래에 대화와 승인 카드), 「크게」면 전체. 자판이 올라오면 자판 위 공간만 쓰고, 대화에 글을 쓰는
     * 중이면 35%만 남겨 입력칸이 가려지지 않게 한다. 아직 크기를 모르면 -1(MATCH_PARENT).
     */
    static int panelHeight(int total, boolean keyboardUp, int covered, boolean full, boolean typingInChat) {
        if (total <= 0) return -1;
        if (!keyboardUp) return full ? -1 : Math.round(total * 0.42f);
        int visible = Math.max(0, total - covered);
        return typingInChat ? Math.round(visible * 0.35f) : visible;
    }

    /**
     * 자판이 브라우저가 놓인 영역을 실제로 가리는 높이. 휴대폰이 자판만큼 화면을 이미 줄였으면 0이다(두 번 빼서 창이 띠처럼 줄던 일).
     */
    static int keyboardOver(int windowHeight, int areaBottom, int keyboard) {
        return Math.max(0, keyboard - Math.max(0, windowHeight - areaBottom));
    }

    /** 주소 줄에 보일 사이트 이름(예: fss.or.kr). 긴 주소는 가운데가 잘려 어느 사이트인지 알 수 없었다. */
    static String place(String url) {
        if (url == null) return "";
        String host = url.trim().replaceFirst("(?i)^https?://", "").replaceFirst("[/?#].*$", "").replaceFirst("^.*@", "");
        return host.replaceFirst("(?i)^www\\.", "");
    }

    /** 페이지에 넣은 __codiBrowser의 함수를 부르는 글. 인자는 JSON 문자열로 감싸 페이지 코드로 섞이지 않는다. */
    static String call(String function, String... args) {
        StringBuilder out = new StringBuilder("window.__codiBrowser.").append(function).append('(');
        for (int i = 0; i < args.length; i++) {
            if (i > 0) out.append(',');
            out.append(quote(args[i]));
        }
        return out.append(')').toString();
    }

    /** JSON 문자열 글(따옴표·역슬래시·줄바꿈·제어문자·줄 구분자 이스케이프). */
    static String quote(String value) {
        String text = value == null ? "" : value;
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20 || c == ' ' || c == ' ') out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }
}
