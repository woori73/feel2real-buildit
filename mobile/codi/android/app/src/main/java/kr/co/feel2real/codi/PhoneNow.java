package kr.co.feel2real.codi;

/**
 * 「작업 화면 위 코디」(원장 2026-12-16)의 판단만 모은 곳(안드로이드 없이 시험한다). 코디가 휴대폰 작업 중일 때 다른 앱 위에
 * 「코디가 하는 일」과 「원장님 차례」를 한 줄로 보인다. 로그인하려고 코디 대화로 돌아가 카드를 찾지 않게 한다.
 */
final class PhoneNow {
    static final String PATH = "/api/codi/phone/now";
    static final String STOP_PATH = "/api/codi/phone/now/stop";
    static final String ANSWER_PATH = "/api/codi/phone/now/answer";
    static final String REPLY_PATH = "/api/codi/phone/now/reply";
    static final String YES = "예";
    static final String NO = "아니요";
    static final String SEND = "보내기";
    static final String SPEAK = "말하기";
    static final String REPLY_HINT = "여기에 답을 쓰거나 「말하기」";
    static final int RESULT_CHARS = 160;
    static final String OPEN = "코디 열기";
    static final String STOP = "멈추기";
    static final String CLOSE = "닫기";
    static final String DONE = "코디가 마쳤어요 · 결과는 코디에서 보세요";
    static final long POLL_MS = 2000;
    /** 끝났다는 표시는 그 앱 화면에 넉넉히 남겨 사용자가 코디로 돌아오지 않고도 알게 한다(원장 2026-12-16: 「마지막 앱에 아무 표시가 없음」). */
    static final long DONE_MS = 20000;
    /** 작업이 없을 때 몇 번 더 보고 그만 볼지(코디 앱을 나간 직후 작업이 막 시작될 수 있다). */
    static final int IDLE_POLLS = 3;
    static final int MAX_CHARS = 70;

    enum Look { HIDE, WATCHING, YOUR_TURN, ASK, ASK_TEXT, FINISHED }

    private PhoneNow() {}

    /** 코디가 하는 중이면 손이 닿지 않는 반투명 줄(코디의 누르기를 막지 않게), 원장님 차례면 누를 수 있는 줄. */
    static Look look(boolean running, boolean yourTurn) {
        if (!running) return Look.HIDE;
        return yourTurn ? Look.YOUR_TURN : Look.WATCHING;
    }

    /**
     * 그 앱 화면에서 묻기(원장 2026-12-16 「앱 화면에서 요청하고 승인받도록」): 마지막 단추는 [예]·[아니요](ASK), 원장님만 아는 것은
     * 답 쓰는 칸·말하기(ASK_TEXT). 묻는 것이 없으면 예전 그대로.
     */
    static Look look(boolean running, boolean yourTurn, String ask, boolean askFree) {
        if (running && ask != null && !ask.isEmpty()) return askFree ? Look.ASK_TEXT : Look.ASK;
        return look(running, yourTurn);
    }

    /** 누를 수 있는 줄인가: 원장님 차례·묻기·끝 표시만(코디가 하는 중에는 코디의 누르기를 막지 않게 손이 닿지 않는다). */
    static boolean touchable(Look look) {
        return look == Look.YOUR_TURN || look == Look.ASK || look == Look.ASK_TEXT || look == Look.FINISHED;
    }

    /** 글을 쓸 수 있어야 하는 줄인가(키보드가 뜨게 한다). */
    static boolean typing(Look look) {
        return look == Look.ASK_TEXT;
    }

    /** [예]·[아니요] 답 주소. */
    static String answerPath(boolean yes) {
        return ANSWER_PATH + "?yes=" + yes;
    }

    /** 쓴 답 주소(글은 주소 안에 안전하게 넣는다). */
    static String replyPath(String text) {
        try {
            return REPLY_PATH + "?text=" + java.net.URLEncoder.encode(text == null ? "" : text.trim(), "UTF-8");
        } catch (java.io.UnsupportedEncodingException impossible) {
            return REPLY_PATH;
        }
    }

    /** 끝 표시 줄: 결과가 있으면 그 결과(코디 화면으로 돌아가지 않고 그 앱 화면에서 보인다, 원장 2026-12-16). */
    static String finished(String result) {
        if (result == null || result.trim().isEmpty()) return DONE;
        String one = result.replaceAll("\\s+", " ").trim();
        return "코디: " + (one.length() <= RESULT_CHARS ? one : one.substring(0, RESULT_CHARS - 1) + "…");
    }

    /** [멈추기]는 원장님 차례에만(끝난 뒤에는 멈출 일이 없다). */
    static boolean showsStop(Look look) {
        return look == Look.YOUR_TURN;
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
