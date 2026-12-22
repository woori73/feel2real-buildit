package kr.co.feel2real.codi;

/**
 * 떠 있는 코디의 「작은 얼굴 동그라미 + 위 섬(아일랜드)」 모양(원장 2026-12-18) 판단만 모은 곳. 안드로이드 화면 없이 시험한다.
 *
 * <p>평소(IDLE)에는 화면 가장자리에 코디 얼굴 동그라미만 있다. 누르면 화면 위 가운데에 검은 알약 모양 섬이 펼쳐져 듣는다
 * (ISLAND_LISTENING). 코디 손이 휴대폰을 누르는 동안(ISLAND_WORKING)에는 섬이 진행 한 줄만 보이고 손이 닿지 않아(누르기가
 * 아래 앱으로 지나감) 코디의 누르기를 막지 않는다. 이때는 듣기 화면이 저절로 열리지 않는다.
 */
final class FloatingIsland {
  private FloatingIsland() {}

  enum State { IDLE, ISLAND_LISTENING, ISLAND_WORKING }

  /** 섬 줄에 보이는 글의 종류. 들은 말은 최근 말(뒤쪽)이 보이게, 답·진행은 앞쪽이 보이게 자른다. */
  enum Line { HEARD, ANSWER, WORKING }

  static final int CIRCLE_DP = 48;
  static final int ISLAND_HEIGHT_DP = 46;
  static final int ISLAND_MAX_DP = 360;
  static final float ISLAND_WIDTH_RATIO = 0.8f;
  static final int STOP_CHIP_DP = 34;
  static final int EDGE_MARGIN_DP = 6;
  static final int CLOSE_TARGET_DP = 56;
  static final int CLOSE_BOTTOM_DP = 56;
  /** 끌어 온 동그라미 가운데가 닫기 표적 가운데에서 이만큼(dp) 안이면 닫는다. */
  static final int CLOSE_RADIUS_DP = 56;
  static final long ANIM_MS = 150;
  static final int STEP_CHARS = 24;
  /** 펼쳐 볼 글이 이보다 길면 섬 아래에 저절로 펼친다(한 줄로는 다 못 읽는다). */
  static final int AUTO_DETAIL_CHARS = 40;

  static final String SAY_NOW = "말씀하세요";
  static final String WORKING = "코디가 일하는 중";
  static final String STOP_GLYPH = "■";
  static final String OPEN_GLYPH = "↗";
  static final String MORE_GLYPH = "⋯";
  static final String CLOSE_GLYPH = "✕";
  static final String TYPE = "쓰기";
  /** 읽어 주기(접근성) 이름. */
  static final String SPEAK_LABEL = "코디 말하기";
  static final String STOP_LABEL = "멈춤";
  static final String OPEN_LABEL = "코디 열기";
  static final String MORE_LABEL = "더보기";
  static final String CLOSE_LABEL = "여기로 끌어 놓으면 닫기";

  /** 동그라미를 눌렀다: 섬을 펼쳐 듣는다. 코디가 일하는 중이면 그대로(듣기 화면이 작업을 가리지 않게). */
  static State tapCircle(State state) {
    return state == State.ISLAND_WORKING ? State.ISLAND_WORKING : State.ISLAND_LISTENING;
  }

  /** [접기]: 동그라미로 돌아간다. 일하는 중에는 접히지 않고 진행 섬을 그대로 둔다. */
  static State fold(State state) {
    return state == State.ISLAND_WORKING ? State.ISLAND_WORKING : State.IDLE;
  }

  /** 코디 손이 누르기 시작하면 진행 섬, 끝나면(원장님 차례·묻기·끝) 동그라미로. 일하지 않던 상태는 그대로. */
  static State work(State state, boolean working) {
    if (working) return State.ISLAND_WORKING;
    return state == State.ISLAND_WORKING ? State.IDLE : state;
  }

  /** 들을 수 있는 상태인가: 펼친 섬에서만. 일하는 중·접힌 동그라미에서는 듣기 화면을 열지 않는다. */
  static boolean mayListen(State state) {
    return state == State.ISLAND_LISTENING;
  }

  static boolean circleShown(State state) {
    return state == State.IDLE;
  }

  static boolean islandShown(State state) {
    return state != State.IDLE;
  }

  /** 섬에 손이 닿는가: 일하는 중에는 닿지 않는다(코디 손의 누르기가 아래 앱으로 지나가게). */
  static boolean islandTouchable(State state) {
    return state == State.ISLAND_LISTENING;
  }

