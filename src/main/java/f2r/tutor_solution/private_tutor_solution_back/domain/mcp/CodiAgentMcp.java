package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiScheduledAbsences;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemories;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** A provider can use this bearer only at /mcp during one Messages request. */
@Service
@RequiredArgsConstructor
public class CodiAgentMcp {
  @org.springframework.beans.factory.annotation.Autowired private CodiMemories memories;
  static final String PREFIX = "codi-turn.";
  /**
   * 한 턴 열쇠의 최대 수명. 열쇠는 턴이 끝나면(close) 바로 지워지므로, 이 값은 닫히지 않은 열쇠를 막는 상한일 뿐이다.
   * 예전 5분(턴을 연 때부터)은 사진 여러 장 나눠 읽기(한 번 최대 235초)·긴 대조·넘침 재시도가 이어지는 턴 중간에
   * 끝날 수 있었고, 그 뒤의 F2R·Wiki 호출은 모두 401(「연결이 만료됐거나 끊겼어요」)로 거절됐다. 턴 전체가 같은 열쇠로 끝까지 가게 한다.
   */
  static final Duration TURN_LIMIT = Duration.ofMinutes(30);
  @org.springframework.beans.factory.annotation.Autowired private CodiDemoTools demo;
  @org.springframework.beans.factory.annotation.Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiHometaxJobs hometax;
  @org.springframework.beans.factory.annotation.Autowired private CodiScheduledAbsences absences;
  @org.springframework.beans.factory.annotation.Autowired private CodiWikiScope wiki;
  @org.springframework.beans.factory.annotation.Autowired private CodiWikiMaterials wikiMaterials;
  @org.springframework.beans.factory.annotation.Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkReads wikiPrivacy;
  private static final Set<String> WIKI_READS = Set.of("get_final_context", "get_jikbo_context",
      "get_material_pages", "get_csat_problem_context", "get_csat_weakness", "list_exam_contexts");
  private static final Set<String> WIKI_WRITES = Set.of("save_final", "save_jikbo", "save_generated_test",
      "save_generated_questions", "save_class_insights", "register_weekly_exam_draft");
  private final McpOAuth oauth;
  private final McpGateway gateway;
  private final CodiAppAccess access;
  private final ObjectMapper json;
  private final InstantSource clock;
  private final Map<String, Turn> live = new ConcurrentHashMap<>();

  public static final String DEVICE_CONSENT = "request_device_control_consent";
  /** 내 폰 연결(코디 도우미) 작업 도구. 코디 대화 턴 전용(외부 커넥터 목록에는 없다). */
  public static final String PHONE_TASK = "phone_task";
  /** phone_task가 마지막 버튼 앞에서 멈췄을 때 승인 카드가 실행하는 동작 하나. 모델은 부를 수 없다(카드 전용). */
  public static final String PHONE_APPROVE = "phone_task_approve";
  /** 진행 중인 휴대폰 작업을 멈추는 카드(BUSY일 때 뜬다). 모델은 부를 수 없다(카드 전용, 모델은 phone_task의 stopRunning을 쓴다). */
  public static final String PHONE_CANCEL = "phone_task_cancel";
  /**
   * 지난 대화 찾기(2026-12-14): 「새 대화」 뒤에도 이 사용자의 코디 방에 저장된 지난 대화 원문·요약·일 기록을 읽는다(읽기 전용).
   * 방은 서버가 연 턴의 사용자·업무 공간으로만 찾는다. 코디 대화 턴 전용(외부 커넥터 목록에는 없다).
   */
  public static final String PAST_CONVERSATIONS = "codi_past_conversations";
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner phoneTasks;

  /**
   * 이번 턴의 휴대폰 손 상태: null = phone_task를 쓰지 않는 턴, ready=true = 「코디 도우미」가 지금 접속해 있어 phone_task로 바로 조작,
   * ready=false = phone_task는 있지만 도우미가 연결 전이거나 끊김(부르면 연결 카드가 뜬다). 진행 중 작업·접근성 거절도 함께 담는다.
   * 사용자 id는 서버가 연 턴에서만 가져온다.
   */
  public f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot phoneHelper(Turn turn) {
    if (turn == null || phoneTasks == null) return null;
    try {
      if (!phoneTasks.offered(turn.owner)) return null;
      return phoneTasks.snapshot(turn.owner);
    } catch (RuntimeException failure) {
      return f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot.of(false);
    }
  }

  /** 한 번의 phone_task 호출이 결과를 기다리는 시간. 공급자(호스티드 MCP)의 도구 호출 한도보다 짧게 두고, 넘으면 RUNNING을 준다. */
  @org.springframework.beans.factory.annotation.Value("${codi.phone-portal.tool-wait-seconds:40}")
  void phoneToolWaitSeconds(long seconds) {
    phoneToolWait = java.time.Duration.ofSeconds(Math.max(1, seconds));
  }

  java.time.Duration phoneToolWait = java.time.Duration.ofSeconds(40);

  /** 턴이 끝난 뒤 끝난 휴대폰 작업: 결과를 대화에 올리고, 승인이 필요하면 승인 카드도 함께 올린다. */
  void postPhoneResult(String grant, long owner, long academy, f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Result result) {
    var inbox = ownerDraftInbox == null ? null : ownerDraftInbox.getIfAvailable();
    if (inbox == null) return;
    var principal = identity(grant, owner, academy).principal();
    List<Decision> drafts = List.of();
    if (result.status() == f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status.NEEDS_APPROVAL && result.pendingId() != null)
      drafts = List.of(new Decision(UUID.randomUUID().toString(), grant, PHONE_APPROVE,
          json.valueToTree(Map.of("pending", result.pendingId())), McpRedaction.text(result.summary())));
    inbox.post(principal, academy, phoneResultText(result), drafts);
  }

  /** 대화에 올릴 한 줄: 끝났으면 결과, 멈췄으면 어디까지 했고 왜 멈췄는지(요약에 들어 있다). */
  static String phoneResultText(f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Result result) {
    String summary = result.summary() == null ? "" : result.summary().strip();
    String head = switch (result.status()) {
      case DONE -> "휴대폰 작업을 마쳤어요.";
      case NEEDS_APPROVAL -> "휴대폰 작업이 마지막 버튼 앞에서 기다리고 있어요. 아래 카드에서 확인해 주세요.";
      default -> "휴대폰 작업이 멈췄어요.";
    };
    return summary.isEmpty() ? head : head + "\n" + summary;
  }

  static Map<String, Object> phoneTaskDefinition() {
    return Map.of("name", PHONE_TASK,
        "description", "사용자 본인의 휴대폰(「내 폰 연결」, 휴대폰 앱 「코디 도우미」)에서 화면을 보고 눌러 goal을 끝까지 합니다."
            + " 결제·송금·삭제·보내기·로그인 같은 마지막 버튼 앞에서는 서버가 멈추고 승인 카드를 띄우며, 결과는 요약·상태(RUNNING·BUSY·NOT_CONNECTED 등)와 가린 화면 사진입니다.",
        "inputSchema", Map.of("type", "object",
            "properties", Map.of("goal", Map.of("type", "string", "maxLength", 1000, "description", "휴대폰에서 이룰 결과"),
                "stopRunning", Map.of("type", "boolean", "description",
                    "true면 이 휴대폰에서 진행 중인 다른 작업을 먼저 멈추고 goal을 시작합니다.")),
            "required", List.of("goal"), "additionalProperties", false));
  }

