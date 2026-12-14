package kr.co.feel2real.codi;

import java.util.ArrayList;
import java.util.List;

/**
 * 「아침 알림」의 순수 규칙. Android 형식을 쓰지 않아 JVM 단위 시험으로 확인한다.
 * 휴대폰 일정(개수·시각·제목)은 기기 안 알림에만 쓰고 서버로 보내지 않는다.
 * 문자·통화 기록·다른 앱 알림·접근성 서비스는 읽지 않는다.
 */
final class MorningBrief {
    static final String DEFAULT_TIME = "07:30";
    static final String BRIEFING_PATH = "/api/dashboard/codi-agent/briefing";
    static final String LINK = "codi://briefing";
    static final String FALLBACK_TITLE = "좋은 아침이에요. 오늘 챙길 일을 모아 봤어요.";
    static final int MAX_LINES = 5;

    /** 알림 한 개: 제목 1줄 + 줄 1~5개. */
    static final class Note {
        final String title;
        final List<String> lines;

        Note(String title, List<String> lines) {
            this.title = title;
            this.lines = lines;
        }
    }

    private MorningBrief() {}

    /** "7:30"·"07:30"만 받는다. 틀리면 기본 07:30. */
    static String normalizeTime(String raw) {
        if (raw == null || !raw.trim().matches("([01]?\\d|2[0-3]):[0-5]\\d")) return DEFAULT_TIME;
        String[] part = raw.trim().split(":");
        return String.format(java.util.Locale.ROOT, "%02d:%s", Integer.parseInt(part[0]), part[1]);
    }

    /**
     * 지금(시·분·초)부터 다음 알림 시각까지의 밀리초. 오늘 시각이 지났으면 내일 같은 시각.
     * minSdk 24라 java.time 대신 숫자로 계산한다(한국은 서머타임이 없다).
     */
    static long delayMillis(int hour, int minute, int second, String time) {
        String[] part = normalizeTime(time).split(":");
        long target = (Integer.parseInt(part[0]) * 60L + Integer.parseInt(part[1])) * 60L;
        long now = (hour * 60L + minute) * 60L + second;
        long wait = target - now;
        if (wait <= 0) wait += 24L * 60 * 60;
        return wait * 1000L;
    }

    /** (10, 0) → "오전 10시", (13, 30) → "오후 1시 30분". 범위 밖이면 빈 글. */
    static String spoken(int hour, int minute) {
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return "";
        String half = hour < 12 ? "오전 " : "오후 ";
        int shown = hour % 12 == 0 ? 12 : hour % 12;
        return half + shown + "시" + (minute == 0 ? "" : " " + minute + "분");
    }

    /** 휴대폰 일정 한 줄. 일정이 없거나 권한이 없으면(count 0 이하) 빈 글. 시각을 모르면 firstHour=-1. */
    static String calendarLine(int count, int firstHour, int firstMinute, String firstTitle) {
        if (count <= 0) return "";
        String title = firstTitle == null ? "" : firstTitle.trim();
        if (title.length() > 20) title = title.substring(0, 20) + "…";
        String at = spoken(firstHour, firstMinute);
        String first = (at.isEmpty() ? "" : at + " ") + title;
        return "오늘 휴대폰 일정이 " + count + "개 있어요." + (first.isBlank() ? "" : " 첫 일정 " + first.trim());
    }

    /**
     * 서버 브리핑(로그인 안 됨·연결 실패면 null)과 휴대폰 일정 줄을 합친다.
     * 둘 다 없으면 null(알림을 띄우지 않음).
     */
    static Note compose(String serverTitle, List<String> serverItems, String calendarLine) {
        List<String> lines = new ArrayList<>();
        if (calendarLine != null && !calendarLine.isBlank()) lines.add(calendarLine.trim());
        if (serverItems != null) {
            for (String item : serverItems) {
                if (lines.size() == MAX_LINES) break;
                if (item != null && !item.isBlank()) lines.add(item.trim());
            }
        }
        boolean hasServer = serverTitle != null && !serverTitle.isBlank();
        if (!hasServer && lines.isEmpty()) return null;
        return new Note(hasServer ? serverTitle.trim() : FALLBACK_TITLE, List.copyOf(lines));
    }

    static boolean isLink(String uri) {
        return uri != null && (uri.equals(LINK) || uri.startsWith(LINK + "?") || uri.startsWith(LINK + "/"));
    }

    static String briefingUrl(String origin) {
        return origin + "/codi?briefing=1";
    }
}
