package kr.co.feel2real.codi;

/**
 * 「작업 화면 위 코디」(원장 2026-12-16)의 판단만 모은 곳(안드로이드 없이 시험한다). 코디가 휴대폰 작업 중일 때 다른 앱 위에
 * 「코디가 하는 일」과 「원장님 차례」를 한 줄로 보인다. 로그인하려고 코디 대화로 돌아가 카드를 찾지 않게 한다.
 */
final class PhoneNow {
    static final String PATH = "/api/codi/phone/now";
    static final String STOP_PATH = "/api/codi/phone/now/stop";
    static final String OPEN = "코디 열기";
    static final String STOP = "멈추기";
    static final String DONE = "코디가 마쳤어요 · 결과는 코디에서 보세요";
    static final long POLL_MS = 2000;
    static final long DONE_MS = 5000;
    /** 작업이 없을 때 몇 번 더 보고 그만 볼지(코디 앱을 나간 직후 작업이 막 시작될 수 있다). */
    static final int IDLE_POLLS = 3;
    static final int MAX_CHARS = 70;

    enum Look { HIDE, WATCHING, YOUR_TURN }

    private PhoneNow() {}

    /** 코디가 하는 중이면 손이 닿지 않는 반투명 줄(코디의 누르기를 막지 않게), 원장님 차례면 누를 수 있는 줄. */
    static Look look(boolean running, boolean yourTurn) {
        if (!running) return Look.HIDE;
        return yourTurn ? Look.YOUR_TURN : Look.WATCHING;
    }

    /** 계속 볼지: 작업 중이면 계속, 없으면 한 번이라도 띄웠으면 그만, 아니면 몇 번만 더 본다. */
    static boolean keepPolling(boolean running, boolean everShown, int idlePolls) {
        if (running) return true;
        return !everShown && idlePolls < IDLE_POLLS;
    }

    static String clip(String line) {
        if (line == null) return "";
        String one = line.replaceAll("\\s+", " ").trim();
        return one.length() <= MAX_CHARS ? one : one.substring(0, MAX_CHARS - 1) + "…";
    }
}