  public record Decision(String id, String grant, String tool, JsonNode arguments, String summary,
      String processingModel, Instant startedAt, Integer approvalClicks) {
    public Decision {
      if (approvalClicks == null) approvalClicks = 0;
    }

    public Decision(String id, String grant, String tool, JsonNode arguments, String summary) {
      this(id, grant, tool, arguments, summary, null, null, 0);
    }

    public Decision withProcessing(String model, Instant start, int clicks) {
      return new Decision(id, grant, tool, arguments, summary, model, start, clicks);
    }
    public boolean noticeDraft() {
      return McpGateway.SAVE_PARENT_NOTICE_DRAFT.equals(tool);
    }

    public String displaySummary() {
      if (noticeDraft() || summary == null || summary.startsWith(tool + " · "))
        return CodiToolPresentation.draft(tool, arguments);
      String safe = CodiToolPresentation.text(summary, List.of(tool), arguments.propertyNames());
      return safe.isBlank() ? CodiToolPresentation.draft(tool, arguments) : safe;
    }

    @Override
    public String toString() {
      return "Decision";
    }
  }

  public record GradingImages(long gradingId, List<String> labels, List<byte[]> images) {
    @Override public String toString() { return "GradingImages"; }
  }

  /**
   * 이번 턴에 받아 둔 파일(원장 결정 2026-12-12). 지금은 비서방 글 첨부(source=ASSISTANT_ROOM)를 assistant_room_attachment_fetch로 받는다.
   * 장부 파일 도구처럼 턴 첨부를 읽는 도구가 {@link Turn#files()}로 꺼내 쓴다. 턴이 끝나면 지운다.
   */
  public record TurnFile(String fileId, String source, String filename, String contentType, byte[] bytes, String sha256,
      String origin) {
    @Override public String toString() { return "TurnFile[" + fileId + "]"; }
  }

  /** 한 턴에 받아 둘 수 있는 파일 수(파일 하나 10MB). */
  static final int MAX_TURN_FILES = 5;
  static final String ROOM_ECHO = "첨부 파일 내용은 비서방 글에 올리지 않습니다(파일 이름·건수·합계 같은 요약만 올라갑니다).";

  public final class Turn implements AutoCloseable {
    private final String bearer = PREFIX + McpOAuth.random();
    private final String grant;
    private final long owner, academy;
    private final boolean coordinator, deviceControl, codiPresetComplete;
    public boolean hasDeviceControl() { return deviceControl; }
    /**
     * 이 연결이 지금 계정에 허용된 코디 묶음(「동의하고 연결」 카드가 약속하는 범위)을 모두 가졌는가.
     * 운영 허용 목록이 넓어져(예: wiki:read) 예전 연결에 빠진 범위가 생기면 false → 화면이 동의 카드를 다시 보인다.
     * 서버가 몰래 범위를 넓히지 않고, 원장이 카드를 눌러야 새 연결이 발급된다.
     */
    public boolean hasCodiPreset() { return codiPresetComplete; }
    private final Set<String> argumentKeys = new LinkedHashSet<>();
    public synchronized Set<String> argumentKeys() { return Set.copyOf(argumentKeys); }
    /** f2r_find_tools로 찾아 이번 턴 동안 붙인 도구(서버 이름 → 찾은 순서의 도구 이름). */
    private final Map<String, LinkedHashSet<String>> found = new LinkedHashMap<>();
    /** 늘 보내는 핵심 도구 중 이 연결에 있는 것(처음 쓸 때 한 번 정한다). */
    private List<String> core;
    public synchronized List<String> found(String server) {
      return List.copyOf(found.getOrDefault(server, new LinkedHashSet<>()));
    }
    /** 이번 요청에 모델이 볼 도구 이름(서버별). {@link CodiAgentMcp#visibleTools}. */
    public Map<String, List<String>> visibleTools() { return CodiAgentMcp.this.visibleTools(this); }
    /** f2r_find_tools 한 번. local: 엔진이 직접 처리하는 도구 정의(phone_action 등). {@link CodiAgentMcp#findTools}. */
    public Map<String, Object> findTools(String query, List<Map<String, Object>> local) {
      return CodiAgentMcp.this.findTools(this, query, local);
    }

    private String ownerRequest;
    private boolean robotCommandUsed;
    private boolean deviceConsentRequested;
    public synchronized boolean deviceConsentRequested() { return deviceConsentRequested; }
    private boolean billingAccountMissing;
    /** 이번 답에서 수납 계좌가 설정되지 않았다는 도구 결과를 받았는가(화면에 설정 링크를 붙인다). */
    public synchronized boolean billingAccountMissing() { return billingAccountMissing; }

    public synchronized void bindOwnerRequest(String text) { ownerRequest = text; }

    private List<byte[]> attachments = List.of();
    /** 이 턴에 원장이 첨부한 사진·PDF 쪽(모델에 보낸 것과 같은 그림). 내신 Wiki 자료 올리기 카드가 쓴다. */
    public synchronized void bindAttachments(List<byte[]> pages) { attachments = List.copyOf(pages); }
    synchronized List<byte[]> attachments() { return attachments; }

    public boolean hasCoordinatorAccess() { return coordinator; }
    private final Instant until = clock.instant().plus(TURN_LIMIT);
    private final List<Decision> decisions = new ArrayList<>();
    private final Map<Long, McpGateway.MultiImageBlocks> pendingPhotos = new LinkedHashMap<>();
    private final List<TurnFile> files = new ArrayList<>();
    /** 이번 턴에 받아 둔 파일(비서방 첨부 등). */
    public synchronized List<TurnFile> files() { return List.copyOf(files); }
    private final Set<Long> forwarded = new HashSet<>();
    private final CodiViewCards views = new CodiViewCards();
    public synchronized List<CodiViewCards.View> views() { return views.list(); }


    private Turn(String grant, long owner, long academy, Set<String> scopes, boolean codiPresetComplete) {
      this.coordinator = scopes.contains(McpOAuth.COORD_DRAFT);
      this.codiPresetComplete = codiPresetComplete;
      this.deviceControl = scopes.contains(McpOAuth.DEVICE_CONTROL);
      this.grant = grant;
      this.owner = owner;
      this.academy = academy;
    }

    public String bearer() {
      return bearer;
    }

    public synchronized List<Decision> decisions() {
      return List.copyOf(decisions);
    }

    public String url() { return oauth.resource(); }


    public synchronized boolean hasPendingPhotos() { return !pendingPhotos.isEmpty(); }

    public synchronized List<GradingImages> takeGradingPhotos() {
      if (pendingPhotos.isEmpty()) return List.of();
      if (live.get(bearer) != this || !until.isAfter(clock.instant()))
        throw McpOAuth.error(401, "invalid_token");
      definition(identity(this), "f2r_grading_photos");
      var groups = new ArrayList<GradingImages>();
      pendingPhotos.forEach((id, bundle) -> {
        var labels = json.valueToTree(bundle.get("images"));
        groups.add(new GradingImages(id, labels.valueStream().map(JsonNode::asText).toList(), bundle.images()));
        forwarded.add(id);
      });
      pendingPhotos.clear();
      return List.copyOf(groups);
    }

