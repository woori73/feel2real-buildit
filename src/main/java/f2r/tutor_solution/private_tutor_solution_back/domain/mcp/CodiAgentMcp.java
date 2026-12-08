package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiCloudJobs;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiCloudTask;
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
  public static final String CLOUD_TASK = "f2r_codi_cloud_browser_request";
  private static final String CLOUD_STATUS = "f2r_codi_cloud_browser_status";
  @org.springframework.beans.factory.annotation.Autowired private CodiCloudJobs cloudJobs;
  @org.springframework.beans.factory.annotation.Autowired private CodiDemoTools demo;
  @org.springframework.beans.factory.annotation.Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiHometaxJobs hometax;
  @org.springframework.beans.factory.annotation.Autowired private CodiScheduledAbsences absences;
  private final McpOAuth oauth;
  private final McpGateway gateway;
  private final CodiAppAccess access;
  private final ObjectMapper json;
  private final InstantSource clock;
  private final Map<String, Turn> live = new ConcurrentHashMap<>();

  public record Decision(String id, String grant, String tool, JsonNode arguments, String summary) {
    @Override
    public String toString() {
      return "Decision";
    }
  }

  public record GradingImages(long gradingId, List<String> labels, List<byte[]> images) {
    @Override public String toString() { return "GradingImages"; }
  }

  public final class Turn implements AutoCloseable {
    private final String bearer = PREFIX + McpOAuth.random();
    private final String grant;
    private final long owner, academy;
    private final boolean coordinator;

    public boolean hasCoordinatorAccess() { return coordinator; }
    private final Instant until = clock.instant().plusSeconds(300);
    private final List<Decision> decisions = new ArrayList<>();
    private final Map<Long, McpGateway.MultiImageBlocks> pendingPhotos = new LinkedHashMap<>();
    private final Set<Long> forwarded = new HashSet<>();
    private String noticeTable;

    public synchronized String noticeTable() { return noticeTable; }

    private Turn(String grant, long owner, long academy, boolean coordinator) {
      this.coordinator = coordinator;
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

    public String url() {
      return oauth.resource();
    }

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

    public synchronized void close() {
      pendingPhotos.clear();
      forwarded.clear();
      noticeTable = null;
      live.remove(bearer);
    }
  }

  public Turn open(AuthenticatedPrincipal owner, long academy, String grant) {
    var identity = identity(grant, owner.userId(), academy);
    var turn = new Turn(grant, owner.userId(), academy, identity.scopes().contains(McpOAuth.COORD_DRAFT));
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

  List<Map<String,Object>> tools(Turn turn, McpOAuth.Identity identity) {
    var available = new ArrayList<>(gateway.tools(identity));
    for (String name : List.of(CodiDemoTools.EXAM, CodiDemoTools.PAYMENT, CodiDemoTools.HOMETAX)) {
      if (demo.allowed(name, turn.academy, identity)) available.add(demo.definition(name));
    }
    if (identity.scopes().contains(McpOAuth.COORD_DRAFT)) available.add(CodiMemories.definition());
    if (canSchedule(identity, turn.academy)) available.add(CodiScheduledAbsences.definition());
    if (cloudAllowed(identity)) {
      available.add(cloudDefinition());
      available.add(Map.of("name", CLOUD_STATUS, "description", "원장이 승인한 클라우드 작업의 상태와 숫자 요약만 확인한다.",
          "inputSchema", Map.of("type", "object", "properties", Map.of("jobId", Map.of("type", "string", "format", "uuid")),
              "required", List.of("jobId"), "additionalProperties", false),
          "annotations", Map.of("readOnlyHint", true)));
    }
    return available;
  }

  private boolean cloudAllowed(McpOAuth.Identity identity) {
    return cloudJobs != null && cloudJobs.available() && identity.scopes().contains(McpOAuth.COORD_DRAFT);
  }

  private static Map<String, Object> cloudDefinition() {
    var properties = new LinkedHashMap<String, Object>();
    properties.put("task", Map.of("type", "string", "enum",
        Arrays.stream(CodiCloudTask.values()).map(Enum::name).toList()));
    CodiCloudTask.VAT_FIELDS.forEach(field -> properties.put(field, Map.of("type", "integer", "minimum", 0,
        "description", CodiCloudTask.VAT_LABELS.get(field) + " (원), HOMETAX_FILL 전용. 확인된 값만 사용.")));
    properties.put("period", Map.of("type", "string", "description", "HOMETAX_FILL 신고 귀속기 (예: 2026-H2)"));
    return Map.of("name", CLOUD_TASK, "description",
        "원장 승인 카드 한 장을 만든다. 실제 이번 달 카드 매출을 요청하면 CARD_SALES(여신금융협회)를 선택한다. 카드사별 이용내역은 SHINHAN_USAGE 또는 KB_USAGE, "
            + "HOMETAX_FILL 신고서 입력까지만. 홈택스는 신고 귀속기와 확인된 네 금액 필수. 로그인 값은 금고에서 워커만 읽는다.",
        "inputSchema", Map.of("type", "object", "properties", properties, "required", List.of("task"),
            "additionalProperties", false));
  }

  private boolean canSchedule(McpOAuth.Identity identity, long academy) {
    return identity.scopes().contains(McpOAuth.COORD_DRAFT) && absences.available(academy);
  }

  private static boolean demoTool(String name) {
    return CodiDemoTools.EXAM.equals(name) || CodiDemoTools.PAYMENT.equals(name) || CodiDemoTools.HOMETAX.equals(name);
  }

  public Object call(Turn turn, String name, JsonNode args) throws Exception {
    var i = identity(turn);
    if (CodiMemories.TOOL.equals(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer)!=turn || !i.scopes().contains(McpOAuth.COORD_DRAFT))
          throw McpOAuth.error(403, "tool_not_granted");
        var draft=memories.prepare(i.principal(),args);
        propose(turn,name,draft,draft.path("subject").asText()+" · "+draft.path("note").asText());
        return Map.of("status","AWAITING_OWNER_BUTTON");
      }
    }
    if (CodiScheduledAbsences.TOOL.equals(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn || !canSchedule(i, turn.academy)) throw McpOAuth.error(403, "tool_not_granted");
        propose(turn, name, args, CodiScheduledAbsences.preview(args));
        return Map.of("status", "AWAITING_OWNER_BUTTON");
      }
    }
    if (CLOUD_STATUS.equals(name)) {
      if (live.get(turn.bearer) != turn || !cloudAllowed(i)) throw McpOAuth.error(403, "tool_not_granted");
      String id = UUID.fromString(args.path("jobId").asText()).toString();
      var status = cloudJobs.status(i.principal(), turn.academy, id);
      var summary = json.createObjectNode().put("status", status.status()).put("title", status.title());
      if (status.result() != null) {
        for (String field : List.of("outcome", "login", "total", "count", "filled", "from", "through")) {
          if (status.result().hasNonNull(field)) summary.set(field, status.result().get(field));
        }
      }
      return summary;
    }
    if (CLOUD_TASK.equals(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn || !cloudAllowed(i)) throw McpOAuth.error(403, "tool_not_granted");
        CodiCloudTask task = CodiCloudTask.parse(args);
        task.validate(args);
        String summary = task.title() + " · " + task.label();
        if (task == CodiCloudTask.HOMETAX_FILL) {
          summary += " · " + args.path("period").asText() + " · " + String.join(" · ", CodiCloudTask.VAT_FIELDS.stream()
              .map(field -> CodiCloudTask.VAT_LABELS.get(field) + " " + args.path(field).asLong() + "원").toList());
        }
        propose(turn, name, args, summary);
        return Map.of("status", "AWAITING_OWNER_BUTTON");
      }
    }
    if (demoTool(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn || !demo.allowed(name, turn.academy, i))
          throw McpOAuth.error(403, "tool_not_granted");
        propose(turn, name, args, demo.preview(name, args));
        return Map.of("status", "AWAITING_OWNER_BUTTON");
      }
    }
    var def = definition(i, name);
    var annotations = def.get("annotations");
    boolean read = annotations instanceof Map<?, ?> a && Boolean.TRUE.equals(a.get("readOnlyHint"));
    boolean draft =
        Set.of("f2r_attendance_mark", "f2r_grading_save", "f2r_record_change").contains(name);
    synchronized (turn) {
      if (live.get(turn.bearer) != turn) throw McpOAuth.error(401, "invalid_token");
      if (!read && !draft) {
        if ("f2r_confirm".equals(name)) {
          if (turn.decisions.stream()
              .noneMatch(d -> d.tool().equals(name) && d.arguments().equals(args)))
            throw McpOAuth.error(403, "use_draft_approval_card");
        } else if ("f2r_lecture_request".equals(name)) {
          propose(turn, name, args, "인강 제작 요청 · " + args.path("concept").asText());
        } else propose(turn, name, args, name + " · " + gateway.redact(args));
        return Map.of("status", "AWAITING_OWNER_BUTTON");
      }
      long gradingId = args.path("gradingId").asLong(0);
      if ("f2r_grading_save".equals(name) && turn.pendingPhotos.containsKey(gradingId))
        throw McpOAuth.error(409, "wait_for_grading_images");
      Object result = gateway.execute(i, name, args);
      if ("f2r_gov_support_list".equals(name) && result instanceof Map<?, ?> notices)
        turn.noticeTable = CodiPublicNoticeTable.render(json.valueToTree(notices));
      if ("f2r_grading_photos".equals(name) && result instanceof McpGateway.MultiImageBlocks bundle) {
        boolean delivered = turn.forwarded.contains(gradingId);
        if (!delivered) turn.pendingPhotos.putIfAbsent(gradingId, bundle);
        var metadata = new LinkedHashMap<String,Object>(bundle);
        metadata.put("instruction", delivered ? "이미 받은 사진으로 현재 요청을 마치세요."
            : "사진은 이 요청의 다음 모델 입력에 직접 첨부됩니다. 다시 조회하거나 사용자에게 업로드를 요청하지 마세요.");
        return metadata;
      }
      Object draftData = result instanceof McpCodiApps.Result card ? card.text() : result;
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
      return result;
    }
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
    return fields.hasNonNull("title") ? fields.get("title").asText() : String.valueOf(summary);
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

  public Object approve(
      AuthenticatedPrincipal p, long academy, String currentGrant, Decision decision)
      throws Exception {
    if (!Objects.equals(currentGrant, decision.grant())) throw McpOAuth.error(403, "grant_changed");
    var i = identity(currentGrant, p.userId(), academy);
    if (CodiMemories.TOOL.equals(decision.tool())) {
      if (!i.scopes().contains(McpOAuth.COORD_DRAFT)) throw McpOAuth.error(403,"tool_not_granted");
      memories.approve(i.principal(),decision.id(),decision.arguments());
      return Map.of("saved",true);
    }
    if (CodiScheduledAbsences.TOOL.equals(decision.tool())) {
      if (!canSchedule(i, academy)) throw McpOAuth.error(403, "tool_not_granted");
      return Map.of("scheduleMessage", absences.apply(i.principal(), academy, decision.arguments()));
    }
    if (CLOUD_TASK.equals(decision.tool())) {
      if (!cloudAllowed(i)) throw McpOAuth.error(403, "tool_not_granted");
      return cloudJobs.approve(i.principal(), academy, decision.id(), decision.arguments());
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