  /** 섬 너비: 화면의 80%, 넓은 화면(펼친 폴드)에서는 최대 360dp. */
  static int islandWidth(int screenPx, int maxPx) {
    return Math.max(0, Math.min(Math.round(screenPx * ISLAND_WIDTH_RATIO), maxPx));
  }

  /** 진행 섬 ■ 단추의 왼쪽 자리(위·왼쪽 기준, px): 가운데 놓인 섬의 오른쪽 끝 안쪽. */
  static int stopChipX(int screenPx, int islandPx, int chipPx, int insetPx) {
    return (screenPx + islandPx) / 2 - chipPx - insetPx;
  }

  /** 놓은 동그라미를 가까운 옆 가장자리에 붙인다(위·왼쪽 기준 x, px). */
  static int snapX(int x, int sizePx, int screenPx, int marginPx) {
    int center = x + sizePx / 2;
    return center < screenPx / 2 ? marginPx : Math.max(marginPx, screenPx - sizePx - marginPx);
  }

  /** 동그라미의 높이 자리를 화면 안(위·아래 여백 안)에 둔다. */
  static int clampY(int y, int sizePx, int screenPx, int topPx, int bottomPx) {
    int max = Math.max(topPx, screenPx - sizePx - bottomPx);
    return Math.max(topPx, Math.min(max, y));
  }

  /** 끌던 동그라미 가운데가 아래 「✕」 표적 안인가. */
  static boolean inCloseTarget(float cx, float cy, float targetCx, float targetCy, float radiusPx) {
    float dx = cx - targetCx;
    float dy = cy - targetCy;
    return dx * dx + dy * dy <= radiusPx * radiusPx;
  }

  /** 듣는 중 섬 줄: 들은 말이 없으면 「말씀하세요」, 있으면 한 줄로 편 말. */
  static String listeningLine(String heard) {
    String one = oneLine(heard);
    return one.isEmpty() ? SAY_NOW : one;
  }

  /** 일하는 중 섬 줄: 「코디가 일하는 중 · 짧은 단계」. 단계가 길면 앞쪽만. */
  /** 일하는 중 알림이 이만큼 끊기면 끝난 것으로 보고 섬을 접는다(작업 중에는 2초마다 새로 온다). */
  static final long WORKING_STALE_MS = 20000;

  /** 마지막 「일하는 중」 알림 뒤 너무 오래 지났는가(원장 실사용 2026-12-18: 끝났는데 섬이 「일하는 중」에 머묾). */
  static boolean workingStale(long lastWorkingAt, long now) {
    return now - lastWorkingAt >= WORKING_STALE_MS;
  }

  static String workingLine(String step) {
    String one = oneLine(step);
    if (one.isEmpty()) return WORKING;
    // 「…」는 단추처럼 보여 누르게 된다(원장 실사용 2026-12-18: 일하는 중 섬은 눌리지 않아 아래 앱이 눌렸다) → 그냥 자른다.
    if (one.length() > STEP_CHARS) one = one.substring(0, STEP_CHARS);
    return WORKING + " · " + one;
  }

  /** 줄이 넘칠 때 어느 쪽을 남길까: 들은 말은 방금 한 말(뒤쪽)을, 그 밖에는 앞쪽을. */
  static boolean keepTail(Line kind) {
    return kind == Line.HEARD;
  }

  /** 섬 아래 전체 글을 저절로 펼칠까: 한 줄에 다 안 들어갈 만큼 길 때만. */
  static boolean autoDetail(String full) {
    return full != null && full.trim().length() > AUTO_DETAIL_CHARS;
  }

  /** 코디 손이 마지막으로 움직인 뒤 초록 고리를 켜 두는 시간. */
  static final long GLOW_MS = 6_000;
  /** 움직인 직후에는 깜빡이지 않는다: 비서가 앞뒤 사진을 견줄 때 고리 때문에 화면이 바뀐 것으로 보이지 않게. */
  static final long GLOW_STEADY_MS = 1_500;
  static final int GLOW_LOW = 90;

  /** 초록 고리 진하기(0이면 끔): 처음에는 진하게, 그다음 부드럽게 깜빡이다가 꺼진다. */
  static int glow(long sinceMs) {
    if (sinceMs < 0 || sinceMs >= GLOW_MS) return 0;
    if (sinceMs < GLOW_STEADY_MS) return 255;
    double wave = (1 + Math.cos((sinceMs - GLOW_STEADY_MS) * 2 * Math.PI / 1_500)) / 2;
    return (int) Math.round(GLOW_LOW + (255 - GLOW_LOW) * wave);
  }

  /** 여러 줄·겹친 빈칸을 한 줄로 편다. */
  static String oneLine(String text) {
    return text == null ? "" : text.replaceAll("\\s+", " ").trim();
  }
}
