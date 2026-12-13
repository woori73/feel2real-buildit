package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/**
 * Portal {@code state} 결과(접근성 트리 + 휴대폰 상태)를 번호 붙은 요소 목록으로 편다.
 *
 * <p>모델에는 요소 번호·종류·글·누를 수 있는지만 간다. 비밀번호 칸의 글은 넣지 않는다.
 */
public record PhoneScreen(String app, String packageName, boolean keyboard, int width, int height, List<Node> nodes) {
  static final int MAX_NODES = 150;
  static final int MAX_TEXT = 100;

  /** 화면 요소 하나. label은 자기 글이 없으면 안쪽 글을 모은 것(그림 버튼 안의 「보내기」 등). */
  public record Node(int n, String type, String label, String hint, String resourceId, int left, int top, int right,
      int bottom, boolean clickable, boolean editable, boolean password, boolean scrollable) {
    public int centerX() {
      return (left + right) / 2;
    }

    public int centerY() {
      return (top + bottom) / 2;
    }

    boolean sameBounds(Node other) {
      return left == other.left && top == other.top && right == other.right && bottom == other.bottom;
    }
  }

  public Node node(int n) {
    return n >= 1 && n <= nodes.size() ? nodes.get(n - 1) : null;
  }

  /** 승인 뒤 같은 화면인지 본다: 같은 자리·같은 글의 요소가 아직 있으면 그 요소. */
  Node find(Node target) {
    return nodes.stream().filter(n -> n.sameBounds(target) && n.label().equals(target.label())).findFirst().orElse(null);
  }

  /** 화면 사진에서 가릴 칸(비밀번호 칸). */
  List<int[]> passwordRects() {
    return nodes.stream().filter(PhoneSafety::passwordField)
        .map(n -> new int[] {n.left(), n.top(), n.right(), n.bottom()}).toList();
  }

  /** 모델에게 줄 관찰 자료. */
  Map<String, Object> observation() {
    var list = new ArrayList<Map<String, Object>>();
    for (var node : nodes) {
      var item = new LinkedHashMap<String, Object>();
      item.put("n", node.n());
      item.put("type", node.type());
      if (!node.label().isEmpty()) item.put("text", PhoneSafety.passwordField(node) ? "(비밀번호 칸)" : node.label());
      if (!node.hint().isEmpty()) item.put("hint", node.hint());
      if (node.clickable()) item.put("click", true);
      if (node.editable()) item.put("edit", true);
      if (node.scrollable()) item.put("scroll", true);
      list.add(item);
    }
    var body = new LinkedHashMap<String, Object>();
    body.put("app", app);
    body.put("keyboard", keyboard);
    body.put("nodes", list);
    return body;
  }

  /** 화면 읽기에서 요소 글 하나를 남기는 길이(말풍선·본문이 잘리지 않게). */
  static final int READ_TEXT = 1000;
  /** 화면 제목을 찾는 위쪽 비율(앱 윗줄·방 이름). */
  static final double TITLE_AREA = 0.2;

  /** 화면 제목: 위쪽 20% 안의 첫 글(누르는 단추·입력칸 아님). 없으면 빈 글. */
  public String title() {
    int limit = height > 0 ? (int) (height * TITLE_AREA) : Integer.MAX_VALUE;
    return nodes.stream()
        .filter(n -> n.top() <= limit && !n.clickable() && !n.editable() && !n.password() && !n.label().isEmpty())
        .map(Node::label).findFirst().orElse("");
  }

  /**
   * 사람이 읽는 화면 글(위→아래 한 줄씩). 단추는 「[버튼] 글」, 입력칸은 「[입력칸] 글 또는 (안내 글)」, 비밀번호 칸은 「(비밀번호 칸)」만.
   * 안쪽 글을 모아 만든 묶음(다음 줄들이 그대로 되풀이되는 줄)과 바로 앞과 같은 줄은 뺀다.
   */
  public List<String> readable() {
    var lines = new ArrayList<String>();
    for (int i = 0; i < nodes.size(); i++) {
      var node = nodes.get(i);
      String line;
      if (PhoneSafety.passwordField(node)) line = "[입력칸] (비밀번호 칸)";
      else if (node.editable()) {
        String shown = !node.label().isEmpty() ? node.label() : node.hint().isEmpty() ? "" : "(" + node.hint() + ")";
        line = "[입력칸] " + shown;
      } else {
        if (node.label().isEmpty()) continue;
        var next = i + 1 < nodes.size() ? nodes.get(i + 1) : null;
        if (next != null && !next.label().isEmpty() && node.label().length() > next.label().length()
            && node.label().startsWith(next.label()))
          continue; // 안쪽 글을 모은 묶음: 안쪽 줄이 따로 나온다
        line = node.clickable() ? "[버튼] " + node.label() : node.label();
      }
      line = line.strip();
      if (!line.isEmpty() && (lines.isEmpty() || !lines.getLast().equals(line))) lines.add(line);
    }
    return List.copyOf(lines);
  }

