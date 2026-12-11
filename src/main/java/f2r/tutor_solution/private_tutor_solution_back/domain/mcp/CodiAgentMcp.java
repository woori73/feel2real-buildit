package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiScheduledAbsences;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemories;
import f2r.tutor_solution.private_tutor_solution_back.domain.codidevice.CodiDevices;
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
  @org.springframework.beans.factory.annotation.Autowired private CodiDevices devices;
  static final String PREFIX = "codi-turn.";
  @org.springframework.beans.factory.annotation.Autowired private CodiDemoTools demo;
  @org.springframework.beans.factory.annotation.Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiHometaxJobs hometax;
  @org.springframework.beans.factory.annotation.Autowired private CodiScheduledAbsences absences;
  @org.springframework.beans.factory.annotation.Autowired private CodiWikiScope wiki;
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

  public final class Turn implements AutoCloseable {
    private final String bearer = PREFIX + McpOAuth.random();
    private final String grant;
    private final long owner, academy;
    private final boolean coordinator, deviceControl;
    public boolean hasDeviceControl() { return deviceControl; }
    private final Set<String> argumentKeys = new LinkedHashSet<>();
    public synchronized Set<String> argumentKeys() { return Set.copyOf(argumentKeys); }

    private String ownerRequest;
    private boolean robotCommandUsed;
    private boolean deviceConsentRequested;
    public synchronized boolean deviceConsentRequested() { return deviceConsentRequested; }
    private boolean billingAccountMissing;
    /** 이번 답에서 수납 계좌가 설정되지 않았다는 도구 결과를 받았는가(화면에 설정 링크를 붙인다). */
    public synchronized boolean billingAccountMissing() { return billingAccountMissing; }

    public synchronized void bindOwnerRequest(String text) { ownerRequest = text; }

    public boolean hasCoordinatorAccess() { return coordinator; }
    private final Instant until = clock.instant().plusSeconds(300);
    private final List<Decision> decisions = new ArrayList<>();
    private final Map<Long, McpGateway.MultiImageBlocks> pendingPhotos = new LinkedHashMap<>();
    private final Set<Long> forwarded = new HashSet<>();
    private final CodiViewCards views = new CodiViewCards();
    public synchronized List<CodiViewCards.View> views() { return views.list(); }


    private Turn(String grant, long owner, long academy, Set<String> scopes) {
      this.coordinator = scopes.contains(McpOAuth.COORD_DRAFT);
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
      forwarded.clear();
      live.remove(bearer);
    }
  }

  public Turn open(AuthenticatedPrincipal owner, long academy, String grant) {
    var identity = identity(grant, owner.userId(), academy);
    var turn = new Turn(grant, owner.userId(), academy, identity.scopes());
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
  }

  static boolean ownerDraftTool(String name) {
    return demoTool(name) || CodiMemories.TOOL.equals(name) || CodiScheduledAbsences.TOOL.equals(name)
        || CodiDevices.DRAFTS.contains(name);
  }

  /** 학원 기기 읽기(외부 연결도 코디 연결 coord:draft로). 원장 학원의 기기만. */
  Object connectorRead(McpOAuth.Identity identity, String name, JsonNode args) {
    if (!CodiDevices.READS.contains(name) || !identity.scopes().contains(McpOAuth.COORD_DRAFT))
      throw McpOAuth.error(403, "tool_not_granted");
    var owner = identity.principal();
    return deviceRead(owner.forCodiAcademy(access.requireAcademy(owner)), name, args);
  }

  private Object deviceRead(AuthenticatedPrincipal p, String name, JsonNode args) {
    try {
      return CodiDevices.LIST.equals(name) ? devices.list(p) : devices.read(p, args.path("deviceId").asText(null));
    } catch (IllegalArgumentException e) {
      return Map.of("error", e.getMessage());
    } catch (org.springframework.web.server.ResponseStatusException e) {
      return Map.of("error", Objects.toString(e.getReason(), "invalid_request"));
    }
  }

  List<Map<String,Object>> tools(Turn turn, McpOAuth.Identity identity) {
    var available = new ArrayList<>(gateway.tools(identity));
    if (turn != null && !turn.hasDeviceControl() && oauth.scopeAllowed(McpOAuth.DEVICE_CONTROL)) {
      available.add(Map.of("name", DEVICE_CONSENT,
          "description", "LG ThinQ 기기 제어 권한이 없는 상태에서 연결을 요청하면 기기 제어 동의 카드를 표시합니다. 이 도구는 권한을 켜거나 기기를 움직이지 않습니다.",
          "inputSchema", Map.of("type", "object", "properties", Map.of(), "additionalProperties", false),
          "annotations", Map.of("readOnlyHint", true)));
    }
    if (!identity.scopes().contains(McpOAuth.COORD_DRAFT) || ownerDraftInbox.getIfAvailable() == null)
      return available;
    Long academy = turn == null ? access.enabledAcademy(identity.principal()) : Long.valueOf(turn.academy);
    if (academy == null) return available;
    for (String name : List.of(CodiDemoTools.EXAM, CodiDemoTools.PAYMENT, CodiDemoTools.HOMETAX)) {
      if (demo.allowed(name, academy, identity)) available.add(demo.definition(name));
    }
    available.add(CodiMemories.definition());
    available.addAll(CodiDevices.definitions());
    if (canSchedule(identity, academy)) available.add(CodiScheduledAbsences.definition());
    return available;
  }

  Object connectorDraft(McpOAuth.Identity identity, String name, JsonNode args) throws Exception {
    var inbox = ownerDraftInbox.getIfAvailable();
    if (inbox == null || !ownerDraftTool(name) || !identity.scopes().contains(McpOAuth.COORD_DRAFT))
      throw McpOAuth.error(403, "tool_not_granted");
    var owner = identity.principal();
    long academy = access.requireAcademy(owner);
    try (var turn = open(owner, academy, identity.grantId())) {
      var reply = callForModel(turn, name, args).value();
      // 학원 기기 초안은 검사에 걸리면 카드 없이 이유만 돌려준다(대기함에 빈 카드를 두지 않는다).
      if (reply instanceof Map<?, ?> map && map.containsKey("error")) return reply;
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
    if (CodiMemories.TOOL.equals(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer)!=turn || !i.scopes().contains(McpOAuth.COORD_DRAFT))
          throw McpOAuth.error(403, "tool_not_granted");
        var draft=memories.prepare(i.principal(),args);
        propose(turn,name,draft,draft.path("subject").asText()+" · "+draft.path("note").asText());
        return new ToolReply(Map.of("status", "AWAITING_OWNER_BUTTON"), false);
      }
    }
    if (CodiDevices.READS.contains(name) || CodiDevices.DRAFTS.contains(name)) {
      synchronized (turn) {
        if (live.get(turn.bearer) != turn || !i.scopes().contains(McpOAuth.COORD_DRAFT))
          throw McpOAuth.error(403, "tool_not_granted");
        if (CodiDevices.READS.contains(name)) return new ToolReply(deviceRead(i.principal(), name, args), false);
        CodiDevices.Prepared draft;
        try {
          draft = CodiDevices.SAVE.equals(name) ? devices.prepare(i.principal(), args) : devices.prepareAsk(i.principal(), args);
        } catch (IllegalArgumentException e) {
          return new ToolReply(Map.of("error", e.getMessage()), false);
        } catch (org.springframework.web.server.ResponseStatusException e) {
          return new ToolReply(Map.of("error", Objects.toString(e.getReason(), "invalid_request")), false);
        }
        propose(turn, name, draft.args(), draft.summary());
        return new ToolReply(draft.vaultSuggested()
            ? Map.of("status", "AWAITING_OWNER_BUTTON", "vaultSuggested", true,
                "note", "비밀값은 저장하지 않았습니다. 코디 금고(/codi/settings)에 넣도록 권하고, 금고 항목 이름만 vaultItemName에 연결하세요.")
            : Map.of("status", "AWAITING_OWNER_BUTTON"), false);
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

  /** 승인 카드로 넘긴 쓰기 도구의 모델용 결과. 화면에는 나가지 않는다. */
  static Map<String, Object> awaitingOwner(String tool) {
    if (McpGateway.SAVE_PARENT_NOTICE_DRAFT.equals(tool))
      return Map.of("status", "AWAITING_OWNER_BUTTON",
          "note", "사용자가 승인하면 화면에 「카톡으로 보내기」 버튼이 바로 생깁니다. 대시보드로 가라고 안내하지 마세요.");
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
    if (CodiMemories.TOOL.equals(decision.tool())) {
      if (!i.scopes().contains(McpOAuth.COORD_DRAFT)) throw McpOAuth.error(403,"tool_not_granted");
      memories.approve(i.principal(),decision.id(),decision.arguments());
      return Map.of("saved",true);
    }
    if (CodiDevices.DRAFTS.contains(decision.tool())) {
      if (!i.scopes().contains(McpOAuth.COORD_DRAFT)) throw McpOAuth.error(403, "tool_not_granted");
      return CodiDevices.SAVE.equals(decision.tool())
          ? devices.apply(i.principal(), decision.arguments())
          : devices.applyAsk(i.principal(), decision.id(), decision.arguments());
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
