package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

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
  @org.springframework.beans.factory.annotation.Autowired private CodiHomepageDrafts homepages;
  private static final String HOMEPAGE_PHOTO = "academy_homepage_photo";
  public static final String HOMEPAGE_PUBLISH = "academy_homepage_publish";
  @org.springframework.beans.factory.annotation.Autowired private CodiMemories memories;
  static final String PREFIX = "codi-turn.";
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
    private final Set<String> scopes;

    public boolean hasCoordinatorAccess() { return scopes.contains(McpOAuth.COORD_DRAFT); }
    public boolean hasHomepageAccess() { return scopes.contains(McpOAuth.ACADEMY_MANAGE); }
    private final Instant until = clock.instant().plusSeconds(300);
    private final List<Decision> decisions = new ArrayList<>();
    private final Map<Long, McpGateway.MultiImageBlocks> pendingPhotos = new LinkedHashMap<>();
    private final Set<Long> forwarded = new HashSet<>();
    private org.springframework.web.multipart.MultipartFile homepageImage;
    private Long homepageRevision;
    public synchronized Long homepageRevision() { return homepageRevision; }

    private Object trackHomepageEdit(Object result) {
      Object data = result instanceof McpCodiApps.Result card ? card.text() : result;
      if (data instanceof Map<?,?> fields && fields.get("revision") instanceof Number revision)
        homepageRevision = revision.longValue();
      return result;
    }

    private String stagedSlot;
    private Map<String, Object> stagedPhoto;
    private String noticeTable;

    public synchronized void attachHomepageImage(org.springframework.web.multipart.MultipartFile image) {
      this.homepageImage = image;
    }

    public synchronized String noticeTable() { return noticeTable; }

    private Turn(String grant, long owner, long academy, Set<String> scopes) {
      this.scopes = Set.copyOf(scopes);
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
      homepageImage = null;
      stagedPhoto = null;
      pendingPhotos.clear();
      forwarded.clear();
      noticeTable = null;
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

  List<Map<String,Object>> tools(Turn turn, McpOAuth.Identity identity) {
    var available = new ArrayList<>(gateway.tools(identity));
    for (String name : List.of(CodiDemoTools.EXAM, CodiDemoTools.PAYMENT, CodiDemoTools.HOMETAX)) {
      if (demo.allowed(name, turn.academy, identity)) available.add(demo.definition(name));
    }
    synchronized (turn) {
      if (turn.homepageImage != null) {
        available.replaceAll(tool -> {
          if (!HOMEPAGE_PHOTO.equals(tool.get("name"))) return tool;
          var upload = new LinkedHashMap<>(tool);
          upload.put("description", "이번 대화에 첨부한 사진 한 장을 원장이 요청한 홈페이지 작업본 자리에 넣습니다. 공개는 별도 게시 버튼으로 합니다.");
          var annotations = new LinkedHashMap<String,Object>();
          if (tool.get("annotations") instanceof Map<?,?> existing)
            existing.forEach((key, value) -> annotations.put(key.toString(), value));
          annotations.put("readOnlyHint", false);
          upload.put("annotations", annotations);
          return upload;
        });
      }
    }
    if (identity.scopes().contains(McpOAuth.COORD_DRAFT)) available.add(CodiMemories.definition());
    if (canSchedule(identity, turn.academy)) available.add(CodiScheduledAbsences.definition());
    return available;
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
      if (name.startsWith("academy_homepage_")) homepages.requireOwner(i.principal(), turn.academy);
      if (HOMEPAGE_PHOTO.equals(name) && turn.homepageImage != null) {
        String slot = args.path("slot").asText();
        if (turn.stagedPhoto == null) {
          turn.stagedPhoto = homepages.stagePhoto(i.principal(), slot, turn.homepageImage);
          turn.stagedSlot = slot;
        } else if (!slot.equals(turn.stagedSlot)) {
          throw new IllegalArgumentException("사진 한 장의 자리를 다시 바꾸려면 새 요청으로 알려 주세요.");
        }
        return turn.trackHomepageEdit(turn.stagedPhoto);
      }
      if (HOMEPAGE_PUBLISH.equals(name)) return prepareHomepagePublication(turn, i, args);
      // These tools edit only the owner's revisioned working copy.
      if (Set.of("academy_homepage_draft", "academy_homepage_generate", "academy_homepage_design",
          "academy_homepage_undo").contains(name)) return turn.trackHomepageEdit(gateway.execute(i, name, args));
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

  private Object prepareHomepagePublication(Turn turn, McpOAuth.Identity identity, JsonNode args)
      throws Exception {
    if (args.has("confirm_token")) throw McpOAuth.error(403, "use_draft_approval_card");
    var revision = args.required("revision");
    if (!revision.isIntegralNumber() || !revision.canConvertToLong())
      throw new IllegalArgumentException("미리볼 작업본을 다시 열어 주세요.");
    var request = json.createObjectNode().put("revision", revision.longValue());
    if (turn.decisions.stream().noneMatch(d -> HOMEPAGE_PUBLISH.equals(d.tool())
        && d.arguments().path("revision").asLong() == revision.longValue())) {
      Object result = gateway.execute(identity, HOMEPAGE_PUBLISH, request);
      var prepared = json.valueToTree(result instanceof McpCodiApps.Result r ? r.text() : result);
      if (!"needs_confirmation".equals(prepared.path("status").asText())
          || prepared.path("confirm_token").asText("").isBlank())
        throw new IllegalStateException("홈페이지 게시 확인을 준비할 수 없습니다.");
      String summary = "홈페이지 작업본 " + revision.longValue() + " 게시";
      var labels = new LinkedHashSet<String>();
      prepared.path("changeCategories").valueStream().map(JsonNode::asText).forEach(labels::add);
      if (result instanceof McpCodiApps.Result card) {
         json.valueToTree(card.card()).path("changes").valueStream()
            .map(change -> change.path("label").asText("")).filter(label -> !label.isBlank())
            .forEach(labels::add);
      }
      if (!labels.isEmpty()) summary += " · " + String.join(", ", labels);
      propose(turn, HOMEPAGE_PUBLISH, request.deepCopy().put("confirm_token",
          prepared.get("confirm_token").asText()), summary);
    }
    return Map.of("status", "AWAITING_OWNER_BUTTON", "previewUrl", "/tutor/academy/preview");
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
    if (demoTool(decision.tool())) {
      if (!demo.allowed(decision.tool(), academy, i)) throw McpOAuth.error(403, "tool_not_granted");
      if (CodiDemoTools.HOMETAX.equals(decision.tool())) return hometax.queue(i.principal(), academy, decision.id());
      return Map.of("url", oauth.base() + demo.approve(decision.tool(), academy, decision.arguments()));
    }
    definition(i, decision.tool());
    if (decision.tool().startsWith("academy_homepage_")) homepages.requireOwner(i.principal(), academy);
    if (HOMEPAGE_PUBLISH.equals(decision.tool())
        && !decision.arguments().hasNonNull("confirm_token"))
      throw new IllegalStateException("작업본을 다시 열고 새 게시 카드를 확인해 주세요.");
    Object result = gateway.execute(i, decision.tool(), decision.arguments());
    if (HOMEPAGE_PUBLISH.equals(decision.tool())) {
      var receipt = json.valueToTree(result instanceof McpCodiApps.Result r ? r.text() : result);
      if (!"published".equals(receipt.path("status").asText()))
        throw new IllegalStateException("홈페이지 게시 결과를 확인해 주세요.");
      return Map.of("status", "published");
    }
    return result == null ? Map.of() : gateway.redact(json.valueToTree(result));
  }
}
