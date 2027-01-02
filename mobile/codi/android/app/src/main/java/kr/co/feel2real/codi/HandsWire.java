package kr.co.feel2real.codi;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 「코디 손」(코디 앱 안의 화면 조작, 원장 2026-12-16 「도우미 코드를 코디 안에」)이 서버와 주고받는 글. 안드로이드 화면 없이 시험한다.
 *
 * <p>서버(PortalProtocol)가 이미 쓰는 공개 형식 그대로다: 서버→폰 {@code {"id","method","params"}}, 폰→서버
 * {@code {"id","status":"success","result"}} 또는 {@code {"id","status":"error","error"}}. 도우미 코드를 옮기지 않고 형식만 맞춘다.
 */
final class HandsWire {
  private HandsWire() {}

  /** 서버에서 온 요청 한 개. */
  static final class Request {
    final String id;
    final String method;
    final JSONObject params;

    Request(String id, String method, JSONObject params) {
      this.id = id;
      this.method = method;
      this.params = params;
    }
  }

  /** 받은 글을 요청으로 읽는다. id·method 가 없으면(알림·형식 다름) null. */
  static Request parse(String text) {
    try {
      JSONObject body = new JSONObject(text);
      String id = body.optString("id", "");
      String method = body.optString("method", "");
      if (id.isEmpty() || method.isEmpty()) return null;
      JSONObject params = body.optJSONObject("params");
      return new Request(id, method, params == null ? new JSONObject() : params);
    } catch (JSONException bad) {
      return null;
    }
  }

  static String ok(String id, Object result) {
    try {
      return new JSONObject().put("id", id).put("status", "success").put("result", result == null ? JSONObject.NULL : result)
          .toString();
    } catch (JSONException impossible) {
      return error(id, "result");
    }
  }

  static String error(String id, String message) {
    try {
      return new JSONObject().put("id", id).put("status", "error").put("error", message == null ? "error" : message).toString();
    } catch (JSONException impossible) {
      return "{\"status\":\"error\"}";
    }
  }

