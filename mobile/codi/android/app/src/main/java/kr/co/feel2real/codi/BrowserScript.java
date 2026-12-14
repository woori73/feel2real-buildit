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
