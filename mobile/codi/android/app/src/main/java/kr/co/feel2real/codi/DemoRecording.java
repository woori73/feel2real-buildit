package kr.co.feel2real.codi;

import java.util.regex.Pattern;

/**
 * 비서실장 시연 자체 녹화의 순서 규칙(기기 안, 순수 로직).
 *
 * <p>시작 문장에 「녹화」가 있을 때만 켠다 → 위임 카드 승인 뒤에만 시스템 동의창을 띄운다 → 원장이 동의하면 녹화 → 어떤 끝 경로든 한 번 멈춘다.
 * 녹화 파일은 기기에만 두고 서버·Claude로 보내지 않는다.
 */
final class DemoRecording {
  enum State {
    OFF,
    WANTED,
    ASK_CONSENT,
    RECORDING,
    DECLINED,
    STOPPED
  }

  /** 녹화를 멈춰야 하는 끝 경로. */
  enum End {
    REPORT,
    FAILURE,
    USER_STOP,
    HANDOFF,
    TIMEOUT,
    SERVICE_GONE
  }

  static final String CARD_LINE = "화면 녹화: 함";

  private static final Pattern WANT = Pattern.compile("녹화");
  private static final Pattern REFUSE =
      Pattern.compile("녹화\s*(는|도)?\s*(하지\s*마|안\s*해|말고|없이|빼)|녹화\s*없이|녹화\s*안");

  private State state;

  DemoRecording(String goal) {
    this(wanted(goal));
  }

  /** phone_action 의 record 값(원장이 녹화를 원하는지 모델이 뜻으로 판단). */
  DemoRecording(boolean wanted) {
    state = wanted ? State.WANTED : State.OFF;
  }

  /** 시작 문장에 「녹화」가 있는지만 본다. 「녹화 없이」 같은 말은 끈다. */
  static boolean wanted(String goal) {
    if (goal == null) return false;
    return WANT.matcher(goal).find() && !REFUSE.matcher(goal).find();
  }

  State state() {
    return state;
  }

  /** 위임 카드에 넣을 줄. 녹화하지 않으면 빈 문자열. */
  String cardLine() {
    return state == State.WANTED ? CARD_LINE : "";
  }

  /** 위임 카드 승인. 녹화를 원했을 때만 true(이제 동의창을 띄워도 됨). 승인 전에는 동의창을 띄울 수 없다. */
  boolean approve() {
    if (state != State.WANTED) return false;
    state = State.ASK_CONSENT;
    return true;
  }

  boolean mayRequestConsent() {
    return state == State.ASK_CONSENT;
  }

  /** 시스템 동의창 결과. 거절하면 DECLINED(녹화 없이 진행할지 한 번 묻는다). */
  void consent(boolean granted) {
    if (state != State.ASK_CONSENT) return;
    state = granted ? State.RECORDING : State.DECLINED;
  }

  /** 거절 뒤 「녹화 없이 진행」. */
  void proceedWithout() {
    if (state == State.DECLINED) state = State.OFF;
  }

  boolean recording() {
    return state == State.RECORDING;
  }

  /** 끝 경로. 녹화 중이었으면 true(녹화기를 멈추고 파일을 닫아야 함). 두 번째 호출부터는 false. */
  boolean end(End why) {
    boolean wasRecording = state == State.RECORDING;
    if (state != State.OFF) state = State.STOPPED;
    return wasRecording;
  }

  /** 저장 파일 이름: 날짜_시각(기기 시각). */
  static String fileName(java.time.LocalDateTime at) {
    return String.format(
        java.util.Locale.ROOT,
        "%04d%02d%02d_%02d%02d%02d.mp4",
        at.getYear(),
        at.getMonthValue(),
        at.getDayOfMonth(),
        at.getHour(),
        at.getMinute(),
        at.getSecond());
  }

  /** H.264 인코더는 짝수 크기만 받는다. 화면 크기를 그대로 쓰되 홀수면 1 줄인다. */
  static int even(int size) {
    return size - (size & 1);
  }
}