    /**
     * 분량이 넘쳐 같은 턴을 처음부터 다시 보낼 때. 앞선 요청에 붙였던 채점 사진은 새 요청에 없으므로
     * 다시 부르면 또 붙도록 「붙임」 표시만 지운다. 초안(decisions)은 같은 도구·인자면 겹치지 않으므로 그대로 둔다.
     */
    public synchronized void restart() {
      forwarded.clear();
    }

    public synchronized void close() {
      pendingPhotos.clear();
      files.clear();
      forwarded.clear();
      live.remove(bearer);
    }
  }

  public Turn open(AuthenticatedPrincipal owner, long academy, String grant) {
    var identity = identity(grant, owner.userId(), academy);
    var turn = new Turn(grant, owner.userId(), academy, identity.scopes(),
        identity.scopes().containsAll(McpOAuthController.codiScopes(oauth.scopes(owner))));
    live.put(turn.bearer, turn);
    return turn;
  }

  Turn lookup(String header) {
    if (header == null || !header.startsWith("Bearer " + PREFIX)) return null;
    var turn = live.get(header.substring(7));
    if (turn == null || !turn.until.isAfter(clock.instant()))
      throw McpOAuth.error(401, "invalid_token");
    return turn;
  }

  McpOAuth.Identity identity(Turn turn) {
    return identity(turn.grant, turn.owner, turn.academy);
  }

  private McpOAuth.Identity identity(String grant, long owner, long academy) {
    var identity = oauth.refreshTicketIdentity(grant);
    var p = identity.principal();
    if (p.userId() != owner || access.requireAcademy(p) != academy)
      throw McpOAuth.error(403, "invalid_owner");
    return new McpOAuth.Identity(grant, p.forCodiAcademy(academy), identity.scopes());
  }

  private Map<String, Object> definition(McpOAuth.Identity i, String name) {
    return gateway.tools(i).stream()
        .filter(t -> name.equals(t.get("name")))
        .findFirst()
        .orElseThrow(() -> McpOAuth.error(403, "tool_not_granted"));
  }

  @org.springframework.beans.factory.annotation.Autowired
  private org.springframework.beans.factory.ObjectProvider<OwnerDraftInbox> ownerDraftInbox;

  public interface OwnerDraftInbox {
    void store(AuthenticatedPrincipal owner, long academy, List<Decision> drafts);

    /** question·reply: 승인 카드 위에 보일 요청·안내 문장. */
    default void store(AuthenticatedPrincipal owner, long academy, List<Decision> drafts, String question, String reply) {
      store(owner, academy, drafts);
    }

    /** 대화 턴이 끝난 뒤 끝난 휴대폰 작업의 결과를 대화에 코디의 말로 올린다(사용자 말풍선 없음). drafts: 함께 띄울 승인 카드(0~1개). */
    default void post(AuthenticatedPrincipal owner, long academy, String reply, List<Decision> drafts) {}

    /** codi_past_conversations: 이 사용자·업무 공간 방의 지난 대화(query·days로 거름). 지원하지 않으면 null. */
    default Map<String, Object> pastConversations(AuthenticatedPrincipal owner, long academy, String query, Integer days) {
      return null;
    }
  }

  static boolean ownerDraftTool(String name) {
    return demoTool(name) || CodiMemories.TOOL.equals(name) || CodiScheduledAbsences.TOOL.equals(name);
  }

  /**
   * 코디 대화 턴에서 빼는 도구(원장 승인 2026-12-11): 제작·렌더·검수 세션(Claude Code 작업자)만 쓰는 단계 도구.
   * 대화 사용자는 맡기기·현황·취소·게시 승인(f2r_pc_task_request·list·cancel·publish, f2r_lecture_request·status·cancel 등)만 쓴다.
   * 외부 커넥터(Claude 앱·작업 세션)의 목록은 그대로다.
   */
  static final Set<String> CODI_CHAT_HIDDEN = Set.of(
      "f2r_pc_task_claim", "f2r_pc_task_upload_begin", "f2r_pc_task_brief", "f2r_pc_task_stage",
      "f2r_pc_task_exam_submit", "f2r_pc_task_exam_read", "f2r_pc_task_review", "f2r_pc_task_finish",
      "f2r_lecture_claim", "f2r_lecture_upload_begin", "f2r_lecture_progress", "f2r_lecture_finish",
      "f2r_lecture_usage_record",
      "begin_studio_upload", "upload_studio_asset", "submit_studio_review", "create_studio_task", "update_studio_task");
  /** 같은 이름이 내신 Wiki에도 있는 도구. 코디 대화 턴에 Wiki가 붙으면 Wiki 쪽(전체 Context)만 둔다(원장 승인 2026-12-11). */
  static final String WIKI_FINAL_CONTEXT = "get_final_context";

  /** 코디 대화 턴의 도구 목록: 작업 세션 전용 도구를 빼고, Wiki가 붙으면 같은 이름의 f2r get_final_context를 뺀다. */
  static List<Map<String, Object>> forCodiChat(List<Map<String, Object>> tools, boolean wikiAttached) {
    return tools.stream()
        .filter(t -> !CODI_CHAT_HIDDEN.contains(String.valueOf(t.get("name"))))
        .filter(t -> !(wikiAttached && WIKI_FINAL_CONTEXT.equals(t.get("name"))))
        .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
  }

  /** 코디 대화 턴에서는 도구 설명을 앞 두 문장으로 줄여 준다(2026-12-14 「코디 입구를 가볍게」). 외부 커넥터 목록은 그대로다. */
  List<Map<String,Object>> tools(Turn turn, McpOAuth.Identity identity) {
    var available = allTools(turn, identity);
    if (turn == null) return available;
    return available.stream().map(CodiAgentMcp::brief).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
  }

  private List<Map<String,Object>> allTools(Turn turn, McpOAuth.Identity identity) {
    var available = turn == null ? new ArrayList<>(gateway.tools(identity))
        : forCodiChat(gateway.tools(identity), wikiConsent(identity));
    if (turn != null && !turn.attachments().isEmpty() && wikiMaterials != null && wikiConsent(identity))
      available.add(CodiWikiMaterials.definition());
    if (turn != null && phoneTasks != null && phoneTasks.offered(turn.owner)) available.add(phoneTaskDefinition());
    if (turn != null && !turn.hasDeviceControl() && oauth.scopeAllowed(McpOAuth.DEVICE_CONTROL)) {
      available.add(Map.of("name", DEVICE_CONSENT,
          "description", "LG ThinQ 기기 제어 권한이 없는 상태에서 연결을 요청하면 기기 제어 동의 카드를 표시합니다. 이 도구는 권한을 켜거나 기기를 움직이지 않습니다.",
          "inputSchema", Map.of("type", "object", "properties", Map.of(), "additionalProperties", false),
          "annotations", Map.of("readOnlyHint", true)));
    }
    if (turn != null && roomFileAccess(identity)) available.add(McpAssistantRoomTools.fetchDefinition());
    if (turn != null && ownerDraftInbox != null && ownerDraftInbox.getIfAvailable() != null)
      available.add(pastConversationsDefinition());
    if (!identity.scopes().contains(McpOAuth.COORD_DRAFT) || ownerDraftInbox == null || ownerDraftInbox.getIfAvailable() == null)
      return available;
    Long academy = turn == null ? access.enabledAcademy(identity.principal()) : Long.valueOf(turn.academy);
    if (academy == null) return available;
    for (String name : List.of(CodiDemoTools.EXAM, CodiDemoTools.PAYMENT, CodiDemoTools.HOMETAX)) {
      if (demo.allowed(name, academy, identity)) available.add(demo.definition(name));
    }
    available.add(CodiMemories.definition());
    if (canSchedule(identity, academy)) available.add(CodiScheduledAbsences.definition());
    return available;
  }

