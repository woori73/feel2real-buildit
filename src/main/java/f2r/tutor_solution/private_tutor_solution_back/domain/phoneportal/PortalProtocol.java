package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Mobilerun Portal 「Reverse Connection」 메시지 형식(공개 문서 docs/reverse-connection.md·docs/local-api.md 그대로).
 *
 * <p>서버 → 휴대폰: {@code {"id","method","params"}}. 휴대폰 → 서버: {@code {"id","status":"success","result"}} 또는
 * {@code {"id","status":"error","error"}}. id 없는 {@code {"method":"events/device",...}}는 알림이라 기다리는 답이 아니다.
 */
public final class PortalProtocol {
  private PortalProtocol() {}

  static final JsonMapper JSON = JsonMapper.builder().build();

  /** Android AccessibilityService.GLOBAL_ACTION_BACK. */
  static final int GLOBAL_BACK = 1;
  /** Android AccessibilityService.GLOBAL_ACTION_HOME. */
  static final int GLOBAL_HOME = 2;
  /** Android AccessibilityService.GLOBAL_ACTION_RECENTS(최근 앱)·GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN(분할화면). */
  static final int GLOBAL_RECENTS = 3;
  static final int GLOBAL_SPLIT_SCREEN = 7;
  /** Android AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS(알림창)·GLOBAL_ACTION_QUICK_SETTINGS(빠른 설정창). */
  static final int GLOBAL_NOTIFICATIONS = 4;
  static final int GLOBAL_QUICK_SETTINGS = 5;

  /** 휴대폰에 보내는 명령 하나. */
  public record Command(String method, Map<String, Object> params) {
    public Command {
      params = Map.copyOf(params);
    }
  }

  static Command tap(int x, int y) {
    return new Command("tap", ordered("x", x, "y", y));
  }

  /** 앞 앱의 단추 누르기: 작은 영상 창이나 코디 동그라미가 그 자리를 덮고 있으면 휴대폰이 아래 단추를 직접 누른다(앱 0.4.83+, 그 전 앱은 보통 누르기). */
  static Command tapInApp(int x, int y) {
    return new Command("tap", ordered("x", x, "y", y, "inApp", true));
  }

  static Command swipe(int startX, int startY, int endX, int endY, int durationMs) {
    return new Command("swipe", ordered("startX", startX, "startY", startY, "endX", endX, "endY", endY, "duration", durationMs));
  }

  /** 한 자리를 길게 누른다(코디 손 0.4.50+). 옛 휴대폰은 모르는 명령이라 거절한다 → 같은 자리 swipe로 대신한다. */
  static Command longPress(int x, int y, int durationMs) {
    return new Command("long_press", ordered("x", x, "y", y, "durationMs", durationMs));
  }

  /**
   * 길게 눌러 들고(holdMs) → 끝점까지 옮기고(moveMs) → 놓을 자리에서 머문 뒤(endHoldMs) 놓는다(코디 손 0.4.50+, 홈 화면 아이콘 옮기기·폴더 만들기).
   */
  static Command drag(int startX, int startY, int endX, int endY, int holdMs, int moveMs, int endHoldMs) {
    return new Command("drag", ordered("startX", startX, "startY", startY, "endX", endX, "endY", endY,
        "holdMs", holdMs, "moveMs", moveMs, "endHoldMs", endHoldMs));
  }

  static Command back() {
    return new Command("global", ordered("action", GLOBAL_BACK));
  }

  /** 홈 화면(바탕화면)으로 간다(실사용 2026-12-18: 홈 버튼이 없어 「홈 화면 열기」를 원장님께 넘김). back과 같은 global 명령. */
  static Command home() {
    return new Command("global", ordered("action", GLOBAL_HOME));
  }

  /** 알림창(quick=false) 또는 빠른 설정창(quick=true)을 연다. back과 같은 global 명령, 접근성 서비스의 전역 동작 번호만 다르다. */
  static Command panel(boolean quick) {
    return new Command("global", ordered("action", quick ? GLOBAL_QUICK_SETTINGS : GLOBAL_NOTIFICATIONS));
  }