  private static final Pattern BOUNDS = Pattern.compile("\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s*,\\s*(-?\\d+)\\s*");

  /** state 결과를 읽는다. 전체 트리(boundsInScreen 객체)와 짧은 트리("l, t, r, b" 글) 둘 다 받는다. */
  static PhoneScreen parse(JsonNode state) {
    return parse(state, MAX_TEXT);
  }

  /** 요소 글을 maxText 자까지 남기고 읽는다(화면 읽기 도구는 긴 글·말풍선을 자르지 않게 더 길게 본다). */
  static PhoneScreen parse(JsonNode state, int maxText) {
    JsonNode phone = state.path("phone_state");
    JsonNode screen = state.path("device_context").path("screen_bounds");
    var nodes = new ArrayList<Node>();
    JsonNode tree = state.path("a11y_tree");
    if (tree.isArray()) tree.forEach(root -> walk(root, nodes, maxText));
    else if (tree.isObject()) walk(tree, nodes, maxText);
    renumber(nodes);
    int width = screen.path("width").asInt(0), height = screen.path("height").asInt(0);
    if (width <= 0 || height <= 0) {
      for (var node : nodes) {
        width = Math.max(width, node.right());
        height = Math.max(height, node.bottom());
      }
    }
    return new PhoneScreen(clip(phone.path("currentApp").asText(""), MAX_TEXT), phone.path("packageName").asText(""),
        phone.path("keyboardVisible").asBoolean(false), width, height, List.copyOf(nodes));
  }

  private static String walk(JsonNode node, List<Node> out, int maxText) {
    if (node == null || !node.isObject()) return "";
    int[] box = bounds(node);
    boolean visible = node.path("isVisibleToUser").asBoolean(true) && box[2] > box[0] && box[3] > box[1];
    String own = first(node.path("text").asText(""), node.path("contentDescription").asText(""));
    var childText = new StringBuilder();
    int at = out.size();
    // 자식보다 먼저 자리를 잡아 화면 위→아래 순서와 번호를 맞춘다.
    boolean clickable = node.path("isClickable").asBoolean(false) || node.path("isLongClickable").asBoolean(false);
    boolean editable = node.path("isEditable").asBoolean(false) || node.path("className").asText("").endsWith("EditText");
    boolean scrollable = node.path("isScrollable").asBoolean(false);
    boolean password = node.path("isPassword").asBoolean(false);
    String hint = node.path("hint").asText("");
    for (JsonNode child : node.path("children")) {
      String text = walk(child, out, maxText);
      if (!text.isEmpty() && childText.length() < maxText) childText.append(childText.isEmpty() ? "" : " ").append(text);
    }
    String label = clip(own.isEmpty() ? childText.toString() : own, maxText);
    boolean worth = !own.isEmpty() || !hint.isEmpty() || clickable || editable || scrollable;
    if (visible && worth && out.size() < MAX_NODES) {
      String type = node.path("className").asText("");
      type = type.substring(type.lastIndexOf('.') + 1);
      out.add(at, new Node(0, type, label, clip(hint, MAX_TEXT), node.path("resourceId").asText(""), box[0], box[1], box[2], box[3],
          clickable, editable, password, scrollable));
    }
    return own.isEmpty() ? childText.toString() : own;
  }

  private static void renumber(List<Node> out) {
    for (int i = 0; i < out.size(); i++) {
      var n = out.get(i);
      if (n.n() != i + 1)
        out.set(i, new Node(i + 1, n.type(), n.label(), n.hint(), n.resourceId(), n.left(), n.top(), n.right(), n.bottom(),
            n.clickable(), n.editable(), n.password(), n.scrollable()));
    }
  }

  private static int[] bounds(JsonNode node) {
    JsonNode box = node.get("boundsInScreen");
    if (box != null && box.isObject())
      return new int[] {box.path("left").asInt(), box.path("top").asInt(), box.path("right").asInt(), box.path("bottom").asInt()};
    var match = BOUNDS.matcher(node.path("bounds").asText(""));
    if (match.matches())
      return new int[] {Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)),
          Integer.parseInt(match.group(3)), Integer.parseInt(match.group(4))};
    return new int[] {0, 0, 0, 0};
  }

  private static String first(String a, String b) {
    return a.isBlank() ? b.strip() : a.strip();
  }

  private static String clip(String text, int max) {
    String flat = text.replaceAll("\\s+", " ").strip();
    return flat.length() > max ? flat.substring(0, max) : flat;
  }
}