  /** 늘 보내는 도구가 아닌 도구를 낱말로 찾는 코디 대화 턴 전용 도구. 두 엔진(Claude·ChatGPT)이 로컬 도구로 처리한다. */
  public static final String FIND_TOOLS = "f2r_find_tools";
  public static final String F2R_SERVER = "f2r", WIKI_SERVER = "wiki", LOCAL_TOOLS = "local";
  /**
   * 코디 대화 턴마다 보내는 핵심 도구(2026-12-14 원장 지시 「모델이 코디 입구에서 너무 힘들어한다」). 이 연결에 있는 것만 간다.
   * 기억 저장·지난 대화·승인 대기·비서방 읽기/쓰기/맡기기. 나머지는 f2r_find_tools로 찾으면 그 턴 동안 부를 수 있다.
   */
  public static final List<String> CORE_TOOLS = List.of(CodiMemories.TOOL, PAST_CONVERSATIONS,
      "codi_pending_approvals", McpAssistantRoomTools.LIST, McpAssistantRoomTools.READ, McpAssistantRoomTools.POST,
      McpAssistantTaskTools.ASSIGN, McpAssistantTaskTools.STATUS);
  /** f2r_find_tools가 한 번에 돌려주는 도구 수. */
  static final int FIND_LIMIT = 8;

  public static Map<String, Object> findToolsDefinition() {
    return Map.of("name", FIND_TOOLS,
        "description", "F2R(학원 업무)·내신 Wiki·휴대폰 도구를 낱말로 찾아 이름·설명·입력 형식을 최대 " + FIND_LIMIT + "개 돌려줍니다."
            + " 찾은 도구는 이번 답 안에서 바로 부를 수 있습니다.",
        "inputSchema", Map.of("type", "object",
            "properties", Map.of("query", Map.of("type", "string", "maxLength", 100, "description", "찾을 일(예: 출석, 수납, 채점, 시험지)")),
            "required", List.of("query"), "additionalProperties", false));
  }

  /**
   * 이번 요청에 모델이 볼 도구 이름(서버별): f2r = 핵심 도구(이 연결에 있는 것) + 찾은 도구, wiki = 찾은 도구, local = 찾은 코디 앱 도구.
   * 목록은 턴의 열쇠로만 만든다(다른 사용자·다른 학원의 도구 목록을 고를 길이 없다).
   */
  public Map<String, List<String>> visibleTools(Turn turn) {
    List<String> core;
    synchronized (turn) { core = turn.core; }
    if (core == null) {
      try {
        var listed = new HashSet<String>();
        for (var tool : tools(turn, identity(turn))) listed.add(String.valueOf(tool.get("name")));
        core = CORE_TOOLS.stream().filter(listed::contains).toList();
      } catch (RuntimeException unavailable) {
        core = List.of();
      }
      synchronized (turn) { turn.core = core; }
    }
    var f2r = new ArrayList<>(core);
    for (String name : turn.found(F2R_SERVER)) if (!f2r.contains(name)) f2r.add(name);
    var out = new LinkedHashMap<String, List<String>>();
    out.put(F2R_SERVER, List.copyOf(f2r));
    out.put(WIKI_SERVER, turn.found(WIKI_SERVER));
    out.put(LOCAL_TOOLS, turn.found(LOCAL_TOOLS));
    return out;
  }

  /** 찾기 후보 하나: 어느 서버의 도구인지와 정의. */
  record Candidate(String server, Map<String, Object> definition) {
    String name() { return String.valueOf(definition.get("name")); }
    String description() { return Objects.toString(definition.get("description"), ""); }
  }

  /**
   * f2r_find_tools: 이 턴의 도구(F2R·Wiki·엔진이 넘긴 코디 앱 도구 local) 이름·설명에서 query 낱말을 찾아 위 FIND_LIMIT개를 돌려주고,
   * 찾은 도구는 이번 턴의 보이는 도구에 더한다. 도구 정의만 다루고 학원 자료는 읽지 않는다.
   */
  public Map<String, Object> findTools(Turn turn, String query, List<Map<String, Object>> local) {
    if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
    String q = query == null ? "" : query.strip();
    if (q.isEmpty() || q.length() > 100) throw McpOAuth.error(400, "invalid_query");
    var identity = identity(turn);
    var visible = visibleTools(turn);
    var candidates = new ArrayList<Candidate>();
    for (var tool : allTools(turn, identity)) candidates.add(new Candidate(F2R_SERVER, tool));
    try {
      for (var tool : wikiTools(identity))
        candidates.add(new Candidate(WIKI_SERVER, json.convertValue(tool, new tools.jackson.core.type.TypeReference<Map<String, Object>>() {})));
    } catch (Exception wikiUnavailable) {
      // 내신 Wiki가 응답하지 않으면 F2R·코디 앱 도구에서만 찾는다.
    }
    for (var tool : local == null ? List.<Map<String, Object>>of() : local) candidates.add(new Candidate(LOCAL_TOOLS, tool));
    candidates.removeIf(c -> FIND_TOOLS.equals(c.name()) || visible.getOrDefault(c.server(), List.of()).contains(c.name()));
    var ranked = rank(q, candidates, FIND_LIMIT);
    var tools = new ArrayList<Map<String, Object>>();
    synchronized (turn) {
      if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
      for (var c : ranked) {
        turn.found.computeIfAbsent(c.server(), ignored -> new LinkedHashSet<>()).add(c.name());
        var line = new LinkedHashMap<String, Object>();
        line.put("name", c.name());
        line.put("description", brief(c.description()));
        line.put("inputSchema", c.definition().getOrDefault("inputSchema", Map.of("type", "object")));
        tools.add(line);
      }
    }
    var out = new LinkedHashMap<String, Object>();
    out.put("tools", tools);
    if (tools.isEmpty()) out.put("message", "맞는 도구가 없습니다.");
    return out;
  }

