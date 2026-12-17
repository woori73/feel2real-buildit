package kr.co.feel2real.codi;

import java.util.UUID;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 떠 있는 코디(원장 2026-12-16 「지금 보는 앱에서 말로 지시하고 그 화면에서 결과 보기」)의 판단만 모은 곳. 안드로이드 화면 없이 시험한다.
 *
 * <p>말한 것을 코디 대화(지금 이어 가던 대화)에 그대로 보내고, 코디의 답을 그 앱 화면에 보인다. 코디 앱에서 보낸 말과 같은 길이라
 * 코디 화면을 다시 열면 같은 대화가 이어져 있다.
 */
final class FloatingTalk {
  private FloatingTalk() {}

  static final String PATH = "/api/dashboard/codi-agent/conversation";
  static final String FACE = "코디";

  /** 접힌 코디의 글: 평소엔 「코디」(옆에 코디 얼굴 그림), 게임 관전 중엔 「👁 코디」. 마이크 표시는 쓰지 않는다(원장 2026-12-17). */
  static String faceLabel(boolean watching) {
    return watching ? GameWatch.FACE : FACE;
  }
  static final String LISTENING = "듣고 있어요… 말씀하세요";
  static final String THINKING = "코디가 하는 중…";
  static final String SPEAK = "말하기";
  static final String SEND = "보내기";
  static final String OPEN = "코디 열기";
  static final String CLOSE = "닫기";
  static final String HINT = "말하거나 여기에 쓰세요";
  static final String FAILED = "코디에 닿지 못했어요. 잠시 뒤 다시 말씀해 주세요.";
  static final String NO_MIC = "마이크를 쓸 수 없어요. 글로 써 주세요(코디 앱에서 마이크 허용).";
  static final int ANSWER_CHARS = 600;
  static final long TIMEOUT_MS = 180_000;

  /** 보낼 글: 코디 앱에서 말로 보낸 것과 같은 모양(voiceInput=true). 이어 가던 대화에 붙는다(conversationId 없음). */
  static String request(String said, UUID requestId) throws JSONException {
    return new JSONObject()
        .put("requestId", requestId.toString())
        .put("message", said == null ? "" : said.trim())
        .put("voiceInput", true)
        .toString();
  }

  /** 받은 답에서 그 화면에 보일 글. 읽지 못하면 null. */
  static String answer(String body) {
    if (body == null || body.isEmpty()) return null;
    try {
      String text = new JSONObject(body).optString("message", "").trim();
      if (text.isEmpty()) return null;
      return clip(plain(text));
    } catch (JSONException bad) {
      return null;
    }
  }

  /** 서버가 거절했을 때 그 이유(있으면). */
  static String refusal(String body) {
    if (body == null || body.isEmpty()) return FAILED;
    try {
      String message = new JSONObject(body).optString("message", "").trim();
      return message.isEmpty() ? FAILED : clip(message);
    } catch (JSONException bad) {
      return FAILED;
    }
  }

  /** 말풍선은 글자 그대로 보인다: 굵게·제목 같은 표시 부호를 걷어 낸다. */
  static String plain(String text) {
    return text.replaceAll("\\(\\s*\\[([^\\]]+)\\]\\(https?://[^)\\s]+\\)\\s*\\)", "($1)")
        .replaceAll("\\[([^\\]]+)\\]\\(https?://[^)\\s]+\\)", "$1")
        .replaceAll("\\(?https?://[^\\s)]+\\)?", "")
        .replace("`", "")
        .replaceAll("[ \\t]+\\n", "\n")
        .replaceAll("(?m)^#{1,6}\\s*", "")
        .replace("**", "")
        .replaceAll("(?m)^\\s*[-*]\\s+", "· ")
        .replaceAll("\\n{3,}", "\n\n")
        .trim();
  }

  static String clip(String text) {
    return text.length() <= ANSWER_CHARS ? text : text.substring(0, ANSWER_CHARS - 1) + "…";
  }

  /** 보낼 만한 말인가(빈 말·한 글자 잡음은 보내지 않는다). */
  static final String GRIP = "━━  끌어서 옮기기  ━━";
  static final String MISSED = "못 들었어요. 「말하기」를 다시 누르거나 글로 써 주세요.";

  /** 못 들었을 때 한 줄: 마이크 권한이 없으면 그 안내, 아니면 다시 말하기. */
  static String missed(boolean noMic) {
    return noMic ? NO_MIC : MISSED;
  }

  /** 못 들은 까닭을 한 줄 덧붙인다(원장 실사용에서 원인을 바로 알 수 있게). error 0이면 덧붙이지 않는다. */
  static String missed(boolean noMic, int error) {
    String base = missed(noMic);
    String why = why(error);
    return why == null || noMic ? base : base + " (" + why + ")";
  }

  /** 안드로이드 받아쓰기 오류 번호 → 사람 말. */
  static String why(int error) {
    switch (error) {
      case 0: return null;
      case 1: case 2: return "인터넷 연결 문제";
      case 3: return "녹음 오류";
      case 4: return "받아쓰기 서버 문제";
      case 5: return "듣기를 시작하지 못함";
      case 6: return "말소리가 들리지 않음";
      case 7: return "말을 알아듣지 못함";
      case 8: return "마이크를 다른 곳에서 쓰는 중";
      case 9: return "마이크 권한 없음";
      default: return "오류 " + error;
    }
  }

