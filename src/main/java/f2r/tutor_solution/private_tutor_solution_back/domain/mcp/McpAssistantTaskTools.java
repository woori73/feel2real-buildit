package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantTaskBoard;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** 비서방 맡긴 일 도구: 맡기기(assign)·상태(status). 원장 계정의 방·일에만 미친다. */
@Component
@RequiredArgsConstructor
public class McpAssistantTaskTools {
  public static final String ASSIGN = "assistant_task_assign";
  public static final String STATUS = "assistant_task_status";
  public static final Set<String> TOOLS = Set.of(ASSIGN, STATUS);

  private final AssistantTaskBoard board;

  /** 맡기기는 비서방 쓰기 동의 또는 코디 연결(coord:draft), 상태는 둘 중 하나의 동의. */
  public static boolean allowed(Set<String> scopes, String role, String tool, boolean codi) {
    if (!Set.of("TUTOR", "ADMIN").contains(role) || !TOOLS.contains(tool)) return false;
    return scopes.contains(McpOAuth.ASSISTANT_ROOM_WRITE)
        || (codi || STATUS.equals(tool)) && scopes.contains(McpOAuth.COORD_DRAFT);
  }

  static boolean exposed(McpOAuth oauth, String tool) {
    return oauth.scopeAllowed(McpOAuth.ASSISTANT_ROOM_WRITE) || oauth.scopeAllowed(McpOAuth.COORD_DRAFT);
  }

  Object call(AuthenticatedPrincipal owner, String name, JsonNode a) {
    if (ASSIGN.equals(name)) {
      var done = board.assign(owner, a.hasNonNull("roomId") ? a.get("roomId").asLong() : null, text(a, "assignee"),
          text(a, "instruction"), text(a, "expectedOutput"),
          a.hasNonNull("dueMinutes") ? a.get("dueMinutes").asInt() : null, text(a, "requestId"));
      var out = new LinkedHashMap<String, Object>();
      out.put("task", done.task());
      out.put("woken", done.woken());
      out.put("handoffMessage", done.handoffMessage());
      if (!done.woken()) out.put("next", "phone_action DELEGATE로 handoffMessage를 그 비서 앱에 넘길 수 있습니다.");
      return out;
    }
    if (a != null && a.hasNonNull("taskId")) return Map.of("task", board.status(owner, a.get("taskId").asLong()));
    return Map.of("tasks", board.list(owner));
  }

  private static String text(JsonNode a, String key) {
    return a == null || !a.hasNonNull(key) ? null : a.get(key).asText();
  }
}