  /**
   * 낱말 점수: 이름에 들어 있으면 3, 설명에 들어 있으면 2, 한글 낱말의 두 글자 조각이 설명에 있으면 조각마다 1. 0점은 빼고, 같은 점수는 원래 순서.
   */
  static List<Candidate> rank(String query, List<Candidate> candidates, int limit) {
    var words = new ArrayList<String>();
    for (String word : query.toLowerCase(Locale.ROOT).split("[\\s,·/|()「」]+"))
      if (!word.isBlank()) words.add(word);
    var scored = new ArrayList<Map.Entry<Candidate, Integer>>();
    for (var c : candidates) {
      String name = c.name().toLowerCase(Locale.ROOT);
      String text = (c.description() + " " + Objects.toString(c.definition().get("title"), "")).toLowerCase(Locale.ROOT);
      int score = 0;
      for (String word : words) {
        if (name.contains(word)) score += 3;
        if (text.contains(word)) score += 2;
        else if (word.length() > 2 && word.codePoints().allMatch(ch -> Character.UnicodeScript.of(ch) == Character.UnicodeScript.HANGUL))
          for (int i = 0; i + 2 <= word.length(); i++) if (text.contains(word.substring(i, i + 2))) score += 1;
      }
      if (score > 0) scored.add(Map.entry(c, score));
    }
    scored.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
    return scored.stream().limit(limit).map(Map.Entry::getKey).toList();
  }

  /** 도구 정의의 설명을 앞 두 문장으로 줄인 사본. */
  static Map<String, Object> brief(Map<String, Object> tool) {
    if (!(tool.get("description") instanceof String text)) return tool;
    String shorter = brief(text);
    if (shorter.equals(text)) return tool;
    var copy = new LinkedHashMap<>(tool);
    copy.put("description", shorter);
    return copy;
  }

  /** 앞 두 문장(마침표·물음표·느낌표 뒤 띄어쓰기로 나눈다). */
  static String brief(String text) {
    String[] sentences = text.strip().split("(?<=[.!?])\\s+");
    return sentences.length <= 2 ? text.strip() : sentences[0] + " " + sentences[1];
  }

  Object connectorDraft(McpOAuth.Identity identity, String name, JsonNode args) throws Exception {
    var inbox = ownerDraftInbox.getIfAvailable();
    if (inbox == null || !ownerDraftTool(name) || !identity.scopes().contains(McpOAuth.COORD_DRAFT))
      throw McpOAuth.error(403, "tool_not_granted");
    var owner = identity.principal();
    long academy = access.requireAcademy(owner);
    try (var turn = open(owner, academy, identity.grantId())) {
      callForModel(turn, name, args);
      inbox.store(owner, academy, turn.decisions());
    }
    return Map.of("status", "AWAITING_OWNER_BUTTON", "reviewUrl", oauth.base() + "/codi");
  }

  private boolean canSchedule(McpOAuth.Identity identity, long academy) {
    return identity.scopes().contains(McpOAuth.COORD_DRAFT) && absences.available(academy);
  }

  private static boolean demoTool(String name) {
    return CodiDemoTools.EXAM.equals(name) || CodiDemoTools.PAYMENT.equals(name) || CodiDemoTools.HOMETAX.equals(name);
  }

  public Object call(Turn turn, String name, JsonNode args) throws Exception {
    return callForModel(turn, name, args).value();
  }

  record ToolReply(Object value, boolean hasView) {}

  static Map<String, Object> pastConversationsDefinition() {
    return Map.of("name", PAST_CONVERSATIONS,
        "description", "이 사용자와 코디가 지난 대화에서 한 말과 일을 찾습니다(읽기 전용, 이 사용자의 코디 대화만)."
            + " 「새 대화」는 화면만 새로 연 것이라 지난 대화와 일 기록은 그대로 남아 있습니다."
            + " 결과: 대화 요약(summaries)과 턴(turns: 시각·사용자 말·코디 답·그 턴에 실제로 부른 도구와 카드 기록 record), 최근 것부터."
            + " query를 주면 그 글이 든 대화만, 비우면 기간 안의 최근 대화를 봅니다. 결과는 그때의 기록이므로 지금 상태는 해당 도구로 다시 확인합니다.",
        "inputSchema", Map.of("type", "object",
            "properties", Map.of(
                "query", Map.of("type", "string", "maxLength", 100, "description", "찾을 말. 비우면 최근 대화"),
                "days", Map.of("type", "integer", "minimum", 1, "maximum", 365, "description", "며칠 전까지 볼지(기본 30)")),
            "additionalProperties", false),
        "annotations", Map.of("readOnlyHint", true));
  }

  /** 지난 대화 찾기. 사용자·학원은 턴에서만 가져온다(다른 사용자·다른 방을 고를 길이 없다). */
  private ToolReply pastConversations(Turn turn, McpOAuth.Identity identity, JsonNode args) {
    if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
    var inbox = ownerDraftInbox == null ? null : ownerDraftInbox.getIfAvailable();
    if (inbox == null) throw McpOAuth.error(403, "tool_not_granted");
    for (String key : args.propertyNames())
      if (!"query".equals(key) && !"days".equals(key)) throw McpOAuth.error(400, "invalid_arguments");
    String query = args.path("query").isString() ? args.get("query").asText() : null;
    if (query != null && query.length() > 100) throw McpOAuth.error(400, "invalid_query");
    Integer days = null;
    if (args.has("days") && !args.get("days").isNull()) {
      if (!args.get("days").canConvertToInt()) throw McpOAuth.error(400, "invalid_days");
      days = args.get("days").asInt();
      if (days < 1 || days > 365) throw McpOAuth.error(400, "invalid_days");
    }
    var found = inbox.pastConversations(identity.principal(), turn.academy, query, days);
    if (found == null) throw McpOAuth.error(403, "tool_not_granted");
    return new ToolReply(found, false);
  }

