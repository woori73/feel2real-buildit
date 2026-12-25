package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import tools.jackson.databind.JsonNode;

/** 시험용 가짜 저장소와 가짜 Portal(휴대폰). 가짜 Portal은 받은 명령에 문서 모양 그대로 답한다. */
final class PhonePortalFakes {
  private PhonePortalFakes() {}

  static final class MemoryStore implements PhonePortalStore {
    final Map<Long, Device> devices = new HashMap<>();
    final List<String> events = new ArrayList<>();
    final Map<String, Object[]> screens = new HashMap<>();
    boolean global = true;

    @Override public Optional<Device> device(long userId) { return Optional.ofNullable(devices.get(userId)); }

    @Override public Optional<Device> deviceByTokenHash(String tokenHash) {
      return devices.values().stream().filter(d -> tokenHash.equals(d.tokenHash())).findFirst();
    }

    @Override public void saveToken(long userId, String tokenHash, String tokenHint, Instant now) {
      devices.put(userId, new Device(userId, tokenHash, tokenHint, true, null, null));
    }

    @Override public void revoke(long userId, Instant now) {
      var d = devices.get(userId);
      if (d != null) devices.put(userId, new Device(userId, null, null, d.enabled(), now, d.lastSeen()));
    }

    @Override public void setEnabled(long userId, boolean enabled) {
      var d = devices.get(userId);
      if (d != null) devices.put(userId, new Device(userId, d.tokenHash(), d.tokenHint(), enabled, d.revokedAt(), d.lastSeen()));
    }

    @Override public void touch(long userId, Instant now) {
      var d = devices.get(userId);
      if (d != null) devices.put(userId, new Device(userId, d.tokenHash(), d.tokenHint(), d.enabled(), d.revokedAt(), now));
    }

    @Override public boolean globalEnabled() { return global; }

    @Override public void setGlobal(boolean enabled, long adminId, Instant now) { global = enabled; }

    @Override public void logEvent(long userId, String runId, int step, String action, String outcome, Instant now) {
      events.add(userId + ":" + action + ":" + outcome);
      eventTimes.add(java.util.Map.entry(userId + ":" + action, now));
    }

    final List<java.util.Map.Entry<String, Instant>> eventTimes = new ArrayList<>();

    @Override public int eventsSince(long userId, String action, Instant since) {
      return (int) eventTimes.stream().filter(e -> e.getKey().equals(userId + ":" + action) && !e.getValue().isBefore(since)).count();
    }

    final List<Object[]> aiSends = new ArrayList<>();
    boolean failAiSend;

    @Override public void recordAiChannelSend(long userId, String runId, String appPackage, String channelName,
        String textSha256, int textLength, String question, Instant now) {
      if (failAiSend) throw new IllegalStateException("db down");
      aiSends.add(new Object[] {userId, appPackage, channelName, textSha256, textLength, question});
    }

    @Override public void saveScreen(String id, long userId, String runId, byte[] jpeg, Instant now, Instant expiresAt) {
      screens.put(id, new Object[] {userId, jpeg, expiresAt});
    }

    @Override public Optional<byte[]> screen(String id, long userId, Instant now) {
      var row = screens.get(id);
      if (row == null || (long) row[0] != userId || !((Instant) row[2]).isAfter(now)) return Optional.empty();
      return Optional.of((byte[]) row[1]);
    }

    @Override public int purgeScreens(Instant now) {
      int before = screens.size();
      screens.values().removeIf(row -> !((Instant) row[2]).isAfter(now));
      return before - screens.size();
    }
  }

  /** 가짜 휴대폰: 보낸 글을 기록하고, 등록된 답 만들기로 바로 답한다. */
  static final class FakePortal implements PortalLink {
    final List<JsonNode> sent = new ArrayList<>();
    final Map<String, Function<JsonNode, String>> answers = new HashMap<>();
    PhonePortalConnections connections;
    long userId;
    boolean closed;
    int closeCode;

    FakePortal attach(PhonePortalConnections connections, long userId) {
      this.connections = connections;
      this.userId = userId;
      return this;
    }

    /** method에 대한 result JSON 글(또는 null이면 답하지 않음). */
    FakePortal answer(String method, Function<JsonNode, String> result) {
      answers.put(method, result);
      return this;
    }

    List<String> methods() {
      return sent.stream().map(n -> n.path("method").asText()).toList();
    }

    @Override public void send(String text) throws IOException {
      if (closed) throw new IOException("closed");
      JsonNode request = PortalProtocol.JSON.readTree(text);
      sent.add(request);
      var answer = answers.get(request.path("method").asText());
      if (answer == null) answer = params -> "\"ok\"";
      String result = answer.apply(request.path("params"));
      if (result == null) return;
      String id = request.path("id").asText();
      String reply = result.startsWith("!")
          ? "{\"id\":\"" + id + "\",\"status\":\"error\",\"error\":" + PortalProtocol.JSON.writeValueAsString(result.substring(1)) + "}"
          : "{\"id\":\"" + id + "\",\"status\":\"success\",\"result\":" + result + "}";
      connections.message(userId, this, reply);
    }

    @Override public void ping() {}

    @Override public void close(int code, String reason) {
      closed = true;
      closeCode = code;
    }
  }

  /** Portal 전체 트리 state 결과 모양(문서·소스의 키 그대로)으로 화면을 만든다. */
  static String state(String app, String... nodes) {
    return """
        {"a11y_tree":{"className":"android.widget.FrameLayout","text":"","contentDescription":"","hint":"","resourceId":"",
          "boundsInScreen":{"left":0,"top":0,"right":1080,"bottom":2400},"isClickable":false,"isEditable":false,
          "isPassword":false,"isScrollable":false,"isVisibleToUser":true,"children":[%s]},
         "phone_state":{"currentApp":"%s","packageName":"com.example","activityName":"","keyboardVisible":false,"isEditable":false,
          "focusedElement":{"text":null,"className":null,"resourceId":""}},
         "device_context":{"screen_bounds":{"width":1080,"height":2400}}}
        """.formatted(String.join(",", nodes), app);
  }

  /** 앞에 뜬 앱 패키지까지 정한 화면(Play 스토어·비서 앱·설정 화면 구분). */
  static String stateIn(String packageName, String app, String... nodes) {
    return state(app, nodes).replace("\"packageName\":\"com.example\"", "\"packageName\":\"" + packageName + "\"");
  }

  static String text(String text, int top) {
    return node("android.widget.TextView", text, "", "", top, false, false, false);
  }

  static String button(String text, int top) {
    return node("android.widget.Button", text, "", "", top, true, false, false);
  }

  static String field(String hint, String resourceId, int top, boolean password) {
    return node("android.widget.EditText", "", hint, resourceId, top, true, true, password);
  }

  static String node(String type, String text, String hint, String resourceId, int top, boolean click, boolean edit, boolean password) {
    return """
        {"className":"%s","text":"%s","contentDescription":"","hint":"%s","resourceId":"%s",
         "boundsInScreen":{"left":100,"top":%d,"right":500,"bottom":%d},"isClickable":%s,"isEditable":%s,"isPassword":%s,
         "isScrollable":false,"isVisibleToUser":true,"children":[]}
        """.formatted(type, text, hint, resourceId, top, top + 100, click, edit, password);
  }

  /** 1x1 PNG(base64) — 화면 사진 답. */
  static final String PNG =
      "\"iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==\"";
}