  /** 끝 결과 없이 듣기가 닫혔을 때 보낼 중간 결과(보낼 만하면 다듬어서, 아니면 null). */
  static String fallback(String partial) {
    return worthSending(partial) ? partial.trim() : null;
  }

  static boolean worthSending(String said) {
    return said != null && said.trim().length() >= 2;
  }

  /** 떠 있는 코디를 보일까: 코디 앱이 안 보이고, 다른 앱 위 표시가 허용됐고, 코디 통화의 떠 있는 코디가 없을 때. */
  static boolean shown(boolean appVisible, boolean overlayAllowed, boolean inCall, boolean closedByUser) {
    return !appVisible && overlayAllowed && !inCall && !closedByUser;
  }

  /** 손가락이 이만큼(dp) 넘게 움직이면 누르기가 아니라 옮기기다. */
  static final int DRAG_SLOP_DP = 10;

  /** 누르기인가 옮기기인가(원장 2026-12-16: 「코디」가 자판을 가려 옮길 수 있어야 한다). */
  static boolean isDrag(float dx, float dy, float slopPx) {
    return dx * dx + dy * dy > slopPx * slopPx;
  }

  /**
   * 오른쪽 아래 기준(Gravity.BOTTOM|END) 창의 새 자리. 손가락이 오른쪽·아래로 가면 x·y는 줄어든다. 화면 밖으로는 나가지 않는다.
   * 돌려주는 값: {x, y}.
   */
  static int[] moved(int startX, int startY, float dx, float dy, int maxX, int maxY) {
    int x = Math.max(0, Math.min(maxX, Math.round(startX - dx)));
    int y = Math.max(0, Math.min(maxY, Math.round(startY - dy)));
    return new int[] {x, y};
  }

  // 원장 실사용 2026-12-16: 말하다 잠깐 쉬면 바로 보내지고, 코디가 답하는 동안 말·글을 넣을 수 없고, 펼친 창을 손 모양으로 되돌릴 수 없었다.
  static final String FOLD = "접기";
  static final String PAUSE = "멈춤";
  static final String HEARD = "받아 적었어요. 더 말하거나 고친 뒤 「보내기」를 누르세요.";
  static final String PAUSED = "멈췄어요. 다시 말하거나 써 주세요.";
  /** 말이 끝났다고 보기 전에 기다리는 조용함(밀리초). 짧으면 말하다 숨 쉬는 사이에 끊긴다. */
  static final int SILENCE_MS = 3000;

  /**
   * 다시 듣기 전 기다림(밀리초). 원장 실사용 2026-12-17: 새 앱에서 「못 들었어요」만 나왔다. 최소 듣기 시간 설정은 받아쓰기에 따라 듣기를
   * 막을 수 있어 뺐고, 앞 듣기 화면이 마이크를 놓기 전에 다시 열지 않게 기다린다.
   */
  static final long RETRY_DELAY_MS = 1200;

  /** 말을 시작하기 전에 듣기가 닫혔을 때(받아 적은 말 없음·마이크 문제 아님) 한 번은 저절로 다시 듣는다. */
  static boolean listenAgainQuiet(boolean noMic, boolean hasText, int retries) {
    return !noMic && !hasText && retries < 1;
  }

  /** 말한 것을 코디 손에게 바로 맡기는 곳(원장 2026-12-17 「말하면 바로 실행」). */
  static final String START_PATH = "/api/codi/phone/now/start";

  static String startPath(String said) {
    try {
      return START_PATH + "?text=" + java.net.URLEncoder.encode(said == null ? "" : said.trim(), "UTF-8");
    } catch (java.io.UnsupportedEncodingException never) {
      return START_PATH;
    }
  }

  /** 코디 손 시작 답에서 말풍선 한 줄. 읽지 못하면 FAILED. */
  static String started(String body) {
    if (body == null || body.isEmpty()) return FAILED;
    try {
      String line = new JSONObject(body).optString("line", "").trim();
      return line.isEmpty() ? FAILED : clip(line);
    } catch (JSONException bad) {
      return FAILED;
    }
  }

  /** 받아 적은 말을 입력칸 글 뒤에 잇는다. */
  static String joined(CharSequence before, String said) {
    String head = before == null ? "" : before.toString().trim();
    String tail = said == null ? "" : said.trim();
    if (head.isEmpty()) return tail;
    if (tail.isEmpty()) return head;
    return head + " " + tail;
  }

  /** 이어 듣기 한도(시끄러운 곳에서 끝없이 받아 적지 않게). */
  static final int MAX_ROUNDS = 8;

  /** rounds번째 마디를 받아 적은 뒤 다시 들을까. */
  static boolean listenAgain(int rounds) {
    return rounds < MAX_ROUNDS;
  }

  /** 멈출 곳: 돌던 대화 턴이 있으면 그 턴(답 만들기와 그 턴의 휴대폰 일을 함께 멈춤), 없으면 휴대폰 일만. */
  static String stopPath(java.util.UUID turn) {
    return turn == null ? PhoneNow.STOP_PATH : PATH + "/turns/" + turn + "/stop";
  }
}