  ToolReply callForModel(Turn turn, String name, JsonNode args) throws Exception {
    var i = identity(turn);
    synchronized (turn) { turn.argumentKeys.addAll(args.propertyNames()); }
    if (DEVICE_CONSENT.equals(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn || !oauth.scopeAllowed(McpOAuth.DEVICE_CONTROL) || !args.isEmpty())
          throw McpOAuth.error(403, "tool_not_granted");
        if (turn.hasDeviceControl()) return new ToolReply(Map.of("consented", true), false);
        turn.deviceConsentRequested = true;
        return new ToolReply(Map.of("consentCard", true), false);
      }
    }
    if (PHONE_TASK.equals(name)) return phoneTask(turn, args);
    if (PHONE_APPROVE.equals(name) || PHONE_CANCEL.equals(name)) throw McpOAuth.error(403, "use_draft_approval_card");
    if (PAST_CONVERSATIONS.equals(name)) return pastConversations(turn, i, args);
    if (CodiWikiMaterials.TOOL.equals(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn || wikiMaterials == null || !wikiConsent(i))
          throw McpOAuth.error(403, "tool_not_granted");
        var draft = wikiMaterials.stage(i.principal(), args, turn.attachments());
        propose(turn, name, draft.arguments(), draft.summary());
        return new ToolReply(Map.of("status", "AWAITING_OWNER_BUTTON", "summary", draft.summary()), false);
      }
    }
    if (CodiMemories.TOOL.equals(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer)!=turn || !i.scopes().contains(McpOAuth.COORD_DRAFT))
          throw McpOAuth.error(403, "tool_not_granted");
        var draft=memories.prepare(i.principal(),args);
        propose(turn,name,draft,draft.path("subject").asText()+" · "+draft.path("note").asText());
        return new ToolReply(Map.of("status", "AWAITING_OWNER_BUTTON"), false);
      }
    }
    if (CodiScheduledAbsences.TOOL.equals(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn || !canSchedule(i, turn.academy)) throw McpOAuth.error(403, "tool_not_granted");
        propose(turn, name, args, CodiScheduledAbsences.preview(args));
        return new ToolReply(Map.of("status", "AWAITING_OWNER_BUTTON"), false);
      }
    }
    if (demoTool(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn || !demo.allowed(name, turn.academy, i))
          throw McpOAuth.error(403, "tool_not_granted");
        propose(turn, name, args, demo.preview(name, args));
        return new ToolReply(Map.of("status", "AWAITING_OWNER_BUTTON"), false);
      }
    }
    if (McpAssistantRoomTools.FETCH.equals(name)) return fetchRoomFile(turn, i, args);
    if (McpAssistantRoomTools.POST.equals(name)) {
      synchronized (turn) {
        if (echoesFile(args.path("body").asText(""), turn.files)) throw McpOAuth.error(409, ROOM_ECHO);
      }
    }
    var def = definition(i, name);
    var annotations = def.get("annotations");
    boolean read = annotations instanceof Map<?, ?> a && Boolean.TRUE.equals(a.get("readOnlyHint"));
    boolean draft = def.get("_meta") instanceof Map<?, ?> metadata
        && Boolean.TRUE.equals(metadata.get(McpGateway.PREPARES_DRAFT));
    synchronized (turn) {
      if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
      if ("lg_control".equals(name)) {
        if (turn.robotCommandUsed || !LgThinQ.requested(turn.ownerRequest,args.path("command").asText(""))
            || !turn.ownerRequest.equals(args.path("ownerRequest").asText("")))
          throw McpOAuth.error(403,"explicit_owner_request_required");
        turn.robotCommandUsed = true;
        return new ToolReply(gateway.execute(i,name,args),false);
      }
      if (!read && !draft) {
        if ("f2r_confirm".equals(name)) {
          if (turn.decisions.stream()
              .noneMatch(d -> d.tool().equals(name) && d.arguments().equals(args)))
            throw McpOAuth.error(403, "use_draft_approval_card");
        } else if ("f2r_lecture_request".equals(name)) {
          propose(turn, name, args, "인강 제작 요청 · " + args.path("concept").asText());
        } else propose(turn, name, args, CodiToolPresentation.draft(name, args,
            Objects.toString(def.get("description"), "")));
        return new ToolReply(awaitingOwner(name), false);
      }
      if ("f2r_tuition_bill_month".equals(name) && (args.has("bankAccountNo")
          || args.has("bankAccountHolder") || args.has("bankName"))) {
        turn.billingAccountMissing = true;
        return new ToolReply(Map.of("needsBankAccount", true, "setupUrl", "/codi/setup#billing-account",
            "message", "사용자가 설정 화면에서 수납 계좌를 직접 입력합니다."), false);
      }
      long gradingId = args.path("gradingId").asLong(0);
      if ("f2r_grading_save".equals(name) && turn.pendingPhotos.containsKey(gradingId))
        throw McpOAuth.error(409, "wait_for_grading_images");
      turn.views.begin(name);
      Object result = gateway.execute(i, name, args);
      boolean hasView = turn.views.accept(name, result, json);
      if ("f2r_grading_photos".equals(name) && result instanceof McpGateway.MultiImageBlocks bundle) {
        boolean delivered = turn.forwarded.contains(gradingId);
        if (!delivered) turn.pendingPhotos.putIfAbsent(gradingId, bundle);
        var metadata = new LinkedHashMap<String,Object>(bundle);
        metadata.put("imageDelivery", delivered ? "attached" : "pending_attachment");
        return new ToolReply(metadata, false);
      }
      Object draftData = result instanceof McpCodiApps.Result card ? card.text() : result;
      if (draftData instanceof Map<?, ?> reply && Boolean.TRUE.equals(reply.get("needsBankAccount")))
        turn.billingAccountMissing = true;
      if (draft
          && draftData instanceof Map<?, ?> plan
          && plan.get("jobId") instanceof String job
          && plan.get("planHash") instanceof String hash) {
        propose(
            turn,
            "f2r_confirm",
            json.valueToTree(Map.of("jobId", job, "planHash", hash)),
            draftSummary(plan.get("summary")));
      }
      return new ToolReply(result, hasView);
    }
  }

  /**
   * 휴대폰 작업은 오래 걸리므로 턴 잠금 밖에서 돌리고, 멈춘 동작만 잠금 안에서 승인 카드로 올린다.
   * 사용자 id는 턴(서버가 연 열쇠)에서만 가져온다. 모델이 다른 사용자를 고를 길이 없다.
   */
  private ToolReply phoneTask(Turn turn, JsonNode args) {
    if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
    if (phoneTasks == null || !phoneTasks.offered(turn.owner)) throw McpOAuth.error(403, "tool_not_granted");
    String goal = args.path("goal").asText("").strip();
    if (goal.isEmpty() || goal.length() > 1000) throw McpOAuth.error(400, "invalid_goal");
    boolean stopped = args.path("stopRunning").asBoolean(false) && phoneTasks.cancel(turn.owner);
    // 작업은 배경에서 돌고 여기서는 phoneToolWait만 기다린다(공급자의 도구 호출 시간 한도 안). 같은 턴이 다시 부르면 그 작업에 붙는다.
    // 턴이 끝나도 작업은 이어 가고, 끝나면 결과를 대화에 올린다.
    String grant = turn.grant;
    long owner = turn.owner, academy = turn.academy;
    var result = phoneTasks.start(owner, academy, goal, turn.bearer, phoneToolWait,
        late -> postPhoneResult(grant, owner, academy, late));
    var metadata = new LinkedHashMap<String, Object>();
    metadata.put("status", result.status().name());
    metadata.put("summary", result.summary());
    metadata.put("steps", result.steps());
    if (stopped) metadata.put("stoppedRunning", true);
    if (result.status() == f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status.RUNNING)
      metadata.put("note", "작업은 휴대폰에서 계속 진행 중입니다. 같은 goal로 다시 부르면 이어서 기다려 결과를 받습니다."
          + " 답을 마쳐도 작업은 계속되고, 끝나면 결과가 대화에 자동으로 올라옵니다.");
    if (result.status() == f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status.BUSY) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
        propose(turn, PHONE_CANCEL, json.createObjectNode(), "진행 중인 휴대폰 작업 멈추기\n" + result.summary());
      }
      metadata.put("note", "사용자 화면에 「진행 중인 작업 멈추기」 카드를 띄웠습니다. 지금 요청이 우선이면 stopRunning=true로 다시 부를 수 있습니다.");
    }
    if (result.status() == f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status.NEEDS_APPROVAL) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
        propose(turn, PHONE_APPROVE, json.valueToTree(Map.of("pending", result.pendingId())), result.summary());
      }
      metadata.put("note", "사용자가 승인 카드에서 누르면 그 동작 하나만 실행합니다. 아직 누르지 않았습니다.");
    }
    if (result.status() == f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status.NOT_CONNECTED
        || result.status() == f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status.OFFLINE)
      metadata.put("setupUrl", "/codi/phone");
    if (result.screenshots().isEmpty()) return new ToolReply(metadata, false);
    metadata.put("images", result.screenshots().size());
    return new ToolReply(new McpGateway.MultiImageBlocks(metadata, result.screenshots()), false);
  }

  @org.springframework.beans.factory.annotation.Autowired
  private org.springframework.beans.factory.ObjectProvider<
          f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomAttachments> roomAttachments;

  /**
   * 턴에 받은 거래내역 파일(xlsx·xls·csv)을 장부 파일 도구에 맡기는 연결(#1720 CoordStatementFiles.stage(owner, requestId,
   * extension, bytes, origin)). #1720이 main에 들어오면 이 인터페이스를 그 메서드로 잇는 빈 하나만 더하면 된다.
   * 빈이 없으면 파일은 턴({@link Turn#files()})에만 둔다. 돌려주는 값은 f2r_ledger_file_prepare의 fileId.
   */
  public interface StatementFileHandoff {
    String stage(long owner, String requestId, String extension, byte[] bytes, String origin);
  }

  @org.springframework.beans.factory.annotation.Autowired
  private org.springframework.beans.factory.ObjectProvider<StatementFileHandoff> statementFiles;

  /** 장부 파일 도구가 읽는 형식(xlsx·xls·csv)이면 그 확장자, 아니면 null. */
  static String statementExtension(String filename) {
    if (filename == null) return null;
    String name = filename.strip().toLowerCase(java.util.Locale.ROOT);
    for (String ext : List.of("xlsx", "xls", "csv")) if (name.endsWith("." + ext)) return ext;
    return null;
  }

  /** 코디 턴에서 비서방 첨부를 받을 수 있는가: 비서방 읽기와 같은 동의(코디 연결 coord:draft 또는 assistant-room:write). */
  private boolean roomFileAccess(McpOAuth.Identity identity) {
    return roomAttachments != null && roomAttachments.getIfAvailable() != null
        && McpAssistantRoomTools.exposed(oauth, McpAssistantRoomTools.READ)
        && McpAssistantRoomTools.allowed(identity.scopes(), identity.principal().role(), McpAssistantRoomTools.READ, true);
  }

  /**
   * assistant_room_attachment_fetch: 원장의 비서방 글 첨부를 이번 턴의 파일로 받는다(원장 계정의 방만, 다른 계정은 404).
   * 모델에는 파일 정보와 fileId만 돌려주고 파일 바이트는 턴에 둔다 — 장부 파일 도구가 {@link Turn#files()}로 읽는다.
   */
  private ToolReply fetchRoomFile(Turn turn, McpOAuth.Identity i, JsonNode args) throws Exception {
    synchronized (turn) {
      if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
      if (!roomFileAccess(i)) throw McpOAuth.error(403, "tool_not_granted");
    }
    var attachments = roomAttachments.getObject();
    Long room = args.path("roomId").canConvertToLong() ? args.get("roomId").asLong() : null;
    long roomId, attachmentId;
    if (args.path("attachmentId").canConvertToLong()) {
      if (room == null) throw McpOAuth.error(400, "attachmentId에는 roomId가 함께 필요합니다.");
      roomId = room;
      attachmentId = args.get("attachmentId").asLong();
    } else {
      // 원장은 글 번호를 말하지 않는다: 작성자·파일 종류에 맞는 가장 최근 첨부를 고르고, 한 글에 여럿이면 묻게 한다.
      boolean all = args.path("all").asBoolean(false);
      var picks = attachments.latestMatches(i.principal(), room, args.path("author").asString(null),
          args.path("fileType").asString(null), all);
      if (all || picks.size() > 1) {
        var out = new LinkedHashMap<String, Object>();
        out.put("ambiguous", !all);
        out.put("candidates", picks);
        out.put("note", "맞는 파일이 여럿입니다. 원장 지시에 맞는 파일(파일 이름·postHint의 사업체·기간)을 고르고, 가릴 수 없으면 파일 이름을"
            + " 보여 주고 원장에게 물으세요. 고른 파일마다 roomId·attachmentId로 한 번씩 받고, 장부 파일은 파일마다"
            + " f2r_ledger_file_prepare를 따로 불러 초안을 하나씩 만듭니다.");
        return new ToolReply(out, false);
      }
      roomId = picks.getFirst().roomId();
      attachmentId = picks.getFirst().attachmentId();
    }
    String fileId = "room-" + roomId + "-" + attachmentId;
    var file = attachments.download(i.principal(), roomId, attachmentId);
    synchronized (turn) {
      if (turn.files.stream().noneMatch(f -> f.fileId().equals(fileId))) {
        if (turn.files.size() >= MAX_TURN_FILES)
          throw McpOAuth.error(409, "이번 대화에서 받을 수 있는 파일은 " + MAX_TURN_FILES + "개까지입니다.");
        turn.files.add(new TurnFile(fileId, "ASSISTANT_ROOM", file.filename(), file.contentType(), file.bytes(), file.sha256(),
            file.origin()));
      }
    }
    String ledgerFileId = null;
    String ext = statementExtension(file.filename());
    var handoff = statementFiles == null ? null : statementFiles.getIfAvailable();
    if (ext != null && handoff != null)
      ledgerFileId = handoff.stage(i.principal().userId(), fileId, ext, file.bytes(), file.origin());
    var out = new LinkedHashMap<String, Object>();
    out.put("attached", true);
    out.put("fileId", fileId);
    out.put("filename", file.filename());
    out.put("contentType", file.contentType());
    out.put("byteSize", file.bytes().length);
    out.put("origin", file.origin());
    if (file.postHint() != null) out.put("postHint", file.postHint());
    out.put("roomId", roomId);
    out.put("attachmentId", attachmentId);
    if (ledgerFileId != null) {
      out.put("ledgerFileId", ledgerFileId);
      out.put("note", "거래내역 파일을 이번 대화의 첨부로 받았습니다. f2r_ledger_file_prepare(fileId=" + ledgerFileId
          + ")로 기관·기간·건수·합계를 보여 주고 원장 승인 뒤 저장하세요. 사업체가 여럿이면 파일 이름·postHint로 맞는 businessId를"
          + " 넣고, 가릴 수 없으면 원장에게 물으세요. 파일 내용은 비서방 글에 옮겨 쓰지 마세요.");
    } else {
      out.put("note", "파일을 이번 대화의 첨부로 받았습니다. 파일 내용은 비서방 글에 옮겨 쓰지 마세요.");
    }
    return new ToolReply(out, false);
  }

  /**
   * 비서방 글 본문이 이번 턴에 받은 파일 내용을 옮겨 쓰는가. CSV는 한 줄(12자 이상) 또는 숫자 10개 이상인 칸(카드·계좌·승인 번호 형태)이
   * 본문에 그대로 있으면 true. 엑셀·PDF·사진은 서버가 내용을 풀지 않으므로 여기서 보지 않는다(도구 설명으로 안내).
   */
  static boolean echoesFile(String body, List<TurnFile> files) {
    if (body == null || body.isBlank() || files.isEmpty()) return false;
    String compact = body.replace("\r\n", "\n");
    for (var f : files) {
      if (!"text/csv".equals(f.contentType())) continue;
      String text = new String(f.bytes(), java.nio.charset.StandardCharsets.UTF_8);
      for (String line : text.split("\\r?\\n")) {
        String row = line.strip();
        if (row.length() >= 12 && row.contains(",") && compact.contains(row)) return true;
        for (String cell : row.split(",")) {
          String value = cell.strip().replace("\"", "");
          if (value.chars().filter(Character::isDigit).count() >= 10 && compact.contains(value)) return true;
        }
      }
    }
    return false;
  }

  /** 승인 카드로 넘긴 쓰기 도구의 모델용 결과. 화면에는 나가지 않는다. */
  static Map<String, Object> awaitingOwner(String tool) {
    if (McpGateway.SAVE_PARENT_NOTICE_DRAFT.equals(tool))
      return Map.of("status", "AWAITING_OWNER_BUTTON",
          "note", "사용자가 승인하면 코디 화면에 「카톡으로 보내기」 버튼이 바로 생깁니다.");
    return Map.of("status", "AWAITING_OWNER_BUTTON");
  }

  private String draftSummary(Object summary) {
    var fields = json.valueToTree(summary);
    if (fields.hasNonNull("student") && fields.hasNonNull("occurredAt")) {
      String label =
          switch (fields.path("eventType").asText()) {
            case "CHECK_IN" -> "등원";
            case "CHECK_OUT" -> "하원";
            case "ABSENT" -> "결석";
            case "LATE" -> "지각";
            case "EARLY_LEAVE" -> "조퇴";
            default -> "출결";
          };
      return fields.get("student").asText()
          + " · "
          + fields.get("occurredAt").asText().replace('T', ' ')
          + " · "
          + label;
    }
    if (fields.isString()) return fields.asText();
    return fields.hasNonNull("title") ? fields.get("title").asText() : "변경할 내용을 확인해 주세요.";
  }

  private void propose(Turn turn, String tool, JsonNode args, String summary) {
    if (turn.decisions.stream().noneMatch(d -> d.tool().equals(tool) && d.arguments().equals(args)))
      turn.decisions.add(
          new Decision(
              UUID.randomUUID().toString(),
              turn.grant,
              tool,
              args.deepCopy(),
              McpRedaction.text(summary)));
  }

  JsonNode wikiTools(McpOAuth.Identity identity) throws Exception {
    if (!wikiConsent(identity)) return json.createArrayNode();
    return wiki.rpc(identity, "list", "", json.createObjectNode()).required("tools");
  }

  private boolean wikiConsent(McpOAuth.Identity identity) {
    return oauth.scopeAllowed("wiki:read") && identity.scopes().contains("wiki:read")
        && Set.of("ADMIN", "TUTOR").contains(identity.principal().role());
  }

  JsonNode wikiCall(Turn turn, McpOAuth.Identity identity, String name, JsonNode args) throws Exception {
    if (!wikiConsent(identity)) throw McpOAuth.error(403, "wiki_consent_required");
    if (WIKI_READS.contains(name)) return wiki.rpc(identity, "read", name, args);
    if (!WIKI_WRITES.contains(name)) throw McpOAuth.error(403, "tool_not_granted");
    if (args.has("confirm_token")) throw McpOAuth.error(403, "use_draft_approval_card");
    synchronized (turn) {
      if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
      var scopedPrivacy = wikiPrivacy.providerPrivacy(identity.principal());
      var draft = gateway.redact(args, text -> scopedPrivacy.apply(McpRedaction.withoutCredentials(text)));
      var prepared = wiki.rpc(identity, "prepare", name, draft);
      if (prepared.path("isError").asBoolean()) return prepared;
      String summary = prepared.required("summary").asText();
      propose(turn, name, draft, summary);
      return json.valueToTree(Map.of("isError", false, "content",
          List.of(Map.of("type", "text", "text", json.writeValueAsString(
              Map.of("saved", false, "status", "needs_confirmation", "summary", summary))))));
    }
  }

  public Object approve(
      AuthenticatedPrincipal p, long academy, String currentGrant, Decision decision)
      throws Exception {
    if (!Objects.equals(currentGrant, decision.grant())) throw McpOAuth.error(403, "grant_changed");
    var i = identity(currentGrant, p.userId(), academy);
    if (WIKI_WRITES.contains(decision.tool())) {
      if (!wikiConsent(i)) throw McpOAuth.error(403, "wiki_consent_required");
      var saved = wiki.rpc(i, "apply", decision.tool(), decision.arguments());
      if (saved.path("isError").asBoolean()) throw McpOAuth.error(409, "wiki_save_failed");
      return Map.of("saved", true, "message", "내신 Wiki에 저장했습니다.");
    }
    if (CodiWikiMaterials.TOOL.equals(decision.tool())) {
      if (!wikiConsent(i) || wikiMaterials == null) throw McpOAuth.error(403, "wiki_consent_required");
      return wikiMaterials.apply(i.principal(), decision.arguments());
    }
    if (PHONE_APPROVE.equals(decision.tool())) {
      if (phoneTasks == null) throw McpOAuth.error(403, "tool_not_granted");
      var done = phoneTasks.approve(i.principal().userId(), decision.arguments().path("pending").asText(""));
      return Map.of("status", done.status().name(), "message", done.summary());
    }
    if (PHONE_CANCEL.equals(decision.tool())) {
      if (phoneTasks == null) throw McpOAuth.error(403, "tool_not_granted");
      boolean stopped = phoneTasks.cancel(i.principal().userId());
      return Map.of("status", stopped ? "CANCELLED" : "IDLE",
          "message", stopped ? "진행 중이던 휴대폰 작업을 멈췄어요. 다시 시켜 주세요." : "진행 중인 휴대폰 작업이 없어요. 다시 시켜 주세요.");
    }
    if (CodiMemories.TOOL.equals(decision.tool())) {
      if (!i.scopes().contains(McpOAuth.COORD_DRAFT)) throw McpOAuth.error(403,"tool_not_granted");
      memories.approve(i.principal(),decision.id(),decision.arguments());
      return Map.of("saved",true);
    }
    if (CodiScheduledAbsences.TOOL.equals(decision.tool())) {
      if (!canSchedule(i, academy)) throw McpOAuth.error(403, "tool_not_granted");
      return Map.of("scheduleMessage", absences.apply(i.principal(), academy, decision.arguments()));
    }
    if (demoTool(decision.tool())) {
      if (!demo.allowed(decision.tool(), academy, i)) throw McpOAuth.error(403, "tool_not_granted");
      if (CodiDemoTools.HOMETAX.equals(decision.tool())) return hometax.queue(i.principal(), academy, decision.id());
      return Map.of("url", oauth.base() + demo.approve(decision.tool(), academy, decision.arguments()));
    }
    definition(i, decision.tool());
    Object result = gateway.execute(i, decision.tool(), decision.arguments());
    return result == null ? Map.of() : gateway.redact(json.valueToTree(result));
  }
}
