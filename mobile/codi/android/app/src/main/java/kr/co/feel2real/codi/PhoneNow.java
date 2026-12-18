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
    static final String OPEN = "코디 열기";
    static final String STOP = "멈추기";
    static final String CLOSE = "닫기";
    static final String DONE = "코디가 마쳤어요 · 코디 화면으로 갑니다";
    static final long POLL_MS = 2000;
    /** 끝 표시를 그 앱 화면에 잠깐 보인 뒤 코디 화면으로 간다(원장 2026-12-18). 누르면 전체 글을 보이고 넘어가지 않는다. */
    static final long DONE_MS = 5000;
    /** 끝 줄을 접어 보일 때 줄 수와, 눌러 펼쳤을 때 줄 수. */
    static final int FOLDED_LINES = 4;
    static final int OPEN_LINES = 30;
    /** 끝 줄에 담는 결과 글 길이(더 긴 글은 코디 화면에서 본다). */
    static final int RESULT_CHARS = 800;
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

    /**
     * 끝 표시 글: 첫 줄은 마쳤다는 짧은 말, 다음 줄부터 코디가 남긴 말(원장 2026-12-18 「길어지면 잘림 → 누르면 전체 내용」).
     * 접힌 줄에서는 앞부분만 보이고, 누르면 이 글 전체가 보인다.
     */
    static String finished(String result) {
        if (result == null || result.trim().isEmpty()) return DONE;
        String one = result.replaceAll("[ \\t]+", " ").replaceAll("\\s*\\n\\s*", "\n").trim();
        if (one.length() > RESULT_CHARS) one = one.substring(0, RESULT_CHARS - 1) + "…";
        return DONE + "\n코디: " + one;
    }

    /** [멈추기]는 원장님 차례에만(끝난 뒤에는 멈출 일이 없다). */
    /**
     * 거둔 줄은 다시 띄우지 않는다. 끝 표시는 예외로 두었더니, 코디 앱이 보여 줄을 거둔 직후 끝 표시가 다시 붙어
     * 주인 없는 줄이 되어 [닫기]가 듣지 않았다(원장 2026-12-19 폴드6).
     */
    static boolean mayShow(boolean stopped) {
        return !stopped;
    }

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