  /** 최근 앱 화면을 연다. */
  static Command recents() {
    return new Command("global", ordered("action", GLOBAL_RECENTS));
  }

  /** 앞 앱을 분할화면으로 바꾼다(다시 부르면 끝낸다). */
  static Command splitScreen() {
    return new Command("global", ordered("action", GLOBAL_SPLIT_SCREEN));
  }

  /** 읽기만 하는 명령인가(다시 보내도 휴대폰 화면이 바뀌지 않는다). 연결이 바뀌는 순간 끊긴 명령은 이것만 다시 보낸다. */
  static boolean readOnly(Command command) {
    return switch (command.method()) {
      case "state", "screenshot", "codi/a11y", "packages", "take/frame", "web/frame", "web/read", "web/screenshot" -> true;
      default -> false;
    };
  }

  static Command launch(String packageName) {
    return new Command("app", ordered("package", packageName, "stopBeforeLaunch", false));
  }

  /** 앱 딥링크·웹 주소를 ACTION_VIEW로 연다(Portal app/deep-link). 앱 화면을 여러 번 누르는 대신 바로 원하는 화면으로 간다. */
  static Command deepLink(String uri) {
    return new Command("app/deep-link", ordered("deepLink", uri));
  }

  /** 입력칸 글 넣기. Portal은 base64(UTF-8) 글을 받고 clear=true면 칸을 비운 뒤 넣는다. */
  static Command input(String text) {
    return new Command("keyboard/input",
        ordered("base64_text", Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8)), "clear", true));
  }

  static Command inputFocused(PhoneScreen screen, PhoneScreen.Node field, String value) {
    return new Command("keyboard/input_focused", ordered("package", screen.packageName(),
        "left", field.left(), "top", field.top(), "right", field.right(), "bottom", field.bottom(),
        "type", field.type(), "resourceId", field.resourceId(),
        "base64_text", Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8)), "clear", true,
        "chosen", screen.nodes().stream().filter(PhoneScreen.Node::editable).count() > 1));
  }

  static Command approvedSend(PhoneScreen screen, PhoneScreen.Node button, String draft) {
    return new Command("button/send_approved", ordered("package", screen.packageName(),
        "left", button.left(), "top", button.top(), "right", button.right(), "bottom", button.bottom(),
        "resourceId", button.resourceId(), "label", button.actionText().isBlank() ? (button.hint().isBlank() ? "전송" : button.hint()) : button.actionText(),
        "draft", draft));
  }

  static Command focusAt(PhoneScreen screen, int x, int y) {
    return new Command("keyboard/focus_at", ordered("package", screen.packageName(), "x", x, "y", y));
  }

  /** 지금 입력칸에서 엔터(키보드 실행 키)를 누른다(코디 손 0.4.57+, 블로그 주소 끝 엔터로 링크 만들기). 옛 휴대폰은 모르는 명령이라 거절한다. */
  static Command enter() {
    return new Command("keyboard/enter", Map.of());
  }

  /** 접근성 트리 + 휴대폰 상태. 역방향 연결에서 state는 전체 트리(state_full)를 준다. filter=true는 1% 미만 작은 요소를 뺀다. */
  static Command state() {
    return new Command("state", ordered("filter", true));
  }

  static Command screenshot() {
    return new Command("screenshot", ordered("hideOverlay", true));
  }

  /** 「코디 도우미」 화면 조작 권한(접근성) 상태. 도우미 0.8.12+는 접근성이 꺼져 있어도 답한다. */
  static Command accessibility() {
    return new Command("codi/a11y", Map.of());
  }

  /** 위험 화면 경고를 휴대폰 알림으로 띄운다(코디 앱 0.4.67+). 종류만 보내고 화면 글은 보내지 않는다. */
  static Command risk(java.util.List<PhoneRisk.Kind> kinds, String id) {
    return new Command("codi/risk", ordered("kind", kinds.stream().map(Enum::name).collect(java.util.stream.Collectors.joining(",")), "id", id));
  }

  /** 사용자가 그 경고 알림에서 「직접 확인했어요」를 눌렀는가("allowed"). */
  static Command riskAllowed(String id) {
    return new Command("codi/risk_allowed", ordered("id", id));
  }

  static Command packages() {
    return new Command("packages", Map.of());
  }

  /** 코디 손의 전용 웹 화면(코디 앱 0.4.81+)에 보내는 명령: open·read·click·type·back·screenshot·close와 이어받기의 frame·tap·swipe·text·choose. */
  public static Command web(String action, Map<String, Object> params) {
    return new Command("web/" + action, params);
  }

  /** 화면 이어받기(코디 앱 0.4.81+): 지금 화면 한 장. 꺼져 있으면 사진 없이 상태만 온다. */
  static Command takeFrame() {
    return new Command("take/frame", Map.of());
  }

  /** 꺼진 화면을 켠다. 휴대폰 잠금은 풀지 않는다. */
  static Command takeWake() {
    return new Command("take/wake", Map.of());
  }

  /** 주인이 직접 친 글. 서버에 남기지 않는다. */
  static Command takeText(String text) {
    return new Command("take/text", Map.of("base64_text", base64(text)));
  }

  /** 주인이 이어받기로 낸 동작 표지: 앱이 「사람이 만짐」으로 적어, 일하던 비서가 손을 뗀다. */
  static Command byPerson(Command command) {
    var params = new LinkedHashMap<>(command.params());
    params.put("human", true);
    return new Command(command.method(), params);
  }

  static String base64(String text) {
    return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  private static Map<String, Object> ordered(Object... pairs) {
    var map = new LinkedHashMap<String, Object>();
    for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], pairs[i + 1]);
    return map;
  }

  /** 명령 하나를 보낼 글로 만든다. */
  public static String encode(String id, Command command) {
    var body = new LinkedHashMap<String, Object>();
    body.put("id", id);
    body.put("method", command.method());
    body.put("params", command.params());
    return JSON.writeValueAsString(body);
  }

  /** 휴대폰이 먼저 보낸 비서 알림("event":"notice"). 답이 아니다. */
  public record Notice(String app, String title, String text, String key) {}

  /** 받은 글을 비서 알림으로 읽는다. 다른 글은 비어 있다. */
  public static Optional<Notice> notice(String text) {
    JsonNode node;
    try {
      node = JSON.readTree(text);
    } catch (JacksonException malformed) {
      return Optional.empty();
    }
    if (node == null || !node.isObject() || !"notice".equals(node.path("event").asText(""))) return Optional.empty();
    return Optional.of(new Notice(node.path("app").asText(""), node.path("title").asText(""),
        node.path("text").asText(""), node.path("key").asText("")));
  }

  /** 휴대폰이 보낸 답. ok=false면 error에 이유가 있다. */
  public record Reply(String id, boolean ok, JsonNode result, String error) {}

  /** 받은 글을 답으로 읽는다. 알림(id 없음)·형식이 다른 글·요청 모양(method 있음)은 비어 있다. */
  public static Optional<Reply> decode(String text) {
    JsonNode node;
    try {
      node = JSON.readTree(text);
    } catch (JacksonException malformed) {
      return Optional.empty();
    }
    if (node == null || !node.isObject()) return Optional.empty();
    JsonNode id = node.get("id");
    if (id == null || id.isNull() || node.hasNonNull("method")) return Optional.empty();
    String status = node.path("status").asText("");
    if ("error".equals(status) || (!node.has("result") && node.has("error"))) {
      JsonNode error = node.get("error");
      String message = error == null ? "error" : error.isString() ? error.asText() : error.toString();
      return Optional.of(new Reply(id.asText(), false, null, message));
    }
    return Optional.of(new Reply(id.asText(), true, inner(node.get("result")), null));
  }

  /** 일부 결과는 JSON을 글자로 감싸 보낸다(예: state의 Success(String)). 그 경우 한 번 더 읽는다. */
  private static JsonNode inner(JsonNode result) {
    if (result == null) return tools.jackson.databind.node.NullNode.getInstance();
    if (result.isString()) {
      String text = result.asText().strip();
      if (text.startsWith("{") || text.startsWith("[")) {
        try {
          return JSON.readTree(text);
        } catch (JacksonException notJson) {
          return result;
        }
      }
    }
    return result;
  }
}
