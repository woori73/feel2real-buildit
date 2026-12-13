package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 「비서들에게 묻기」 비서 앱별 지시 넣는 길({@code classpath:codi/ask-dispatch.json}). 코드를 바꾸지 않고 파일만 고쳐 조정한다.
 * SHARE_INTENT: 코디 앱이 그 앱의 공유 화면(ACTION_SEND text/plain)으로 입력칸을 채워 열고, 코디 도우미는 보내기만 누른다(빠른 길).
 * UI_TYPE: 코디 도우미가 앱을 열어 입력칸을 찾아 글을 넣는다(느린 길, 공유가 실패하면 자동으로 이 길).
 * 표에 없는 비서는 UI_TYPE. sendHints는 보내기 단추 글 후보(지금은 기록용 — 휴대폰 조작 쪽이 읽게 되면 그대로 쓴다).
 */
@Component
public class AskDispatchTable {
  static final String RESOURCE = "codi/ask-dispatch.json";

  public enum Method { SHARE_INTENT, UI_TYPE }

  public record Route(String id, Method method, List<String> sendHints, boolean verified, String note) {}

  record Raw(String id, String method, List<String> sendHints, Boolean verified, String note) {}

  record FileShape(String note, List<Raw> assistants) {}

  private final Map<String, Route> routes;

  public AskDispatchTable() {
    this(load());
  }

  AskDispatchTable(FileShape file) {
    this.routes = validate(file);
  }

  public Route route(String assistantId) {
    String id = assistantId == null ? "" : assistantId.strip().toLowerCase(Locale.ROOT);
    return routes.getOrDefault(id, new Route(id, Method.UI_TYPE, List.of(), false, "표에 없는 비서"));
  }

  static Map<String, Route> validate(FileShape file) {
    if (file == null || file.assistants() == null) throw new IllegalStateException("묻기 표 오류: assistants가 필요합니다.");
    var out = new HashMap<String, Route>();
    for (var raw : file.assistants()) {
      if (raw == null || raw.id() == null || raw.id().isBlank()) throw new IllegalStateException("묻기 표 오류: id가 필요합니다.");
      Method method;
      try {
        method = Method.valueOf(raw.method() == null ? "" : raw.method().strip().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException e) {
        throw new IllegalStateException("묻기 표 오류: " + raw.id() + ".method는 SHARE_INTENT·UI_TYPE입니다.");
      }
      String id = raw.id().strip().toLowerCase(Locale.ROOT);
      if (out.put(id, new Route(id, method, raw.sendHints() == null ? List.of() : List.copyOf(raw.sendHints()),
          Boolean.TRUE.equals(raw.verified()), raw.note() == null ? "" : raw.note().strip())) != null)
        throw new IllegalStateException("묻기 표 오류: 같은 id가 두 번 있습니다: " + id);
    }
    return Map.copyOf(out);
  }

  private static FileShape load() {
    try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
      return JsonMapper.builder().build().readValue(in, FileShape.class);
    } catch (IOException e) {
      throw new IllegalStateException("묻기 표(" + RESOURCE + ")를 읽지 못했습니다.", e);
    }
  }
}
