package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomPost;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 도구 결과에 「남의 글」이 들어 있는지 가린다(보안 리뷰 2026-12-13, 주입 방지). 프롬프트 문구나 낱말 판단이 아니라 서버가 도구 결과로 정한다.
 *
 * <p>남의 글: 비서방 글 중 원장(OWNER)·코디(CODI, 원장 승인 뒤 씀)가 아닌 글 — 외부 연결 AI(AI_CONNECTOR)·비서 링크(AI_LINK)·
 * 코디 전달(RELAYED). 맡긴 일의 결과 글(assistant_task_status의 resultPostId). 비서방 첨부 파일 받기.
 *
 * <p>코디 대화 턴에서만 쓴다({@link CodiAgentMcp.Turn}). 외부 연결(Claude 앱·ChatGPT 등)은 대화 동의로 끝낸다(원장 지시 2026-12-24).
 */
final class McpTaint {
  private static final Set<String> TRUSTED_AUTHORS =
      Set.of(AssistantRoomPost.AuthorKind.OWNER.name(), AssistantRoomPost.AuthorKind.CODI.name());
  private static final JsonMapper JSON = JsonMapper.builder().build();

  /**
   * 이 도구 결과에 원장·코디가 아닌 쪽이 쓴 내용이 들어 있으면 그 출처 이름, 아니면 null.
   * 읽기 도구 결과만 본다(쓰기·초안 도구의 결과는 서버가 만든 글이다).
   */
  static String untrustedSource(String tool, Object result) {
    if (McpAssistantRoomTools.FETCH.equals(tool)) return "assistant_room_file";
    if (result == null) return null;
    if (McpAssistantRoomTools.READ.equals(tool)) {
      for (JsonNode post : tree(result).path("posts"))
        if (!TRUSTED_AUTHORS.contains(post.path("authorKind").asText(""))) return "assistant_room";
      return null;
    }
    if (McpAssistantTaskTools.STATUS.equals(tool)) {
      var reply = tree(result);
      if (reply.path("task").hasNonNull("resultPostId")) return "assistant_task";
      for (JsonNode task : reply.path("tasks")) if (task.hasNonNull("resultPostId")) return "assistant_task";
    }
    return null;
  }

  private static JsonNode tree(Object result) {
    return result instanceof JsonNode node ? node : JSON.valueToTree(result);
  }
}
