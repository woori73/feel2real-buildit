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
public record PhoneScreen(String app, String packageName, boolean keyboard, int width, int height, List<Node> nodes,
    boolean strictInput) {
  public PhoneScreen(String app, String packageName, boolean keyboard, int width, int height, List<Node> nodes) {
    this(app, packageName, keyboard, width, height, nodes, false);
  }
  static final int MAX_NODES = 150;
  static final int MAX_TEXT = 100;

  /**
   * 화면 요소 하나. label은 자기 글이 없으면 안쪽 글을 모은 것(그림 버튼 안의 「보내기」 등).
   * actionText는 이 요소 가운데를 눌렀을 때 실제로 눌리는 것의 글: 자기 글이 있으면 그 글, 없으면 안쪽 글 중 가운데 점을 덮지 않는
   * 다른 누르는 요소(줄 안의 「삭제」 단추 등)의 글을 뺀 것. 안전 검사는 이 글로 본다(2026-12-13 폴드6 네이버 지도 최근 검색 줄).
   */
  public record Node(int n, String type, String label, String hint, String resourceId, int left, int top, int right,
      int bottom, boolean clickable, boolean editable, boolean password, boolean scrollable, String actionText,
      boolean focusable, boolean focused) {
    public Node {
      if (actionText == null) actionText = label;
    }

    /** 번호만 빼고 모두 같은 요소인가(글·종류·자리·상태). */
    boolean sameSpot(Node other) {
      return other != null && new Node(other.n, type, label, hint, resourceId, left, top, right, bottom, clickable, editable,
          password, scrollable, actionText, focusable, focused).equals(other);
    }

    public Node(int n, String type, String label, String hint, String resourceId, int left, int top, int right, int bottom,
        boolean clickable, boolean editable, boolean password, boolean scrollable, String actionText) {
      this(n, type, label, hint, resourceId, left, top, right, bottom, clickable, editable, password, scrollable, actionText, false, false);
    }

    public Node(int n, String type, String label, String hint, String resourceId, int left, int top, int right, int bottom,
        boolean clickable, boolean editable, boolean password, boolean scrollable) {
      this(n, type, label, hint, resourceId, left, top, right, bottom, clickable, editable, password, scrollable, label);
    }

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

  /**
   * 승인한 요소가 아직 화면에 있는지 본다: 같은 자리·같은 글이면 그 요소. 자리가 바뀌었으면(대화상자가 움직임·카운트다운 등)
   * 같은 글(또는 글 없는 그림 단추면 같은 resourceId)의 누르는 요소 중 원래 자리에 가장 가까운 것. 없으면 null(누르지 않음).
   */
  Node find(Node target) {
    var exact = nodes.stream().filter(n -> n.sameBounds(target) && n.label().equals(target.label())).findFirst();
    if (exact.isPresent()) return exact.get();
    return nodes.stream().filter(n -> n.clickable() == target.clickable() && sameElement(n, target))
        .min(java.util.Comparator.comparingLong(n -> distance(n, target))).orElse(null);
  }

  private static boolean sameElement(Node a, Node b) {
    if (!b.label().isEmpty()) return a.label().equals(b.label()) && a.resourceId().equals(b.resourceId());
    return !b.resourceId().isEmpty() && a.label().isEmpty() && a.resourceId().equals(b.resourceId());
  }

  /** 누를 자리를 고르는 비율. 가운데가 첫 번째다. */
  private static final double[] SPOTS = {0.5, 0.25, 0.75, 0.1, 0.9};

  /**
   * 요소에서 실제로 누를 자리 {x, y}. 보통은 가운데이고, 가운데가 위에 겹친 다른 단추(아래 메뉴·동그란 추가 단추)에 가려졌으면
   * 가려지지 않은 자리를 찾는다. 전부 가려졌으면 null: 눌러도 위의 단추가 눌린다(2027-01-02 드라이브 폴더를 눌렀는데 「공유됨」이 열림).
   */
  int[] tapPoint(Node target) {
    if (spotFree(target, target.centerX(), target.centerY(), true)) return new int[] {target.centerX(), target.centerY()};
    for (double down : SPOTS)
      for (double across : SPOTS) {
        int x = target.left() + (int) ((target.right() - target.left()) * across);
        int y = target.top() + (int) ((target.bottom() - target.top()) * down);
        if (spotFree(target, x, y, false)) return new int[] {x, y};
      }
    return null;
  }

  /** 그 자리에 target보다 뒤에 그려진 다른 누르는 요소가 없는가. insideOk면 target 안에 든 단추는 가린 것으로 보지 않는다(묶음 줄). */
  private boolean spotFree(Node target, int x, int y, boolean insideOk) {
    return nodes.stream().noneMatch(n -> n.n() > target.n() && n.clickable()
        && x >= n.left() && x < n.right() && y >= n.top() && y < n.bottom()
        && !(insideOk && n.left() >= target.left() && n.right() <= target.right()
            && n.top() >= target.top() && n.bottom() <= target.bottom()));
  }

  private static long distance(Node a, Node b) {
    long dx = a.centerX() - b.centerX(), dy = a.centerY() - b.centerY();
    return dx * dx + dy * dy;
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
            && node.label().startsWith(next.label())
            && !STATE_WORD.matcher(node.label().substring(next.label().length())).find())
          continue; // 안쪽 글을 모은 묶음: 안쪽 줄이 따로 나온다(「선택됨」 같은 상태 글이 붙은 묶음은 남긴다)
        line = node.clickable() ? "[버튼] " + node.label() : node.label();
      }
      line = line.strip();
      if (!line.isEmpty() && (lines.isEmpty() || !lines.getLast().equals(line))) lines.add(line);
    }
    return List.copyOf(lines);
  }

  /** 묶음 글 뒤에 붙은 상태 글(홈 화면 여러 개 고르기: 「Copilot, 선택됨」). 실사용 2026-12-18: 체크만 바뀌어 「같은 화면 되풀이」로 멈춤. */
  static final Pattern STATE_WORD = Pattern.compile("선택|체크|checked|selected", Pattern.CASE_INSENSITIVE);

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
    boolean strictInput = phone.path("strictInput").asBoolean(false);
    // IME가 입력칸을 트리에서 잘라 내거나 목록 상한에 걸려도, 기기가 확인한 실제 앞 앱 입력 초점은 별도로 읽는다.
    if (strictInput && phone.path("focusedElement").isObject()) {
      var focused = new ArrayList<Node>();
      walk(phone.path("focusedElement"), focused, maxText);
      if (focused.size() == 1 && focused.getFirst().editable() && focused.getFirst().focused()) {
        var field = focused.getFirst();
        int match = -1;
        for (int i = 0; i < nodes.size(); i++) {
          var n = nodes.get(i);
          if (n.sameBounds(field) && n.type().equals(field.type()) && n.resourceId().equals(field.resourceId())) {
            match = i;
            break;
          }
        }
        if (match >= 0) nodes.set(match, field);
        else if (nodes.size() < MAX_NODES || evictNonInput(nodes)) nodes.add(field);
      }
    }
    renumber(nodes);
    int width = screen.path("width").asInt(0), height = screen.path("height").asInt(0);
    if (width <= 0 || height <= 0) {
      for (var node : nodes) {
        width = Math.max(width, node.right());
        height = Math.max(height, node.bottom());
      }
    }
    return new PhoneScreen(clip(phone.path("currentApp").asText(""), MAX_TEXT), phone.path("packageName").asText(""),
        phone.path("keyboardVisible").asBoolean(false), width, height, List.copyOf(nodes), strictInput);
  }

  /** 안쪽 글 조각 하나: box는 그 글을 품은 가장 가까운 누르는 요소(이 요소 아래 기준, 없으면 null). */
  private record Piece(String text, int[] box) {}

  /** walk 결과: 위로 올려 보낼 글(예전과 같음)과 글 조각들. */
  private record Walked(String text, List<Piece> pieces) {}

  private static String walk(JsonNode node, List<Node> out, int maxText) {
    return walked(node, out, maxText).text();
  }

  private static Walked walked(JsonNode node, List<Node> out, int maxText) {
    if (node == null || !node.isObject()) return new Walked("", List.of());
    int[] box = bounds(node);
    boolean visible = node.path("isVisibleToUser").asBoolean(true) && box[2] > box[0] && box[3] > box[1];
    String own = first(node.path("text").asText(""), node.path("contentDescription").asText(""));
    var childText = new StringBuilder();
    var pieces = new ArrayList<Piece>();
    int at = out.size();
    // 자식보다 먼저 자리를 잡아 화면 위→아래 순서와 번호를 맞춘다.
    boolean clickable = node.path("isClickable").asBoolean(false) || node.path("isLongClickable").asBoolean(false);
    boolean focusable = node.path("isFocusable").asBoolean(false);
    boolean focused = node.path("isFocused").asBoolean(false);
    // focusable 하나만으로는 버튼·목록도 입력칸이 되므로 금지. 실제 텍스트 변경 능력/편집 클래스가 있는 경우만.
    boolean editable = node.path("isEditable").asBoolean(false) || node.path("className").asText("").endsWith("EditText")
        || (focusable && node.path("supportsSetText").asBoolean(false));
    boolean scrollable = node.path("isScrollable").asBoolean(false);
    boolean password = node.path("isPassword").asBoolean(false);
    String hint = node.path("hint").asText("");
    for (JsonNode child : node.path("children")) {
      var sub = walked(child, out, maxText);
      String text = sub.text();
      if (!text.isEmpty() && childText.length() < maxText) childText.append(childText.isEmpty() ? "" : " ").append(text);
      if (pieces.size() < MAX_PIECES) pieces.addAll(sub.pieces());
    }
    String label = clip(own.isEmpty() ? childText.toString() : own, maxText);
    String action = own.isEmpty() ? clip(tapped(pieces, (box[0] + box[2]) / 2, (box[1] + box[3]) / 2), maxText) : label;
    boolean worth = !own.isEmpty() || !hint.isEmpty() || clickable || editable || scrollable;
    if (visible && worth && (out.size() < MAX_NODES || (editable && evictNonInput(out)))) {
      String type = node.path("className").asText("");
      type = type.substring(type.lastIndexOf('.') + 1);
      out.add(Math.min(at, out.size()), new Node(0, type, label, clip(hint, MAX_TEXT), node.path("resourceId").asText(""),
          box[0], box[1], box[2], box[3], clickable, editable, password, scrollable, action, focusable, focused));
    }
    // 위로 올릴 조각: 자기 글이 있으면 그것 하나(예전 글 모으기와 같음). 누르는 요소면 아직 주인 없는 조각의 주인이 된다.
    List<Piece> up = own.isEmpty() ? pieces : List.of(new Piece(own, null));
    if (clickable) up = up.stream().map(p -> p.box() == null ? new Piece(p.text(), box) : p).toList();
    return new Walked(own.isEmpty() ? childText.toString() : own, up);
  }

  /** 한 요소가 위로 올려 보내는 글 조각 수 상한(아주 큰 목록에서 일이 커지지 않게). */
  static final int MAX_PIECES = 200;

  /** (x, y)를 눌렀을 때 눌리는 쪽의 안쪽 글: 그 점을 덮지 않는 다른 누르는 요소 안의 글은 뺀다. */
  private static String tapped(List<Piece> pieces, int x, int y) {
    var text = new StringBuilder();
    for (var piece : pieces) {
      var b = piece.box();
      if (b != null && !(x >= b[0] && x < b[2] && y >= b[1] && y < b[3])) continue;
      text.append(text.isEmpty() ? "" : " ").append(piece.text());
    }
    return text.toString();
  }

  private static boolean evictNonInput(List<Node> out) {
    for (int i = out.size() - 1; i >= 0; i--) {
      if (!out.get(i).editable()) { out.remove(i); return true; }
    }
    return false;
  }

  private static void renumber(List<Node> out) {
    for (int i = 0; i < out.size(); i++) {
      var n = out.get(i);
      if (n.n() != i + 1)
        out.set(i, new Node(i + 1, n.type(), n.label(), n.hint(), n.resourceId(), n.left(), n.top(), n.right(), n.bottom(),
            n.clickable(), n.editable(), n.password(), n.scrollable(), n.actionText(), n.focusable(), n.focused()));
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
