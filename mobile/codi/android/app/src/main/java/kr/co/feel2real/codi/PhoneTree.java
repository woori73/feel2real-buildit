package kr.co.feel2real.codi;

import android.graphics.Rect;
import android.text.InputType;
import android.view.accessibility.AccessibilityNodeInfo;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/**
 * Only nodes from the foreground scenario package. Never serialize a protected or incomplete tree.
 */
final class PhoneTree {
  static final class Item {
    final AccessibilityNodeInfo node;
    final String label, id;
    final boolean password;

    Item(AccessibilityNodeInfo node) {
      this.node = node;
      id = Objects.toString(node.getViewIdResourceName(), "");
      int input = node.getInputType(),
          kind = input & InputType.TYPE_MASK_CLASS,
          variation = input & InputType.TYPE_MASK_VARIATION;
      password =
          node.isPassword()
              || kind == InputType.TYPE_CLASS_TEXT
                  && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                      || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                      || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
              || kind == InputType.TYPE_CLASS_NUMBER
                  && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
      label =
          password
              ? ""
              : (Objects.toString(node.getText(), "")
                      + " "
                      + Objects.toString(node.getContentDescription(), "")
                      + " "
                      + (android.os.Build.VERSION.SDK_INT >= 26
                          ? Objects.toString(node.getHintText(), "")
                          : ""))
                  .trim();
    }

    boolean chatEditor() {
      String field = id.toLowerCase(Locale.ROOT);
      return node.isEditable()
          && !search()
          && (field.contains("message")
              || field.contains("chat")
              || field.endsWith("/write")
              || label.contains("메시지"));
    }

    boolean search() {
      return id.toLowerCase(Locale.ROOT).contains("search") || label.contains("검색");
    }
  }

  final List<Item> items = new ArrayList<>();
  final PhoneScenario scenario;
  final PhoneTask task;
  final int window;
  boolean protectedScreen, room, composed;
  /** 방 제목 옆에 보이는 참여 인원(단체방만 표시). 못 읽으면 0. */
  int members;
  /** 방 제목 옆에 본인 방 표시가 보이는가(「나와의 채팅」). */
  boolean self;

  /** 제목 노드와 같은 줄(부모의 자식들)의 글과 설명. */
  private static List<String> besideTitle(AccessibilityNodeInfo node) {
    var out = new ArrayList<String>();
    var parent = node.getParent();
    if (parent == null) return out;
    for (int c = 0; c < parent.getChildCount(); c++) {
      var child = parent.getChild(c);
      if (child == null) continue;
      out.add(Objects.toString(child.getText(), ""));
      out.add(Objects.toString(child.getContentDescription(), ""));
    }
    return out;
  }
  String fingerprint;
  /** 채팅 입력칸에 지금 들어 있는 문장 전체. 승인 대상에 묶인다. */
  String draft = "";

  PhoneTree(PhoneScenario scenario, PhoneTask task, AccessibilityNodeInfo root) throws Exception {
    this.scenario = scenario;
    this.task = task;
    window = root.getWindowId();
    var digest = MessageDigest.getInstance("SHA-256");
    var queue = new ArrayDeque<AccessibilityNodeInfo>();
    queue.add(root);
    while (!queue.isEmpty()) {
      if (items.size() >= 600) {
        protectedScreen = true;
        break;
      }
      var node = queue.remove();
      if (!scenario.pkg.contentEquals(Objects.toString(node.getPackageName(), ""))) {
        protectedScreen = true;
        break;
      }
      var item = new Item(node);
      if (item.password || PhoneGuard.sensitive(item.label + " " + item.id)) {
        protectedScreen = true;
        break;
      }
      if (node.isVisibleToUser()) {
        boolean titleNode = item.id.toLowerCase(Locale.ROOT).matches(".*(title|toolbar|header).*");
        // 제목 옆 글·설명: 단체방은 참여 인원 숫자, 「나와의 채팅」은 본인 방 표시가 보인다(이름 규칙을 쓰지 않음).
        List<String> beside = titleNode ? besideTitle(node) : List.of();
        boolean title = titleNode && task.titleMatches(item.label, beside);
        room |= title;
        if (title) {
          members = Math.max(members, PhoneTask.memberCount(beside));
          self |= PhoneTask.selfChat(beside);
        }
        if (item.chatEditor()) draft = Objects.toString(node.getText(), "");
        composed |=
            node.isEditable()
                && !task.message.isEmpty()
                && task.message.contentEquals(Objects.toString(node.getText(), ""));
      }
      Rect box = new Rect();
      node.getBoundsInScreen(box);
      digest.update(
          (items.size()
                  + "\u0000"
                  + item.id
                  + "\u0000"
                  + item.label
                  + "\u0000"
                  + box
                  + "\u0000"
                  + node.isClickable()
                  + "\u0000"
                  + node.isEnabled()
                  + "\n")
              .getBytes(StandardCharsets.UTF_8));
      items.add(item);
      for (int n = 0; n < node.getChildCount(); n++) {
        var child = node.getChild(n);
        if (child != null) queue.add(child);
      }
    }
    fingerprint =
        scenario.pkg
            + "/"
            + window
            + "/"
            + android.util.Base64.encodeToString(digest.digest(), android.util.Base64.NO_WRAP);
  }