  /** keyboard/input 의 글(base64 UTF-8). 읽지 못하면 빈 글. */
  static String inputText(JSONObject params) {
    try {
      return new String(Base64.getDecoder().decode(params.optString("base64_text", "")), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException bad) {
      return "";
    }
  }

  /** clear=false 면 원래 글 뒤에 붙인다(서버는 늘 clear=true). */
  static String typed(String before, String text, boolean clear) {
    return clear || before == null ? text : before + text;
  }

  /**
   * 글 바꾸기가 거절됐거나, 받았다고 하고도 글이 하나도 안 바뀌었으면 붙여넣기로 다시 넣는다.
   * 입력칸이 글을 다듬어(전화번호 줄표 등) 바뀐 경우는 들어간 것으로 본다.
   */
  static boolean needsPaste(boolean setAccepted, String before, String after, String wanted) {
    if (!setAccepted) return true;
    String b = before == null ? "" : before, a = after == null ? "" : after;
    return a.equals(b) && !b.equals(wanted == null ? "" : wanted);
  }

  /** 글이 이미 들어갔는데 붙여넣기까지 되어 두 번 들어갔는가(2026-12-22 네이버지도 「서울숲서울숲」). */
  static boolean doubled(String after, String wanted) {
    return wanted != null && !wanted.isEmpty() && (wanted + wanted).equals(after);
  }

  /** 화면 요소 하나(접근성 노드에서 옮겨 담은 값). */
  static final class Node {
    String className = "";
    String text = "";
    String description = "";
    String resourceId = "";
    String hint = "";
    int left, top, right, bottom;
    boolean clickable, longClickable, editable, scrollable, password, focusable, focused, supportsSetText, visible = true;
    final List<Node> children = new ArrayList<>();
  }

  /** 서버 PhoneScreen 이 읽는 트리 한 개(a11y_tree). 보이지 않는 요소는 뺀다. */
  static JSONObject tree(Node node) throws JSONException {
    JSONObject out = new JSONObject()
        .put("className", node.className)
        .put("text", node.text)
        .put("contentDescription", node.description)
        .put("resourceId", node.resourceId)
        .put("hint", node.hint)
        .put("boundsInScreen", new JSONObject().put("left", node.left).put("top", node.top)
            .put("right", node.right).put("bottom", node.bottom))
        .put("isClickable", node.clickable)
        .put("isLongClickable", node.longClickable)
        .put("isEditable", node.editable)
        .put("isFocusable", node.focusable)
        .put("isFocused", node.focused)
        .put("supportsSetText", node.supportsSetText)
        .put("isScrollable", node.scrollable)
        .put("isPassword", node.password)
        .put("isVisibleToUser", node.visible);
    JSONArray children = new JSONArray();
    for (Node child : node.children) if (child.visible) children.put(tree(child));
    return out.put("children", children);
  }

  /** state 결과: 트리 + 휴대폰 상태 + 화면 크기. */
  static JSONObject state(JSONObject tree, String appLabel, String packageName, boolean keyboardVisible, int width, int height)
      throws JSONException {
    return new JSONObject()
        .put("a11y_tree", tree == null ? new JSONObject() : tree)
        .put("phone_state", new JSONObject().put("currentApp", appLabel == null ? "" : appLabel)
            .put("packageName", packageName == null ? "" : packageName).put("keyboardVisible", keyboardVisible))
        .put("device_context", new JSONObject().put("screen_bounds", new JSONObject().put("width", width).put("height", height)));
  }

  /** 최신 손만 이 표지를 보낸다. focusedElement는 실제 입력 초점이며 없으면 생략한다. */
  static JSONObject focusedState(JSONObject state, Node focused) throws JSONException {
    JSONObject phone = state.getJSONObject("phone_state");
    phone.put("strictInput", true);
    if (focused != null) phone.put("focusedElement", tree(focused));
    return state;
  }

  /** 글을 넣을 칸이 분명한가: 칸이 여럿이면 서버가 번호로 고른 칸(chosen)이고 커서가 있는 칸이 그중 하나뿐일 때만. */
  static boolean inputTarget(int fields, int same, boolean chosen) {
    return fields == 0 ? !chosen : same == 1 && (fields == 1 || chosen);
  }

  /** 코디 자신의 동작 뒤 이 시간 안의 누르기 기록은 코디 동작이 낸 것으로 본다. */
  static final long OWN_ECHO_MS = 2500;
  /** AccessibilityEvent.TYPE_VIEW_CLICKED·TYPE_VIEW_LONG_CLICKED 값(순수 자바 시험에서도 쓰려고 숫자로). */
  static final int CLICKED = 1, LONG_CLICKED = 2;
  private static final java.util.Set<String> ACTIONS = new java.util.HashSet<>(java.util.Arrays.asList(
      "tap", "swipe", "long_press", "drag", "global", "app", "app/deep-link", "keyboard/input", "keyboard/enter", "keyboard/input_focused", "keyboard/focus_at", "button/send_approved"));

  /** 원장이 승인한 뒤 누를 수 있는 전송 단추 이름(서버 PhoneTaskLoop.DIRECT_SEND와 같게 둔다). */
  private static final java.util.regex.Pattern SEND_LABEL = java.util.regex.Pattern.compile(
      "(?i)^((메시지|메세지|질문|채팅|프롬프트)\\s*[을를]?\\s*)?(전송|보내기|발송)$|^질문하기$|^send(\\s+(message|prompt|question))?$|^ask$");

  static boolean sendLabel(String label) {
    return label != null && SEND_LABEL.matcher(label.trim()).matches();
  }

  /** 단추에 보이는 글: 자기 글 → 설명 → 안쪽 글이 하나일 때 그 글. 안쪽 글이 여럿이면 무슨 단추인지 확실하지 않아 빈 글. */
  static String buttonText(String own, String description, java.util.List<String> inner) {
    if (!own.isEmpty()) return own;
    if (!description.isEmpty()) return description;
    return inner.size() == 1 ? inner.get(0) : "";
  }

  /** AccessibilityWindowInfo.TYPE_APPLICATION·TYPE_SYSTEM 값. */
  static final int APP_WINDOW = 1, SYSTEM_WINDOW = 3;

  /** 앱 위에 떠 있는 작은 창이 (x, y)를 덮는가. 앱·접근성 덧창·시스템 창만 보고, 화면의 절반이 넘는 창과 키보드·분할선은 뺀다. */
  static boolean floatsOver(int windowType, int[] box, int x, int y, int width, int height) {
    if (windowType != APP_WINDOW && windowType != SYSTEM_WINDOW && windowType != 4) return false;
    long area = (long) (box[2] - box[0]) * (box[3] - box[1]);
    return area > 0 && area * 2 <= (long) width * height && x >= box[0] && x < box[2] && y >= box[1] && y < box[3];
  }

  /** 글을 쓰는 중일 수 있는 창인가: 입력 초점을 가진 앱 창·시스템 창(비서가 떠 있는 창)만, 키보드·접근성 덧창·분할선은 뺀다. */
  static boolean typingWindow(int windowType, boolean focused) {
    return focused && (windowType == APP_WINDOW || windowType == SYSTEM_WINDOW);
  }

  /** 화면을 바꾸는 명령인가(읽기·사진·목록은 아님). */
  /** 코디 손(:hands)이 떠 있는 코디에게 「지금 일한다」고 알리는 방송(코디 앱 안에서만, 화면 내용 없음). */
  /** 서버가 우리 앱을 부르는 이름. 채무조정앱은 패키지가 다르지만 서버와는 이 이름으로 주고받는다. */
  static final String OUR_APP = "kr.co.feel2real.codi";

  static String toServer(String pkg, String own) {
    return own.equals(pkg) ? OUR_APP : pkg;
  }

  static String fromServer(String pkg, String own) {
    return OUR_APP.equals(pkg) ? own : pkg;
  }

  static final String BUSY = "kr.co.feel2real.codi.HANDS_BUSY";

  /** 초록 고리를 켤 명령인가: 움직이거나 화면을 볼 때. 연결 확인·앱 목록은 아니다. */
  static boolean busy(String method) {
    return acts(method) || HandsShare.reads(method) && !method.startsWith("take/");
  }

  static boolean acts(String method) {
    return method != null && ACTIONS.contains(method);
  }

  /** 사람이 다른 앱을 누른 것인가: 누르기·길게 누르기만, 코디 앱 자신(말풍선·승인)은 빼고, 코디 동작 직후 메아리는 뺀다. */
  static boolean userTouch(int eventType, String packageName, String ownPackage, long now, long codiActedAt) {
    if (eventType != CLICKED && eventType != LONG_CLICKED) return false;
    if (packageName == null || packageName.equals(ownPackage)) return false;
    return codiActedAt <= 0 || now - codiActedAt > OWN_ECHO_MS;
  }

  /** AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED·TYPE_WINDOW_CONTENT_CHANGED·TYPE_WINDOWS_CHANGED 값. */
  static final int WINDOW_STATE_CHANGED = 32, CONTENT_CHANGED = 2048, WINDOWS_CHANGED = 4194304;

  /**
   * 화면이 실제로 바뀐 이벤트인가(Joyride 조사에서 배움, 원장 2026-12-18 「화면 변화 확인」): 창·내용이 바뀐 것만,
   * 코디 앱 자신(말풍선)과 상태 표시줄(시계)은 뺀다. 끌어 옮기기처럼 글이 그대로인 동작의 성공을 서버가 가린다.
   */
  static boolean screenChange(int eventType, String packageName, String ownPackage) {
    if (eventType != WINDOW_STATE_CHANGED && eventType != CONTENT_CHANGED && eventType != WINDOWS_CHANGED) return false;
    if (packageName == null || packageName.equals(ownPackage)) return false;
    return !packageName.equals("com.android.systemui");
  }

  /** 화면 상태에 「화면이 바뀐 때」(몇 ms 전, -1 = 없음)를 붙인다. */
  static JSONObject changed(JSONObject state, long screenChangeMsAgo) throws JSONException {
    state.getJSONObject("phone_state").put("screenChangeMsAgo", screenChangeMsAgo);
    return state;
  }

  /** 몇 ms 전인가(-1 = 없음). */
  static long msAgo(long now, long at) {
    return at <= 0 ? -1 : Math.max(0, now - at);
  }

  /** 화면 상태에 「사람이 누른 때·코디가 움직인 때」(몇 ms 전)를 붙인다. */
  static JSONObject touched(JSONObject state, long userTouchMsAgo, long codiActionMsAgo) throws JSONException {
    state.getJSONObject("phone_state").put("userTouchMsAgo", userTouchMsAgo).put("codiActionMsAgo", codiActionMsAgo);
    return state;
  }

  /** codi/a11y 답: 손이 서버에 붙어 있으면 접근성은 켜져 있다. */
  static JSONObject accessibility(boolean bound) throws JSONException {
    return new JSONObject().put("state", bound ? "on" : "off").put("bound", bound);
  }

  /** packages 한 줄. */
  static JSONObject app(String packageName, String label) throws JSONException {
    return new JSONObject().put("packageName", packageName).put("label", label == null ? "" : label);
  }

  /** 다시 붙기 간격: 2·4·8·16·30·30…초. */
  static long retryDelayMs(int failures) {
    long seconds = Math.min(30, 1L << Math.min(5, Math.max(1, failures)));
    return seconds * 1000;
  }

  /** 접근성 설정 값(ENABLED_ACCESSIBILITY_SERVICES)에 코디 손이 켜져 있는가. */
  static boolean enabled(String enabledServices, String ownPackage) {
    if (enabledServices == null || ownPackage == null) return false;
    String full = ownPackage + "/" + CodiHands.class.getName();
    String shortName = ownPackage + "/." + CodiHands.class.getSimpleName();
    for (String entry : enabledServices.split(":")) {
      String e = entry.trim();
      if (e.equalsIgnoreCase(full) || e.equalsIgnoreCase(shortName)) return true;
    }
    return false;
  }

  /** 기기 안에 두는 연결 정보(주소·열쇠). 프로세스가 달라도 읽히게 파일 한 개에 JSON 으로 둔다. */
  static String saveLink(String url, String token) throws JSONException {
    return new JSONObject().put("url", url).put("token", token).toString();
  }

  /** 저장된 연결 정보 → {url, token}. 둘 중 하나라도 없으면 null. */
  static String[] readLink(String saved) {
    if (saved == null || saved.isEmpty()) return null;
    try {
      JSONObject body = new JSONObject(saved);
      String url = body.optString("url", ""), token = body.optString("token", "");
      return url.startsWith("wss://") && token.startsWith("f2rp_") ? new String[] {url, token} : null;
    } catch (JSONException bad) {
      return null;
    }
  }
}
