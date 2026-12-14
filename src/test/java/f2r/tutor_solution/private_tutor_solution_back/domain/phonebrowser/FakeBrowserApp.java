package f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PortalLink;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 시험용 코디 앱 브라우저: 받은 명령을 기록하고 정해 둔 페이지를 바로(같은 스레드에서) 답한다. */
final class FakeBrowserApp implements PortalLink {
  static final JsonMapper JSON = JsonMapper.builder().build();
  final List<JsonNode> sent = new ArrayList<>();
  final Map<String, String> errors = new LinkedHashMap<>();
  Object page = page("https://example.com/", "예시", "본문",
      List.of(element("e1", "link", "다음 페이지", "", ""), element("e2", "button", "결제하기", "button", ""),
          element("e3", "textbox", "검색어", "text", "수학"), element("e4", "textbox", "비밀번호", "password", "secret"),
          element("e5", "button", "확인", "submit", "")));
  Object screenshot = Map.of("image", java.util.Base64.getEncoder().encodeToString(new byte[] {1, 2, 3}));
  boolean closed;
  private BrowserLinks links;
  private long user;

  FakeBrowserApp attach(BrowserLinks links, long user) {
    this.links = links;
    this.user = user;
    links.open(user, this);
    return this;
  }

  static Map<String, Object> page(String url, String title, String text, List<Map<String, Object>> elements) {
    return Map.of("url", url, "title", title, "loading", false, "text", text, "elements", elements);
  }

  static Map<String, Object> element(String ref, String role, String name, String type, String value) {
    return Map.of("ref", ref, "role", role, "name", name, "type", type, "value", value);
  }

  List<String> methods() {
    return sent.stream().map(n -> n.path("method").asText()).toList();
  }

  @Override
  public void send(String text) {
    JsonNode command = JSON.readTree(text);
    sent.add(command);
    String method = command.path("method").asText();
    var reply = new LinkedHashMap<String, Object>();
    reply.put("id", command.path("id").asText());
    if (errors.containsKey(method)) {
      reply.put("status", "error");
      reply.put("error", errors.get(method));
    } else {
      reply.put("status", "success");
      reply.put("result", "screenshot".equals(method) ? screenshot : page);
    }
    links.message(user, this, JSON.writeValueAsString(reply));
  }

  @Override
  public void ping() {}

  @Override
  public void close(int code, String reason) {
    closed = true;
  }
}