  // Some apps put text on a leaf and the click action on its immediate row.
  boolean tapMatch(Item item) {
    if (item.node.isClickable()) return item.node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    AccessibilityNodeInfo row = item.node.getParent();
    if (row == null
        || row.getWindowId() != window
        || !scenario.pkg.contentEquals(Objects.toString(row.getPackageName(), ""))
        || !row.isVisibleToUser()
        || !row.isEnabled()
        || !row.isClickable()) return false;
    Item parent = new Item(row);
    if (parent.password
        || PhoneGuard.sensitive(parent.label + " " + parent.id)
        || PhoneGuard.finalAction(parent.label + " " + parent.id)) return false;
    return row.performAction(AccessibilityNodeInfo.ACTION_CLICK);
  }

  boolean privateNumbers() {
    for (Item i : items) if (!i.label.equals(PhoneGuard.redact(i.label))) return true;
    return false;
  }

  String robotLabel(Item item) {
    for (CharSequence value :
        new CharSequence[] {item.node.getText(), item.node.getContentDescription()}) {
      if (value == null) continue;
      String label = value.toString().trim();
      if (RobotCommand.deviceLabel(label)) return label;
      for (RobotCommand command : RobotCommand.values())
        if (command.controls.contains(label) || command.statuses.contains(label)) return label;
    }
    return "";
  }

  List<Item> visibleRobots() {
    List<Item> devices = new ArrayList<>();
    for (var item : items)
      if (item.node.isVisibleToUser() && RobotCommand.deviceLabel(robotLabel(item)))
        devices.add(item);
    return devices;
  }

  boolean robotDetail() {
    var devices = visibleRobots();
    if (devices.size() != 1) return false;
    AccessibilityNodeInfo header = devices.get(0).node;
    // ThinQ may render a text child inside the named toolbar.
    for (int level = 0; level < 3 && header != null; level++, header = header.getParent()) {
      String id = Objects.toString(header.getViewIdResourceName(), "").toLowerCase(Locale.ROOT);
      if ((android.os.Build.VERSION.SDK_INT >= 28 && header.isHeading())
          || id.matches(".*(toolbar|header|action_bar).*")
          || id.matches(".*(device|product|screen|page)[_]?title.*")) return true;
    }
    return false;
  }

  boolean reports(RobotCommand command) {
    return robotDetail()
        && items.stream()
            .anyMatch(
                item ->
                    item.node.isVisibleToUser()
                        && !item.node.isClickable()
                        && command.statuses.contains(robotLabel(item)));
  }

  String safeLabel(Item i) {
    if (scenario == PhoneScenario.ROBOT) return robotLabel(i);
    if (scenario != PhoneScenario.CHAT)
      return PhoneGuard.redact(i.label.length() > 160 ? i.label.substring(0, 160) : i.label);
    if (task.roomLabel(i.label)) return task.target;
    if (i.search()) return "검색";
    if (sendButton(i)) return "전송";
    if (i.chatEditor() && room) return composed ? "승인할 문장 입력됨" : "메시지 입력";
    return "";
  }

  /** 비서실장 시연: 외부 비서 앱 화면에서 입력칸·보내기·작업 중 표시·답 글만 추린다. 전체 트리는 기기 밖으로 나가지 않는다. */
  Item delegateEditor, delegateSend;

  Delegation.View delegationView() {
    int editorTop = -1;
    var texts = new ArrayList<Object[]>();
    var labels = new ArrayList<String>();
    boolean progress = false;
    for (Item i : items) {
      var n = i.node;
      if (!n.isVisibleToUser()) continue;
      Rect box = new Rect();
      n.getBoundsInScreen(box);
      if (n.isEditable() && !i.password && !i.search()) {
        if (box.top >= editorTop) {
          editorTop = box.top;
          delegateEditor = i;
        }
        continue;
      }
      if (n.isEnabled() && ChiefOfStaff.sendControl(i.label, i.id)) delegateSend = i;
      String cls = Objects.toString(n.getClassName(), "");
      if (cls.endsWith("ProgressBar")) progress = true;
      if (!i.label.isEmpty()) labels.add(i.label);
      String text = Objects.toString(n.getText(), "").trim();
      if (!text.isEmpty()) texts.add(new Object[] {box.top, box.left, text});
    }
    texts.sort(
        Comparator.<Object[]>comparingInt(t -> (Integer) t[0]).thenComparingInt(t -> (Integer) t[1]));
    var ordered = new ArrayList<String>();
    for (Object[] t : texts) ordered.add((String) t[2]);
    String editorText = "";
    if (delegateEditor != null) {
      var n = delegateEditor.node;
      boolean hint = android.os.Build.VERSION.SDK_INT >= 26 && n.isShowingHintText();
      editorText = hint ? "" : Objects.toString(n.getText(), "");
    }
    return new Delegation.View(
        scenario.pkg,
        protectedScreen,
        delegateEditor != null,
        editorText,
        delegateSend != null,
        progress || ChiefOfStaff.busy(labels),
        ChiefOfStaff.answerAfter(ordered, task.message));
  }

  static boolean sendButton(Item i) {
    return SendApproval.sendButton(i.label, i.id);
  }

  boolean inComposer() {
    return room && items.stream().anyMatch(i -> i.node.isVisibleToUser() && sendButton(i));
  }

  JSONArray observation() throws JSONException {
    JSONArray rows = new JSONArray();
    for (int ix = 0; ix < items.size(); ix++) {
      Item i = items.get(ix);
      if (!i.node.isVisibleToUser() || !i.node.isEnabled()) continue;
      String label = safeLabel(i);
      if (label.isBlank() && !i.node.isScrollable()) continue;
      rows.put(
          new JSONObject()
              .put("node", ix)
              .put("label", label)
              .put("editable", i.node.isEditable())
              .put("clickable", i.node.isClickable())
              .put("scrollable", i.node.isScrollable()));
      if (rows.length() >= 80) break;
    }
    return rows;
  }
}
