package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkCancel;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 서버 작업 맡기기(f2r_task_request)·현황(f2r_task_list)·맡긴 일 취소(f2r_task_cancel). 현황의 open은 코디 「맡긴 일」 카드와 같은
 * 끝나지 않은 제작·인강·서버 작업이다. 작업용 연결(f2rj)은 쓸 수 없다.
 */
@Component
@RequiredArgsConstructor
public class McpServerTaskTools {
  public static final String REQUEST = "f2r_task_request";
  public static final String LIST = "f2r_task_list";
  public static final String CANCEL = "f2r_task_cancel";
  public static final Set<String> TOOLS = Set.of(REQUEST, LIST, CANCEL);

  private final ServerTaskService tasks;
  private final CodiAppAccess access;
  private final CodiWorkCancel work;

  static boolean allowed(Set<String> scopes, String role, String grant) {
    return Set.of("TUTOR", "ADMIN").contains(role) && scopes.contains(McpOAuth.COORD_DRAFT)
        && !McpWorkerJobTokens.isWorkerGrant(grant);
  }

  Object call(McpOAuth.Identity identity, String name, JsonNode a) {
    AuthenticatedPrincipal p = identity.principal();
    if (LIST.equals(name)) return Map.of("tasks", tasks.recent(p), "open", work.open(p));
    if (CANCEL.equals(name)) return work.cancel(p, jobIds(a));
    long academy = access.requireAcademy(p);
    return tasks.request(p, identity.grantId(), academy, a);
  }

  private static List<String> jobIds(JsonNode a) {
    List<String> ids = new ArrayList<>();
    if (a != null) a.path("jobIds").forEach(id -> ids.add(id.asText()));
    return ids;
  }
}
