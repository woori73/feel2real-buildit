package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomPost;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 「남의 글을 읽은 연결」 표시(보안 리뷰 2026-12-13, 주입 방지 관문). 프롬프트 문구나 낱말 판단이 아니라 서버가 도구 결과로 정한다.
 *
 * <ul>
 *   <li>남의 글: 비서방 글 중 원장(OWNER)·코디(CODI, 원장 승인 뒤 씀)가 아닌 글 — 외부 연결 AI(AI_CONNECTOR)·비서 링크(AI_LINK)·
 *       코디 전달(RELAYED). 맡긴 일의 결과 글(assistant_task_status의 resultPostId). 비서방 첨부 파일 받기.
 *   <li>외부 연결(Claude 앱·ChatGPT 등)은 서버가 원장의 다음 말을 볼 수 없으므로, 남의 글을 마지막으로 읽은 뒤 {@link #WINDOW} 동안
 *       그 연결(grant)을 「읽음」으로 둔다(초안 유효 시간 30분과 같다). 그동안 만든 초안(jobId)도 표시해 두어, 나중에 확인해도 원장 카드로 간다.
 *   <li>코디 대화 턴은 원장 말 한 번마다 새로 열리므로 턴 안에서만 표시한다({@link CodiAgentMcp.Turn}).
 * </ul>
 *
 * <p>서버 메모리에만 둔다(서버를 다시 켜면 지워진다 — 초안도 30분 뒤 만료된다).
 */
final class McpTaint {
  /** 외부 연결의 「읽음」 유지 시간 = 초안 승인 유효 시간(CoordinatorService.APPROVAL_MINUTES). */
  static final Duration WINDOW = Duration.ofMinutes(30);
  /** 이 정도 쌓이면 지난 표시를 정리한다. */
  static final int PURGE_AT = 512;
  private static final Set<String> TRUSTED_AUTHORS =
      Set.of(AssistantRoomPost.AuthorKind.OWNER.name(), AssistantRoomPost.AuthorKind.CODI.name());
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final Map<String, Instant> grants = new ConcurrentHashMap<>();
  private final Map<String, Instant> jobs = new ConcurrentHashMap<>();
  /** 원장 승인 카드를 이미 올린 초안(jobId + planHash). 초안을 만들 때 먼저 올리고, 나중의 f2r_confirm에서 같은 카드를 또 올리지 않는다. */
  private final Map<String, Instant> carded = new ConcurrentHashMap<>();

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

  /** 초안 도구 결과의 jobId(jobId·planHash가 함께 있을 때만), 아니면 null. */
  static String draftJob(Object result) {
    Object plain = result instanceof McpCodiApps.Result card ? card.text() : result;
    if (!(plain instanceof Map<?, ?> map)) return null;
    return map.get("jobId") instanceof String job && map.get("planHash") instanceof String ? job : null;
  }

  /** 외부 연결이 도구를 부른 뒤: 남의 글을 읽었으면 연결을 표시하고, 표시된 동안 만든 초안도 표시한다. */
  void observe(String grant, String tool, Object result, Instant now) {
    if (grant == null) return;
    if (untrustedSource(tool, result) != null) grants.put(grant, now.plus(WINDOW));
    String job = draftJob(result);
    if (job != null && tainted(grant, now)) jobs.put(job, now.plus(WINDOW));
    if (grants.size() + jobs.size() > PURGE_AT) purge(now);
  }

  /** 이 연결이 지금 「남의 글을 읽음」 상태인가. */
  boolean tainted(String grant, Instant now) {
    Instant until = grant == null ? null : grants.get(grant);
    return until != null && now.isBefore(until);
  }

  /** 이 초안이 「남의 글을 읽은 뒤」 만들어졌는가. */
  boolean draftTainted(String jobId, Instant now) {
    Instant until = jobId == null ? null : jobs.get(jobId);
    return until != null && now.isBefore(until);
  }

  /** 대화 확인(f2r_confirm)을 AI가 하지 못하고 원장 카드로 보내야 하는가: 연결이 지금 읽음 상태이거나 초안이 읽은 뒤 만들어졌다. */
  boolean holdConfirm(String grant, String jobId, Instant now) {
    return tainted(grant, now) || draftTainted(jobId, now);
  }

  /**
   * 이 초안(jobId·planHash)의 원장 카드를 처음 올리는가. 처음이면 표시하고 true, {@link #WINDOW} 안에 이미 올렸으면 false.
   * 비어 있는 값은 늘 true(표시하지 않음 — 카드를 빠뜨리지 않는 쪽).
   */
  boolean firstCard(String jobId, String planHash, Instant now) {
    if (jobId == null || jobId.isBlank() || planHash == null || planHash.isBlank()) return true;
    String key = jobId + "\n" + planHash;
    Instant until = carded.get(key);
    if (until != null && now.isBefore(until)) return false;
    carded.put(key, now.plus(WINDOW));
    if (carded.size() > PURGE_AT) purge(now);
    return true;
  }

  private void purge(Instant now) {
    grants.values().removeIf(until -> !now.isBefore(until));
    jobs.values().removeIf(until -> !now.isBefore(until));
    carded.values().removeIf(until -> !now.isBefore(until));
  }

  private static JsonNode tree(Object result) {
    return result instanceof JsonNode node ? node : JSON.valueToTree(result);
  }
}
