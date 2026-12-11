package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiBatchAttendance;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkReads;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardGradingService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardLedgerService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiViewCards.View;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/** Bounded, work-only tool loop. Human capabilities live on the server, never in model-provided arguments. */
@Service
public class CodiWorkAgent {
  @org.springframework.beans.factory.annotation.Autowired private CodiChiefCompare sharedReview;

  /** 「새 대화」 뒤 첫 요청에 붙는 사실 한 줄. 앞 대화는 지우지 않고(끝나지 않는 대화) 새 일이 시작됐다는 것만 알린다. */
  static final String NEW_CHAT_NOTE =
      "\n\n[새 대화] 사용자가 화면에서 새 대화를 시작하고 이 요청을 보냈습니다. 앞의 대화는 지난 대화(참고 맥락)이고, 이 요청은 새로 시작한 일입니다.";

  public record Action(String type, String cardId, String choiceId, List<Long> excluded) {
    public Action(String type, String cardId, String choiceId) { this(type, cardId, choiceId, List.of()); }
  }
  /** 원장이 기기 비서 설정에서 붙인 비서 이름(표시 이름만, 앱 패키지는 받지 않는다). slot 1~10은 카드 대상 ASSISTANT_A·B·3~10. */
  public record NamedAssistant(Integer slot, String name) {
    static final int MAX_NAME = 20;
    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}\\u0080-\\u009f]");

    /** 번호 1~10, 앞뒤 공백을 뺀 이름 1~20자, 제어문자 없음. 아니면 버린다(같은 번호는 처음 것만). */
    static List<NamedAssistant> valid(List<NamedAssistant> given) {
      if (given == null) return List.of();
      var bySlot = new TreeMap<Integer, NamedAssistant>();
      for (var a : given) {
        if (a == null || a.slot() == null || a.slot() < 1 || a.slot() > CodiPhoneAction.MAX_ASSISTANTS || a.name() == null) continue;
        String name = a.name().strip();
        if (name.isEmpty() || name.length() > MAX_NAME || CONTROL.matcher(name).find()) continue;
        bySlot.putIfAbsent(a.slot(), new NamedAssistant(a.slot(), name));
      }
      return List.copyOf(bySlot.values());
    }

    /** 휴대폰 카드 대상 값(CodiPhoneAction.App 이름). */
    static String target(int slot) {
      return slot == 1 ? "ASSISTANT_A" : slot == 2 ? "ASSISTANT_B" : "ASSISTANT_" + slot;
    }
  }
  /**
   * alertRef: 「먼저 알리기」 카드 단추(「보강 안내문 만들기」)로 채운 요청이면 화면이 숨겨 붙이는 연결값(ABSENCE_MAKEUP:10-11).
   * 이 대화에서 만든 안내문을 승인·저장하면 그 결석만 해결로 남긴다. 형식이 다르면 버린다.
   */
  /**
   * newChat: 사용자가 화면 메뉴 「새 대화」를 누른 뒤 보내는 첫 요청이면 true. 서버 대화는 하나로 이어지므로(지난 턴이 모델에 그대로 간다),
   * 모델이 앞 대화와 새 일을 구분하도록 사실 한 줄을 붙인다(코디 대화는 이번 턴 맥락 블록, 예전 업무 엔진은 사용자 차례 끝).
   */
  public record Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId, Boolean voiceInput, List<UUID> attachmentSources, Boolean phoneReady, CodiSharedMaterial sharedMaterial, List<Integer> assistantSlots, String brain, List<NamedAssistant> assistants, String alertRef, Boolean newChat) {
    public Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId, Boolean voiceInput,
        List<UUID> attachmentSources, Boolean phoneReady, CodiSharedMaterial sharedMaterial, List<Integer> assistantSlots, String brain,
        List<NamedAssistant> assistants, String alertRef) {
      this(requestId, conversationId, message, action, replyToCardId, voiceInput, attachmentSources, phoneReady,
          sharedMaterial, assistantSlots, brain, assistants, alertRef, null);
    }
    public Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId, Boolean voiceInput,
        List<UUID> attachmentSources, Boolean phoneReady, CodiSharedMaterial sharedMaterial, List<Integer> assistantSlots, String brain,
        List<NamedAssistant> assistants) {
      this(requestId, conversationId, message, action, replyToCardId, voiceInput, attachmentSources, phoneReady,
          sharedMaterial, assistantSlots, brain, assistants, null);
    }
    public Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId, Boolean voiceInput,
        List<UUID> attachmentSources, Boolean phoneReady, CodiSharedMaterial sharedMaterial, List<Integer> assistantSlots, String brain) {
      this(requestId, conversationId, message, action, replyToCardId, voiceInput, attachmentSources, phoneReady,
          sharedMaterial, assistantSlots, brain, null);
    }
    public Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId, Boolean voiceInput,
        List<UUID> attachmentSources, Boolean phoneReady, CodiSharedMaterial sharedMaterial, List<Integer> assistantSlots) {
      this(requestId, conversationId, message, action, replyToCardId, voiceInput, attachmentSources, phoneReady,
          sharedMaterial, assistantSlots, null);
    }

    public Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId, Boolean voiceInput,
        List<UUID> attachmentSources, Boolean phoneReady, CodiSharedMaterial sharedMaterial) {
      this(requestId,conversationId,message,action,replyToCardId,voiceInput,attachmentSources,phoneReady,sharedMaterial,List.of());
    }

    /** 칸 번호 → 원장이 붙인 이름(이름 있는 비서만). 위임 카드 문구에 쓴다. */
    Map<Integer, String> assistantNameMap() {
      var names = new TreeMap<Integer, String>();
      for (var a : assistants) names.put(a.slot(), a.name());
      return java.util.Collections.unmodifiableMap(names);
    }

    /** 「새 대화」 뒤 첫 요청이면 모델에 알리는 사실 한 줄(코디 대화는 이번 턴 맥락 블록, 예전 업무 엔진은 사용자 차례 끝. 둘 다 캐시 경계 뒤). 아니면 빈 글. */
    String newChatNote() {
      return Boolean.TRUE.equals(newChat) ? NEW_CHAT_NOTE : "";
    }

    /** 휴대폰에 등록한 다른 비서 앱을 사용자가 붙인 이름과 카드 대상으로 알린다. 이름이 없는 비서는 「이름 없음」. */
    String assistantsNote() {
      var names = new TreeMap<Integer, String>();
      for (int slot : assistantSlots) names.put(slot, "이름 없음");
      for (var a : assistants) names.put(a.slot(), "「" + a.name() + "」");
      if (names.isEmpty()) return "";
      var lines = new StringJoiner(", ", "\n" + CodiPhoneAction.ASSISTANTS_LABEL + " ", "");
      names.forEach((slot, name) -> lines.add(name + "=" + NamedAssistant.target(slot)));
      return lines.toString();
    }
    public Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId, Boolean voiceInput, List<UUID> attachmentSources, Boolean phoneReady) {
      this(requestId, conversationId, message, action, replyToCardId, voiceInput, attachmentSources, phoneReady, null);
    }
    public Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId, Boolean voiceInput, List<UUID> attachmentSources) {
      this(requestId, conversationId, message, action, replyToCardId, voiceInput, attachmentSources, false);
    }
    public Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId, Boolean voiceInput) {
      this(requestId, conversationId, message, action, replyToCardId, voiceInput, List.of());
    }
    public Request {
      brain = brain == null ? "auto" : brain;
      if (!Set.of("auto", "claude", "chatgpt").contains(brain))
        throw new IllegalArgumentException("지원하지 않는 모델입니다.");
      assistantSlots = assistantSlots == null ? List.of() : assistantSlots.stream()
          .filter(n -> n != null && n >= 1 && n <= CodiPhoneAction.MAX_ASSISTANTS).distinct().sorted().toList();
      assistants = NamedAssistant.valid(assistants);
      attachmentSources = attachmentSources == null ? List.of() : java.util.Collections.unmodifiableList(new ArrayList<>(attachmentSources));
      voiceInput = Boolean.TRUE.equals(voiceInput);
      phoneReady = Boolean.TRUE.equals(phoneReady);
      newChat = Boolean.TRUE.equals(newChat);
      alertRef = CodiProactiveAlerts.refIds(alertRef).isEmpty() ? null : alertRef;
    }
    public Request(UUID requestId, UUID conversationId, String message, Action action, String replyToCardId) {
      this(requestId, conversationId, message, action, replyToCardId, false);
    }
    // Spring MVC can format request bodies for diagnostics before the privacy check runs.
    @Override public String toString() { return "CodiWorkAgent.Request"; }
    public Request(UUID requestId, UUID conversationId, String message, Action action) {
      this(requestId, conversationId, message, action, null);
    }
  }
  public record Choice(String id, String label) {}
  /** previous: 자동 저장 기억(MEMORY_SAVED)이 기존 카드를 갱신했을 때 이전 값 {category,subject,note}. [취소]가 이 값으로 되돌린다. */
  public record Card(String id, String type, String summary, List<Choice> choices, String status, boolean undoable,
      List<CodiBatchAttendance.Row> rows, Map<String, String> phone, Map<String, String> previous) {
    Card(String id, String type, String summary, List<Choice> choices, String status, boolean undoable,
        List<CodiBatchAttendance.Row> rows, Map<String, String> phone) {
      this(id, type, summary, choices, status, undoable, rows, phone, null);
    }
    Card(String id, String type, String summary, List<Choice> choices, String status, boolean undoable,
        List<CodiBatchAttendance.Row> rows) {
      this(id, type, summary, choices, status, undoable, rows, null);
    }
    Card(String id, String type, String summary, List<Choice> choices, String status, boolean undoable) {
      this(id, type, summary, choices, status, undoable, List.of());
    }
  }
  /**
   * suggestions: 입력창 위 다음 지시 추천(누르면 입력창만 채움). 방금 받은 답에만 붙고 저장하지 않는다.
   * compacted: 이 답을 만들기 전에 이전 대화를 요약으로 정리했다(화면의 작은 「이전 대화를 정리했어요」 표시).
   */
  public record Answer(UUID conversationId, String message, List<Card> cards, Long monthlyConfirmed, String model, CodiMessages.Usage usage, List<CodiToolActivity.Step> tools, List<View> views, List<String> suggestions, boolean compacted) {
    public Answer {
      suggestions = suggestions == null ? List.of() : List.copyOf(suggestions);
    }
    public Answer(UUID conversationId, String message, List<Card> cards, Long monthlyConfirmed, String model, CodiMessages.Usage usage, List<CodiToolActivity.Step> tools, List<View> views, List<String> suggestions) {
      this(conversationId,message,cards,monthlyConfirmed,model,usage,tools,views,suggestions,false);
    }
    public Answer(UUID conversationId, String message, List<Card> cards, Long monthlyConfirmed, String model, CodiMessages.Usage usage, List<CodiToolActivity.Step> tools, List<View> views) {
      this(conversationId,message,cards,monthlyConfirmed,model,usage,tools,views,List.of());
    }
    public Answer(UUID conversationId, String message, List<Card> cards, Long monthlyConfirmed, String model, CodiMessages.Usage usage, List<CodiToolActivity.Step> tools) {
      this(conversationId,message,cards,monthlyConfirmed,model,usage,tools,List.of());
    }
    public Answer(UUID conversationId, String message, List<Card> cards, Long monthlyConfirmed, String model, CodiMessages.Usage usage) {
      this(conversationId,message,cards,monthlyConfirmed,model,usage,List.of());
    }
    public Answer(UUID conversationId, String message, List<Card> cards, Long monthlyConfirmed, String model) {
      this(conversationId, message, cards, monthlyConfirmed, model, null);
    }
    public Answer(UUID conversationId, String message, List<Card> cards, Long monthlyConfirmed) {
      this(conversationId,message,cards,monthlyConfirmed,null);
    }
  }
  public record RestoredTurn(String question, String reply, List<Card> cards, String model, List<CodiToolActivity.Step> tools, List<View> views, String requestId, List<UUID> attachmentSources) {
    RestoredTurn(String question, String reply, List<Card> cards, String model, List<CodiToolActivity.Step> tools, List<View> views) { this(question,reply,cards,model,tools,views,null,List.of()); }
    RestoredTurn(String question,String reply,List<Card> cards,String model,List<CodiToolActivity.Step> tools) { this(question,reply,cards,model,tools,List.of()); }
    RestoredTurn(String question, String reply, List<Card> cards, String model) { this(question,reply,cards,model,List.of()); }
  }
  public record RestoredConversation(UUID conversationId, List<RestoredTurn> turns) {}
  private static final DateTimeFormatter CARD_TIME = DateTimeFormatter.ofPattern("M월 d일 a h:mm", Locale.KOREAN);
  private record Scope(Long user, String role, Long academy, boolean codiApp) {}
  private record Cached(Request request, String photoDigest, Answer answer) {}
  private record Student(long id, String ref) {}
  private static final Duration CARD_LIFETIME = Duration.ofMinutes(30);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  // Model prose is not an execution receipt. Conservatively suppress completion claims without a verified tool result.
  private static final Pattern UNVERIFIED_COMPLETION = Pattern.compile(
      "(?:기록|저장|취소|발송|전송|처리|승인|반영|등록|삭제)[^\\n.!?]{0,8}(?:했|됐|되었|완료|두었|놓았|드렸)"
          + "|(?:기록됨|저장됨|취소됨|보냈습니다)|\\b(?:saved|recorded|sent|completed|deleted)\\b", Pattern.CASE_INSENSITIVE);
  private static final Pattern GRADING_COMMAND = Pattern.compile(
      "^([\\p{L}0-9·._ -]{1,50}?)\\s+(?:학생\\s+)?(?:답안\\s+)?채점(?:해서\\s*저장(?:해\\s*줘)?|해\\s*줘|해\\s*주세요)?"
          + "(?:\\s+(?:시험코드|내신)\\s*[:：]?\\s*([A-Za-z0-9_-]{1,100}))?[.!]?$");
  // "태은 문제지와 답안이다 채점하고 결과를 알려 줘"처럼 문장으로 말해도 첫 단어를 학생 이름으로 본다.
  private static final Pattern LOOSE_GRADING_COMMAND = Pattern.compile("^([\\p{L}0-9·._-]{1,20})\\s+.*채점");
  private static final Duration PHOTO_TTL = Duration.ofMinutes(5);
  private static final int MAX_PENDING_PHOTO_REQUESTS = 16;
  private final ParentNoticeService notices;
  private final DashboardAttendanceService attendance;
  private final CodiAgentModel model;
  private final AssistantModelBudget budget;
  private final DashboardGradingService grading;
  private final CodiGradingVision.Model vision;
  private final DashboardLedgerService ledger;
  private final CodiWorkReads reads;
  private final CodiBatchAttendance batches;
  private final Map<Context, PendingGrading> pendingPhotos = new LinkedHashMap<>();
  private final Map<UUID, Context> contexts = new LinkedHashMap<>(32, .75f, true);

  public CodiWorkAgent(ParentNoticeService notices, DashboardAttendanceService attendance,
      CodiAgentModel model, AssistantModelBudget budget, DashboardGradingService grading, CodiGradingVision.Model vision,
      DashboardLedgerService ledger, CodiWorkReads reads, CodiBatchAttendance batches) {
    this.batches = batches;
    this.notices = notices; this.attendance = attendance; this.model = model; this.budget = budget;
    this.grading = grading;
    this.vision = vision;
    this.ledger = ledger;
    this.reads = reads;
  }

  /** 먼저 알리기(보강 알림 해결 기록). 생성자를 늘리지 않으려고 따로 받는다. 없으면 기록하지 않는다. */
  private ObjectProvider<CodiProactiveAlerts> proactiveAlerts;

  @Autowired(required = false)
  void proactiveAlerts(ObjectProvider<CodiProactiveAlerts> proactiveAlerts) {
    this.proactiveAlerts = proactiveAlerts;
  }

  /**
   * 저장한 안내문이 알림의 「보강 안내문 만들기」에서 시작됐으면 그 결석만 해결로 남긴다.
   * 연결 없는 안내문(「보강」이 들어간 일반 공지 포함)은 아무 결석도 해결하지 않는다. 실패해도 저장 결과는 그대로다.
   */
  void resolveAbsenceAlert(AuthenticatedPrincipal p, Long academy, List<Long> absenceIds) {
    var alerts = proactiveAlerts == null ? null : proactiveAlerts.getIfAvailable();
    if (alerts == null || academy == null || absenceIds == null || absenceIds.isEmpty()) return;
    try {
      alerts.resolveByNotice(p, academy, absenceIds);
    } catch (RuntimeException ignored) {
      // 알림 해결 기록은 부가 기능이다. 안내문 저장은 이미 끝났다.
    }
  }
  private static final class Context {
    String summary = "";
    final Set<UUID> archived = new HashSet<>();
    final Scope scope;
    volatile Instant expires = Instant.now().plus(CodiLimits.MEMORY);
    final Deque<List<CodiAgentModel.Turn>> history = new ArrayDeque<>();
    final Map<UUID, Cached> responses = new LinkedHashMap<>();
    final Map<String, Draft> drafts = new LinkedHashMap<>();
    ChoiceGate choice;
    BatchProgress batch;
    /** 이번 요청을 보낸 기기에서 휴대폰 조작을 쓸 수 있는지(요청마다 기기가 알려 준다). */
    String ownerRequest;
    boolean phoneReady;
    /** 이번 요청을 보낸 기기에서 원장이 붙인 비서 이름(칸 번호 → 이름). */
    Map<Integer, String> assistantNames = Map.of();
    /** 「보강 안내문 만들기」로 시작한 대화면 그 결석 id. 이 대화의 안내문 초안에 붙고, 승인·저장하면 비운다. */
    List<Long> absenceLink = List.of();
    final Map<Long, Student> verified = new LinkedHashMap<>();
    final Set<Long> rosterIds = new LinkedHashSet<>();
    final List<String> missing = new ArrayList<>();
    Student selected;
    Long business;
    String businessLabel;
    String pending;
    AssistantCommandParser.AttendanceCommand attendanceCommand;
    boolean gradingChoice;
    boolean awaitingAttachmentTask;
    boolean attachmentReviewed;
    Context(Scope scope) { this.scope = scope; }
  }
  private static final class BatchProgress {
    final SpokenAttendanceBatch command;
    final Map<Long, CodiBatchAttendance.Entry> entries = new LinkedHashMap<>();
    Set<Long> roster;
    int index;
    BatchProgress(SpokenAttendanceBatch command) { this.command = command; }
  }
  private record PendingGrading(CodiGradingPhotos photos, String query, String examCode, UUID requestId, Instant expires) {}

  private record ChoiceGate(String id, String type, Map<String, Object> values, List<Choice> choices) {}
  private static final class Draft {
    final String id = UUID.randomUUID().toString();
    final Instant approveUntil = Instant.now().plus(CARD_LIFETIME);
    final String kind, summary;
    final DashboardAttendanceService.Decision decision;
    final ParentNoticeService.Request notice;
    final DashboardGradingService.Plan gradingPlan;
    final DashboardLedgerService.Plan ledgerPlan;
    List<CodiBatchAttendance.Row> rows = List.of();
    /** 안내문 초안이 「보강 안내문 만들기」에서 시작됐으면 그 결석 id(승인·저장 때 이것만 해결로 남긴다). */
    List<Long> absenceIds = List.of();
    Answer receipt;
    Draft(String kind, String summary, DashboardAttendanceService.Decision decision, ParentNoticeService.Request notice) {
      this.kind = kind; this.summary = summary; this.decision = decision; this.notice = notice;
      this.gradingPlan = null;
      this.ledgerPlan = null;
    }
    Draft(DashboardGradingService.Plan plan) {
      this.kind = "GRADING";
      this.summary = plan.summary();
      this.decision = null;
      this.notice = null;
      this.gradingPlan = plan;
      this.ledgerPlan = null;
    }
    Draft(DashboardLedgerService.Preview preview) {
      this.kind = "TUITION";
      this.summary = preview.summary();
      this.decision = null;
      this.notice = null;
      this.gradingPlan = null;
      this.ledgerPlan = preview.plan();
    }
  }
  private record Outcome(String message, List<Card> cards, Long usage, Map<String, Object> data, boolean stop) {}

  public Answer send(AuthenticatedPrincipal principal, Request request) {
    return send(principal, request, null);
  }


  Answer send(AuthenticatedPrincipal principal, Request request, CodiGradingPhotos photos) {
    return sendWithScope(principal, notices.ownerAcademyId(principal), attachmentRequest(request, photos), photos);
  }

  Answer sendInAcademy(AuthenticatedPrincipal actor, long academy, Request request, CodiGradingPhotos photos) {
    return sendWithScope(actor.forCodiAcademy(academy), academy, attachmentRequest(request, photos), photos);
  }

  private static Request attachmentRequest(Request request, CodiGradingPhotos photos) {
    if (photos != null && request != null && request.sharedMaterial() == null && request.action() == null && request.message() == null)
      return new Request(request.requestId(), request.conversationId(), "", null, request.replyToCardId(), request.voiceInput(), request.attachmentSources());
    return request;
  }

  private record RecentConversation(UUID token, Context context, Instant expires) {}

  /** Snapshot the index before taking conversation locks (send may take them in the other order). */
  List<RestoredConversation> resume(AuthenticatedPrincipal actor, long academy) {
    var owner = actor.forCodiAcademy(academy);
    var scope = new Scope(actor.userId(), actor.role(), academy, true);
    var entries = new ArrayList<RecentConversation>();
    synchronized (this) {
      expireConversations();
      contexts.forEach((id, c) -> {
        if (scope.equals(c.scope)) entries.add(new RecentConversation(id, c, c.expires));
      });
    }
    var conversations = new ArrayList<RestoredConversation>();
    // Older conversations contribute actionable cards only. Continue typing in the most recent one.
    entries.sort(Comparator.comparing(RecentConversation::expires));
    for (var entry : entries) {
      var c = entry.context();
      synchronized (c) {
        if (!c.expires.isAfter(Instant.now())) continue;
        var draft = c.pending == null ? null : c.drafts.get(c.pending);
        boolean live = draft != null && draft.approveUntil.isAfter(Instant.now()) && draft.receipt == null
            && (draft.decision == null || attendance.awaitingApproval(owner, draft.decision));
        var turns = new ArrayList<RestoredTurn>();
        for (var cached : c.responses.values()) {
          var answer = cached.answer();
          var cards = answer.cards().stream().filter(card ->
              live && card.id().equals(c.pending) && "review_required".equals(card.status())
              || c.choice != null && card.id().equals(c.choice.id()) && "choice_required".equals(card.status())).toList();
          if (cards.isEmpty() && entry != entries.getLast()) continue;
          // A previous preview must never reappear as an approval prompt after discard or completion.
          boolean oldPrompt = cards.isEmpty() && answer.cards().stream().anyMatch(card ->
              "review_required".equals(card.status()) || "choice_required".equals(card.status()));
          var reply = oldPrompt ? null : answer.message();
          var question = cached.photoDigest() == null || cached.request().sharedMaterial() != null ? cached.request().message() : "사진 채점 요청";
          var sources = cached.request().sharedMaterial() != null && CodiSharedMaterial.IMAGE.equals(question)
              ? Collections.<UUID>singletonList(null) : cached.request().attachmentSources();
          if (question != null || reply != null || !cards.isEmpty()) turns.add(new RestoredTurn(question, reply, cards, reply == null ? null : answer.model(), List.of(), List.of(), cached.request().requestId().toString(), sources));
        }
        if (!turns.isEmpty()) conversations.add(new RestoredConversation(entry.token(), turns));
      }
    }
    return conversations;
  }

  private Answer sendWithScope(AuthenticatedPrincipal principal, Long academy, Request request, CodiGradingPhotos photos) {
    if (request == null || request.requestId() == null) throw bad("새 요청 ID를 확인해 주세요.");
    if ((request.action() == null) == (request.message() == null)) throw bad("메시지 또는 버튼 행동 하나만 보내 주세요.");
    if (request.sharedMaterial() != null) request.sharedMaterial().validate(request, photos != null);
    CodiChatPrivacy.rejectMobileNumber(request.message());
    if (request.message() != null && ((photos == null && request.message().isBlank())
        || AssistantIntentAnalyzer.containsContact(request.message())
        || request.message().matches("(?s).*\\d{6}[- ]?[1-8]\\d{6}.*"))) throw bad("연락처·개인 식별 정보를 빼고 입력해 주세요.");
    if (photos != null && request.message() == null) throw bad("사진은 새 채점 요청에 첨부해 주세요.");
    String photoDigest = photos == null ? null : photos.digest();
    Scope scope = new Scope(principal.userId(), principal.role(), academy, principal.codiAcademyId() != null);
    UUID token = request.conversationId() == null ? request.requestId() : request.conversationId();
    Context context = context(token, scope, request.conversationId() == null && request.action() == null);
    synchronized (context) {
      Cached previous = context.responses.get(request.requestId());
      if (previous != null) {
        if (!previous.request().equals(request) || !Objects.equals(previous.photoDigest(), photoDigest)) {
          throw conflict("같은 요청 ID의 내용이 달라졌습니다.");
        }
        String receiptId = request.action() == null ? null : request.action().cardId();
        if (receiptId == null && previous.answer().cards().size() == 1 && previous.answer().cards().getFirst().undoable()) {
          receiptId = previous.answer().cards().getFirst().id();
        }
        Draft receipt = context.drafts.get(receiptId);
        if (previous.answer().cards().stream().anyMatch(card -> "review_required".equals(card.status())
            && (!context.drafts.containsKey(card.id()) || !context.drafts.get(card.id()).approveUntil.isAfter(Instant.now()))))
          throw conflict("초안이 만료됐습니다. 다시 요청해 주세요.");
        return receipt != null && receipt.receipt != null ? receipt.receipt : previous.answer();
      }
      if (context.archived.contains(request.requestId())) throw conflict("이미 처리한 요청입니다.");
      if (context.responses.size() >= 64) {
        var oldest = context.responses.keySet().iterator().next();
        context.archived.add(oldest);
        context.responses.remove(oldest);
      }
      if (request.sharedMaterial() != null) {
        var share = request.sharedMaterial();
        var peer = context.responses.get(share.peerRequestId());
        String peerText = peer != null && share.peerLabel().equals(peer.answer().model()) ? peer.request().message() : null;
        String report;
        if (photos == null) {
          report = share.review(request.message(), peerText, sharedReview);
        } else {
          if (!budget.tryAcquireCodi(principal.userId())) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "AI 사용 한도에 도달했습니다.");
          report = reads.maskAttachmentText(principal, vision.describe(photos, CodiSharedMaterial.DESCRIBE_IMAGE).text());
        }
        var answer = new Answer(token, report, List.of(), null, share.modelLabel());
        var entry = CodiSharedMaterial.history(request.message(), report, share.modelLabel());
        return rememberGroup(context, request, answer, List.of(CodiAgentModel.Turn.text("user", entry.question()),
            CodiAgentModel.Turn.text("assistant", entry.answer())), photoDigest);
      }
      if (photos == null && request.action() == null && (context.awaitingAttachmentTask
          || context.attachmentReviewed && GRADING_COMMAND.matcher(request.message().strip()).matches())) {
        var waiting = photoChoice(context);
        if (waiting == null) {
          context.awaitingAttachmentTask = false;
          context.attachmentReviewed = false;
          throw conflict("첨부가 만료됐습니다. 다시 올려 주세요.");
        }
        return attachment(principal, context, token, request, waiting.photos(), null);
      }
      if (photos != null) return attachment(principal, context, token, request, photos, photos.digest());
      String userText = request.message();
      Action action = request.action();
      context.ownerRequest = request.message();
      context.phoneReady = Boolean.TRUE.equals(request.phoneReady());
      context.assistantNames = request.assistantNameMap();
      if (request.alertRef() != null) context.absenceLink = CodiProactiveAlerts.refIds(request.alertRef());
      ShortReply reply = ShortReply.from(userText);
      if (reply != null && request.replyToCardId() != null) {
        String current = context.choice != null ? context.choice.id() : Objects.toString(context.pending, "");
        if (!current.equals(request.replyToCardId())) throw conflict("확인할 카드가 바뀌었습니다. 대화를 다시 열어 주세요.");
      }
      if (reply != null && context.choice != null) {
        var gate = context.choice;
        if (reply == ShortReply.NO) return cancelSelection(context, token, request);
        if (gate.choices().size() > 1) {
          String message = "아래 후보 중 하나를 골라 주세요.";
          var card = new Card(gate.id(), gate.type(), message, gate.choices(), "choice_required", false);
          return remember(context, request, new Answer(token, message, List.of(card), null));
        }
        action = new Action(gate.type(), gate.id(), gate.choices().getFirst().id());
      } else if (reply != null && context.pending != null) {
        var pending = context.drafts.get(context.pending);
        if (reply == ShortReply.YES && CodiBatchAttendance.KIND.equals(pending.kind)) {
          var card = new Card(pending.id, pending.kind, pending.summary, List.of(), "review_required", false, pending.rows);
          return remember(context, request, new Answer(token, "카드에서 모두 기록 승인을 눌러 주세요.", List.of(card), null));
        }
        action = new Action(reply == ShortReply.YES ? "APPROVE" : "DISCARD", context.pending, null);
      } else if (reply == ShortReply.NO && context.selected != null) {
        return cancelSelection(context, token, request);
      }
      if (context.gradingChoice && action != null && ("SELECT_STUDENT".equals(action.type()) || "SELECT_BUSINESS".equals(action.type()))) {
        return continueGrading(principal, context, token, request, action);
      }
      String forced = null;
      if (action != null) {
        if (action.cardId() == null || action.cardId().length() > 100) throw bad("카드를 확인해 주세요.");
        switch (action.type() == null ? "" : action.type()) {
          case "SELECT_STUDENT", "SELECT_BUSINESS" -> {
            ChoiceGate gate = context.choice;
            if (gate == null || !gate.id().equals(action.cardId()) || !gate.type().equals(action.type())
                || action.choiceId() == null || !gate.values().containsKey(action.choiceId())) throw conflict("후보가 만료됐습니다. 다시 찾아 주세요.");
            String choiceId = action.choiceId();
            if (context.batch != null) {
              Object choice = gate.values().get(choiceId);
              if (choice instanceof Student student) context.selected = student;
              else context.business = (Long) choice;
              context.choice = null;
              return resolveBatch(principal, context, token, request);
            }
            if (context.attendanceCommand != null) {
              Student previousStudent = context.selected;
              Long previousBusiness = context.business;
              String previousLabel = context.businessLabel;
              Object choice = gate.values().get(action.choiceId());
              context.choice = null;
              try {
                if (choice instanceof Student student) {
                  context.selected = student;
                } else {
                  context.business = (Long) choice;
                  context.businessLabel = gate.choices().stream().filter(c -> c.id().equals(choiceId))
                      .findFirst().orElseThrow().label();
                }
                return ruleAttendance(principal, context, token, request);
              } catch (RuntimeException failure) {
                context.selected = previousStudent;
                context.business = previousBusiness;
                context.businessLabel = previousLabel;
                context.choice = gate;
                throw failure;
              }
            }
            Object value = gate.values().get(action.choiceId());
            if (value instanceof Student student) {
              context.selected = student;
              context.verified.put(student.id(), student);
            }
            else context.business = (Long) value;
            String label = gate.choices().stream().filter(c -> c.id().equals(choiceId)).findFirst().orElseThrow().label();
            if (!(value instanceof Student)) context.businessLabel = label;
            context.choice = null;
            userText = "사용자가 후보 버튼으로 선택했습니다: " + label
                + (value instanceof Student student ? ", studentId=" + student.id() : ", businessId=" + ((Long) value));
          }
          case "APPROVE", "UNDO" -> {
            Draft draft = context.drafts.get(action.cardId());
            if (draft == null) throw conflict("초안을 찾을 수 없습니다. 다시 요청해 주세요.");
            if ("APPROVE".equals(action.type())) {
              if (draft.receipt != null) return remember(context, request, draft.receipt);
              if (!draft.approveUntil.isAfter(Instant.now())) throw conflict("초안이 만료됐습니다. 다시 요청해 주세요.");
              if (!draft.id.equals(context.pending)) throw conflict("새 요청으로 바뀐 초안은 승인할 수 없습니다.");
              if (draft.gradingPlan != null) {
                var receipt = grading.confirm(principal, draft.gradingPlan);
                String message = receipt.reused()
                    ? "같은 채점 사건이 학생부에 이미 있습니다. 새 기록을 만들지 않았습니다."
                    : "승인한 채점을 학생부에 저장했습니다.";
                var card = new Card(draft.id, draft.kind, draft.summary, List.of(),
                    receipt.reused() ? "ALREADY_RECORDED" : "completed", false);
                draft.receipt = new Answer(token, message, List.of(card), null);
                context.pending = null;
                return remember(context, request, draft.receipt);
              }
              forced = "f2r_confirm";
            } else {
              if (!("ATTENDANCE".equals(draft.kind) || CodiBatchAttendance.KIND.equals(draft.kind)) || draft.receipt == null) throw conflict("취소할 출결 기록이 없습니다.");
              forced = "f2r_undo";
            }
            if ("ATTENDANCE".equals(draft.kind) || CodiBatchAttendance.KIND.equals(draft.kind)) {
              var result = execute(principal, context, token, action,
                  CodiAgentModel.Part.call("button", forced, Map.of("draftId", draft.id)));
              return remember(context, request, new Answer(token, result.message(), result.cards(), result.usage()));
            }
            userText = "서버 확인 사용자 버튼 행동: " + action.type() + ", draftId=" + draft.id;
          }
          case "DISCARD" -> {
            if (!Objects.equals(context.pending, action.cardId())) throw conflict("초안이 만료됐습니다.");
            context.pending = null;
            return remember(context, request, new Answer(token, "초안을 취소했습니다. 기록하지 않았습니다.", List.of(), null));
          }
          default -> throw bad("지원하지 않는 버튼 행동입니다.");
        }
      } else if (reply != ShortReply.YES || context.selected == null) {
        clearPhotoChoice(context);
        context.pending = null;
        context.choice = null;
        context.selected = null;
        // A new task cannot silently inherit another business from an earlier task.
        context.business = null;
        context.businessLabel = null;
        context.verified.clear();
        context.rosterIds.clear();
        context.missing.clear();
        context.attendanceCommand = null;
        var batch = SpokenAttendanceBatch.parse(userText);
        context.batch = batch == null ? null : new BatchProgress(batch);
        if (context.batch != null) return resolveBatch(principal, context, token, request);
        context.attendanceCommand = AssistantCommandParser.spokenAttendance(userText);
        if (context.attendanceCommand != null) return ruleAttendance(principal, context, token, request);
      }
      List<CodiAgentModel.Turn> messages = new ArrayList<>();
      if (!context.summary.isEmpty()) {
        messages.add(CodiAgentModel.Turn.text("user", "앞선 대화의 참고 요약"));
        messages.add(CodiAgentModel.Turn.text("assistant", context.summary));
      }
      context.history.forEach(messages::addAll);
      int prefix = messages.size() - 1;
      int start = messages.size();
      messages.add(CodiAgentModel.Turn.text("user", userText + request.newChatNote()
          + CodiPhoneAction.readinessNote(context.phoneReady) + request.assistantsNote()));
      model.requireAvailable();
      boolean askedForResult = false;
      long deadline = System.nanoTime() + Duration.ofSeconds(210).toNanos();
      while (System.nanoTime() < deadline) {
        if (!budget.tryAcquireCodi(principal.userId())) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "학원 업무 AI 사용 한도에 도달했습니다.");
        List<CodiAgentModel.Part> parts = model.workReply(List.copyOf(messages), prefix, forced);
        if (parts == null || parts.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI 답변을 확인하지 못했습니다.");
        var calls = parts.stream().filter(p -> "tool_use".equals(p.type())).toList();
        if (calls.size() > 1 && (forced != null || calls.stream().anyMatch(call ->
            "f2r_confirm".equals(call.name()) || "f2r_undo".equals(call.name()))))
          throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "확정과 취소는 해당 승인 버튼 한 건씩 처리합니다.");
        if (calls.isEmpty()) {
          if (forced != null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "승인한 업무 도구가 응답하지 않았습니다. 같은 버튼으로 다시 확인해 주세요.");
          String text = parts.stream().filter(p -> "text".equals(p.type())).map(CodiAgentModel.Part::text)
              .filter(Objects::nonNull).reduce((a, b) -> a + "\n" + b).orElse("");
          if (text.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "답변을 확인하지 못했습니다.");
          if (!askedForResult && promisesLookup(text)) {
            askedForResult = true;
            messages.add(CodiAgentModel.Turn.text("assistant", text));
            messages.add(CodiAgentModel.Turn.text("user", RESULT_NOW));
            continue;
          }
          String message = UNVERIFIED_COMPLETION.matcher(text).find()
              ? "도구로 확인한 기록 변경이 없습니다. 업무를 요청하면 초안을 보여 드리고 승인받겠습니다."
              : text;
          messages.add(CodiAgentModel.Turn.text("assistant", message));
          return complete(context, request, token, messages, start, parts.getFirst().model(), new Outcome(message, List.of(), null, Map.of(), true));
        }
        var ids = new java.util.HashSet<String>();
        for (var call : calls) {
          if (call.id() == null || call.id().isBlank() || !ids.add(call.id()) || call.input() == null
              || JSON.writeValueAsString(call.input()).length() > 6000) throw bad("도구 요청을 확인해 주세요.");
        }
        messages.add(new CodiAgentModel.Turn("assistant", parts.stream()
            .filter(part -> part.thought() != null || "tool_use".equals(part.type())).toList()));
        var results = new ArrayList<CodiAgentModel.Part>();
        Outcome terminal = null;
        for (var call : calls) {
          if (terminal != null) {
            results.add(CodiAgentModel.Part.result(call.id(), "사용자 확인 후 계속합니다.", true));
            continue;
          }
          Outcome outcome;
          try {
            outcome = execute(principal, context, token, action, call);
          } catch (ResponseStatusException | IllegalArgumentException | IllegalStateException | AccessDeniedException error) {
            outcome = rejectedTool(context, error);
          }
          results.add(CodiAgentModel.Part.result(call.id(), JSON.writeValueAsString(outcome.data()), outcome.data().containsKey("error")));
          if (outcome.stop() && (calls.size() == 1 || !outcome.cards().isEmpty())) terminal = outcome;
        }
        messages.add(new CodiAgentModel.Turn("user", results));
        if (terminal != null) {
          messages.add(CodiAgentModel.Turn.text("assistant", terminal.message()));
          return complete(context, request, token, messages, start, parts.getFirst().model(), terminal);
        }
        forced = null;
      }
      throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "도구 응답 시간이 초과되었습니다. 다시 확인해 주세요.");
    }
  }

  static final String RESULT_NOW = "지금 바로 확인해서 결과로 답하세요";
  private static final Pattern LOOKUP_PROMISE = Pattern.compile(
      "(?:(?:확인|조회)\\s*(?:해\\s*(?:보|드리))?하?겠습니다|다시\\s*확인|잠시만요)[.!…\\s]*$");
  static boolean promisesLookup(String reply) { return LOOKUP_PROMISE.matcher(reply).find(); }

  private enum ShortReply {
    YES, NO;

    static ShortReply from(String message) {
      if (message == null) return null;
      return switch (message.strip().replaceFirst("[.!。！]+$", "")) {
        case "맞다", "맞아", "맞아요", "네", "응", "예", "그래" -> YES;
        case "아니", "아니요", "아니오", "아냐", "취소" -> NO;
        default -> null;
      };
    }
  }

  private Answer cancelSelection(Context context, UUID token, Request request) {
    clearPhotoChoice(context);
    context.choice = null;
    context.selected = null;
    context.attendanceCommand = null;
    context.batch = null;
    context.verified.clear();
    return remember(context, request, new Answer(token, "선택을 취소했습니다. 다시 요청해 주세요.", List.of(), null));
  }

  private Outcome execute(AuthenticatedPrincipal p, Context c, UUID token, Action action, CodiAgentModel.Part call) {
    Map<String, Object> args = call.input();
    return switch (call.name()) {
      case "f2r_student_search" -> search(p, c, field(args, "query", 100));
      case "f2r_attendance_check", "f2r_student_book", "f2r_class_list", "f2r_grading_pending" -> {
        if (c.scope.academy() == null) throw new AccessDeniedException("학원 연결을 확인해 주세요.");
        var scoped = p.forCodiAcademy(c.scope.academy());
        Long studentId = args.containsKey("studentId") ? number(args.get("studentId")) : null;
        if (c.choice != null || (studentId != null && (c.selected == null || c.selected.id() != studentId))) {
          throw conflict("학생 후보를 먼저 직접 선택해 주세요.");
        }
        if (c.business == null) {
          var choices = ledger.businesses(scoped, c.scope.academy());
          if (choices.isEmpty()) throw new AccessDeniedException("연결된 사업체가 없습니다.");
          if (choices.size() > 1) yield chooseBusiness(c, choices);
          c.business = choices.getFirst().businessId();
        }
        var result = reads.read(scoped, c.business, call.name(), studentId,
            studentId == null ? null : c.selected.ref(), args);
        if ("f2r_class_list".equals(call.name()) && result.data().get("members") instanceof List<?> members
            && members.size() <= CodiBatchAttendance.LIMIT) {
          for (Object member : members) c.rosterIds.add(number(((Map<?, ?>) member).get("studentId")));
        }
        yield new Outcome(result.answer(), List.of(), null, result.data(), result.answer() != null);
      }
      case "f2r_attendance_mark_batch" -> {
        if (c.choice != null || c.business == null) throw conflict("학생과 학원을 먼저 확인해 주세요.");
        if (!(args.get("entries") instanceof List<?> rows) || rows.isEmpty() || rows.size() > CodiBatchAttendance.LIMIT)
          yield new Outcome("한 번에 1~30명까지 출결을 요청해 주세요.", List.of(), null, Map.of("error", "BATCH_SIZE"), true);
        var entries = new ArrayList<CodiBatchAttendance.Entry>();
        for (Object item : rows) {
          if (!(item instanceof Map<?,?> row)) throw bad("학생별 출결을 확인해 주세요.");
          long id = number(row.get("studentId"));
          Student student = c.verified.get(id);
          if (student == null && !c.rosterIds.contains(id)) throw conflict("검색이나 반 명단으로 학생을 먼저 확인해 주세요.");
          entries.add(new CodiBatchAttendance.Entry(id, student == null ? null : student.ref(), Objects.toString(row.get("eventType"), ""),
              Objects.toString(row.get("occurredAt"), null)));
        }
        yield batchDraft(p, c, entries);
      }
      case "f2r_attendance_mark" -> {
        long id = number(args.get("studentId"));
        if (c.verified.size() > 1) throw conflict("여러 학생은 묶음 출결로 확인해 주세요.");
        if (c.choice != null || c.selected == null || c.selected.id() != id || c.business == null) {
          throw conflict("학생 후보를 먼저 직접 선택해 주세요.");
        }
        var result = attendance.preview(p, new CoordinatorService.AttendanceRequest(UUID.randomUUID().toString(), c.business,
            id, field(args, "eventType", 20), null, optional(args, "occurredAt", 40), c.selected.ref(), null, null));
        if ("ALREADY_RECORDED".equals(result.get("status"))) {
          String message = "같은 날짜와 구분의 출결이 이미 있어 추가 기록하지 않았습니다.";
          yield new Outcome(message, List.of(new Card(UUID.randomUUID().toString(), "ATTENDANCE", message,
              List.of(), "ALREADY_RECORDED", false)), null, Map.of("status", "ALREADY_RECORDED"), true);
        }
        if (!"review_required".equals(result.get("status"))) throw conflict("출결 초안을 다시 확인해 주세요.");
        Draft draft = new Draft("ATTENDANCE", (c.businessLabel == null ? "" : c.businessLabel + "\n") + attendanceSummary(result.get("summary")),
            new DashboardAttendanceService.Decision(field(result, "jobId", 100), field(result, "planHash", 200)), null);
        yield stage(c, draft);
      }
      case "save_parent_notice_draft" -> {
        String title = field(args, "title", 80), body = field(args, "body", ParentNoticeService.BODY_LIMIT);
        if (ParentNoticeService.advertising(title) || ParentNoticeService.advertising(body) || AssistantIntentAnalyzer.containsContact(title + " " + body)
            || (title + body).matches("(?s).*\\d{6}[- ]?[1-8]\\d{6}.*")) throw bad("공지만 작성하고 개인정보는 제외해 주세요.");
        var noticeDraft = new Draft("NOTICE", title + "\n" + body, null,
            new ParentNoticeService.Request(UUID.randomUUID().toString(), ParentNoticeService.Kind.NOTICE, title, body));
        noticeDraft.absenceIds = c.absenceLink;
        yield stage(c, noticeDraft);
      }
      case "f2r_tuition_status", "f2r_ledger_summary" -> {
        if (c.business == null) {
          var choices = ledger.businesses(p, c.scope.academy());
          if (choices.isEmpty()) throw new AccessDeniedException("연결된 사업체가 없습니다.");
          if (choices.size() > 1) yield chooseBusiness(c, choices);
          c.business = choices.getFirst().businessId();
        }
        boolean tuition = "f2r_tuition_status".equals(call.name());
        boolean profit = !tuition || Boolean.TRUE.equals(args.get("includeProfit"));
        String summary = ledger.summary(p, c.scope.academy(), c.business, optional(args, "month", 12), tuition, profit);
        yield new Outcome("요청하신 장부를 조회했습니다.", List.of(new Card(UUID.randomUUID().toString(), "LEDGER",
            summary, List.of(), "read", false)), null, Map.of("status", "read"), true);
      }
      case "f2r_tuition_change" -> {
        long id = number(args.get("studentId"));
        if (c.choice != null || c.selected == null || c.selected.id() != id || c.business == null) {
          throw conflict("학생 후보를 먼저 직접 선택해 주세요.");
        }
        var operation = DashboardLedgerService.Action.valueOf(field(args, "action", 4));
        Long amount = args.get("amount") == null ? null : number(args.get("amount"));
        var preview = ledger.preview(p, c.scope.academy(), c.business, id, c.selected.ref(),
            operation, optional(args, "month", 12), amount, optional(args, "paidOn", 10));
        if (preview.plan() != null) yield stage(c, new Draft(preview));
        List<Card> cards = preview.alreadyRecorded() ? List.of(new Card(UUID.randomUUID().toString(), "TUITION",
            preview.summary(), List.of(), "ALREADY_RECORDED", false)) : List.of();
        yield new Outcome(preview.summary(), cards, null,
            Map.of("status", preview.alreadyRecorded() ? "ALREADY_RECORDED" : "detail_required"), true);
      }
      case CodiPhoneAction.TOOL -> {
        CodiPhoneAction.Plan plan;
        try {
          plan = CodiPhoneAction.parse(args, c.phoneReady);
          if ("DELEGATE".equals(plan.action())) {
            String content = c.ownerRequest + " " + plan.message();
            if (CodiPhoneAction.restricted(content) || !content.equals(reads.maskAttachmentText(p, content)))
              yield new Outcome(CodiPhoneAction.PRIVATE_NOTICE, List.of(), null, Map.of("status", "blocked"), true);
          }
        } catch (IllegalArgumentException | IllegalStateException rejected) {
          if (CodiPhoneAction.PRIVATE_NOTICE.equals(rejected.getMessage()))
            yield new Outcome(CodiPhoneAction.PRIVATE_NOTICE,List.of(),null,Map.of("status","blocked"),true);
          // 방 이름이 없거나 1:1 대화처럼 대상이 아니면 모델이 원장에게 다시 묻게 한다. 기기에는 아무것도 보내지 않는다.
          yield new Outcome(rejected.getMessage(), List.of(), null,
              Map.of("error", "PHONE_ACTION_REJECTED", "reason", rejected.getMessage()), false);
        }
        String summary = plan.summary(c.assistantNames);
        var card = new Card(UUID.randomUUID().toString(), CodiPhoneAction.CARD, summary, List.of(),
            plan.cardStatus(), false, List.of(), plan.device());
        yield new Outcome(summary, List.of(card), null, Map.of("status", "PHONE_CARD_SHOWN",
            "note", plan.needsApproval() ? "기기에서 사용자 승인을 기다립니다. 아직 보내지 않았습니다." : "기기에서 앱을 엽니다."), true);
      }
      case "f2r_confirm", "f2r_undo" -> {
        boolean undo = "f2r_undo".equals(call.name());
        String id = field(args, "draftId", 100);
        if (action == null || !(undo ? "UNDO" : "APPROVE").equals(action.type()) || !id.equals(action.cardId())) {
          throw conflict("승인 버튼이 필요합니다.");
        }
        Draft draft = c.drafts.get(id);
        if (draft == null || !undo && (!draft.approveUntil.isAfter(Instant.now()) || !id.equals(c.pending)) || undo && draft.receipt == null) throw conflict("승인 대상을 확인해 주세요.");
        String message, status;
        Long usage = null;
        if (CodiBatchAttendance.KIND.equals(draft.kind)) {
          try {
            if (undo && action.choiceId() != null && !action.choiceId().matches("[1-9][0-9]{0,17}"))
              throw new IllegalArgumentException("취소할 학생을 다시 선택해 주세요.");
            var receipt = undo && action.choiceId() != null
                ? batches.undoOne(p, draft.decision, Long.parseLong(action.choiceId()))
                : batches.decide(p, draft.decision, undo, action.excluded() == null ? List.of() : action.excluded());
            status = receipt.status();
            message = receipt.studentIds().size() + ("cancelled".equals(status) ? "명 기록을 모두 취소했습니다." : "명 기록했습니다.");
            if ("partially_cancelled".equals(status)) message = "선택한 학생 기록을 취소했습니다. 남은 기록 " + receipt.studentIds().size() + "명";
            var rows = draft.rows.stream().filter(row -> receipt.studentIds().contains(row.studentId())).toList();
            var card = new Card(id, draft.kind, message, List.of(), status, !"cancelled".equals(status), rows);
            draft.receipt = new Answer(token, message, List.of(card), null);
            c.pending = null;
            yield new Outcome(message, List.of(card), null, Map.of("status", status), true);
          } catch (AccessDeniedException denied) {
            yield rejectedTool(c, denied);
          } catch (IllegalArgumentException | IllegalStateException failure) {
            String reason = undo ? "모두 취소하지 못했습니다. " : "전체를 기록하지 않았습니다. ";
            yield new Outcome(reason + failure.getMessage(), List.of(), null, Map.of("error", "BATCH_REJECTED"), true);
          }
        } else if ("NOTICE".equals(draft.kind)) {
          if (undo) throw bad("안내문은 출결 취소 대상이 아닙니다.");
          notices.saveForAcademy(p, draft.notice, ParentNoticeService.Source.DASHBOARD, c.scope.academy());
          resolveAbsenceAlert(p, c.scope.academy(), draft.absenceIds);
          if (!draft.absenceIds.isEmpty() && draft.absenceIds.equals(c.absenceLink)) c.absenceLink = List.of();
          // 휴대폰 조작이 켜져 있으면 카톡 단체방으로 보내는 길을 안내한다(보내기는 휴대폰에서 원장 승인 뒤에만).
          message = c.phoneReady
              ? "승인한 안내문 초안을 저장했습니다. 아직 보내지 않았습니다. 카톡 단체방에 올리려면 [카톡으로 보내기]를 누르거나 방 이름을 말씀해 주세요."
              : "승인한 안내문 초안을 저장했습니다. 발송하지 않았습니다.";
          status = "completed";
          // Saving is already committed: an unavailable read must not misreport a successful write as failed.
          try { usage = notices.monthlyConfirmedForAcademy(p, c.scope.academy()); } catch (RuntimeException ignored) { /* receipt stays authoritative */ }
        } else if (draft.ledgerPlan != null) {
          if (undo) throw bad("수강료는 출결 취소 대상이 아닙니다.");
          var receipt = ledger.confirm(p, draft.ledgerPlan);
          status = receipt.alreadyRecorded() ? "ALREADY_RECORDED" : "completed";
          message = receipt.alreadyRecorded() ? "해당 수강료 기록이 이미 있습니다." : "승인한 수강료 내역을 기록했습니다.";
        } else {
          Map<String, Object> result = undo ? attendance.undo(p, draft.decision) : attendance.confirm(p, draft.decision);
          status = String.valueOf(result.get("status"));
          message = String.valueOf(result.get("message"));
          if (!Set.of("completed", "cancelled", "ALREADY_RECORDED").contains(status)) throw conflict("출결 상태를 다시 확인해 주세요.");
        }
        Card card = new Card(id, draft.kind, draft.summary, List.of(), status, "ATTENDANCE".equals(draft.kind) && "completed".equals(status));
        draft.receipt = new Answer(token, message, List.of(card), usage);
        c.pending = null;
        yield new Outcome(message, List.of(card), usage, Map.of("draftId", id, "status", status, "message", message), true);
      }
      default -> throw bad("지원하지 않는 도구입니다.");
    };
  }

  private Outcome rejectedTool(Context context, RuntimeException error) {
    if (error instanceof ResponseStatusException status
        && (status.getStatusCode().is5xxServerError() || status.getStatusCode().value() == 429)) throw status;
    String message;
    if (error instanceof DashboardAttendanceService.NoAvailableBusiness) {
      message = "이 학원에서 출결에 사용할 사업체가 없습니다. 관리자에게 학원과 사업체의 연결 상태를 확인해 달라고 해 주세요.";
    } else if (error instanceof DashboardAttendanceService.WritesDisabled) {
      message = "지금은 출결 기록 기능이 꺼져 있습니다. 관리자에게 사용 설정을 확인해 주세요.";
    } else if (error instanceof AccessDeniedException
        || error instanceof ResponseStatusException status && status.getStatusCode().value() == 403) {
      message = "이 업무를 처리할 권한이 없습니다. 로그인한 계정과 해당 사업체의 접근 권한을 확인해 주세요.";
    } else {
      message = "업무 상태 또는 학생 정보가 달라졌습니다. 다시 요청해 주세요. 승인 없이 기록하지 않습니다.";
    }
    context.selected = null;
    return new Outcome(message, List.of(), null, Map.of("error", "TOOL_REJECTED"), true);
  }

  private Outcome batchDraft(AuthenticatedPrincipal p, Context c, List<CodiBatchAttendance.Entry> entries) {
    var preview = batches.preview(p, c.business, entries, c.missing);
    String summary = "묶음 출결";
    if (!preview.plan().missing().isEmpty()) summary += "\n찾지 못함: " + String.join(", ", preview.plan().missing());
    if (preview.decision() == null) {
      String message = "새로 기록할 학생이 없습니다.";
      return new Outcome(message, List.of(new Card(UUID.randomUUID().toString(), CodiBatchAttendance.KIND,
          summary, List.of(), "no_changes", false, preview.plan().rows())), null, Map.of("status", "no_changes"), true);
    }
    var draft = new Draft(CodiBatchAttendance.KIND, summary, preview.decision(), null);
    draft.rows = preview.plan().rows();
    return stage(c, draft);
  }

  private Answer resolveBatch(AuthenticatedPrincipal p, Context c, UUID token, Request request) {
    Outcome outcome;
    try {
      outcome = resolveNames(p, c);
    } catch (IllegalArgumentException | IllegalStateException e) {
      outcome = new Outcome(e.getMessage(), List.of(), null, Map.of("error", "BATCH_REJECTED"), true);
    } catch (AccessDeniedException | ResponseStatusException e) {
      if (e instanceof ResponseStatusException status && status.getStatusCode().value() != 403) throw e;
      outcome = rejectedTool(c, e);
    }
    if (c.choice == null) {
      c.batch = null;
      c.selected = null;
    }
    return remember(c, request, new Answer(token, outcome.message(), outcome.cards(), null));
  }

  private Outcome resolveNames(AuthenticatedPrincipal p, Context c) {
    var progress = c.batch;
    var command = progress.command;
    if (command.names().size() > CodiBatchAttendance.LIMIT)
      throw new IllegalArgumentException("한 번에 30명까지 출결을 요청해 주세요.");
    if (command.className() != null && progress.roster == null) {
      if (c.business == null) {
        var businesses = ledger.businesses(p, c.scope.academy());
        if (businesses.isEmpty()) throw new DashboardAttendanceService.NoAvailableBusiness();
        if (businesses.size() > 1) return chooseBusiness(c, businesses);
        c.business = businesses.getFirst().businessId();
      }
      var members = reads.classRoster(p, c.business, command.className());
      if (members.isEmpty()) throw new IllegalArgumentException("이 반에 배정된 학생이 없습니다.");
      for (var member : members) progress.entries.put(member.studentId(), new CodiBatchAttendance.Entry(
          member.studentId(), member.studentRef(), command.classEvent(), null));
      progress.roster = Set.copyOf(progress.entries.keySet());
    }
    while (progress.index < command.names().size()) {
      var name = command.names().get(progress.index);
      if (c.selected == null) {
        var result = search(p, c, name.query(), name.withoutParticle());
        if (c.choice != null) return result;
      }
      if (c.selected == null) c.missing.add(CoordinatorService.maskName(name.withoutParticle()));
      else {
        var previous = progress.entries.put(c.selected.id(), new CodiBatchAttendance.Entry(
            c.selected.id(), c.selected.ref(), name.type(), null));
        if (progress.roster == null && previous != null && !previous.eventType().equals(name.type()))
          throw new IllegalArgumentException("같은 학생에게 두 가지 출결이 있습니다. 구분을 확인해 주세요.");
      }
      c.selected = null;
      progress.index++;
    }
    return batchDraft(p, c, List.copyOf(progress.entries.values()));
  }

  private Answer ruleAttendance(AuthenticatedPrincipal p, Context c, UUID token, Request request) {
    var command = c.attendanceCommand;
    Outcome outcome;
    try {
      outcome = c.selected == null ? search(p, c, command.query()) : null;
      if (c.selected != null) {
        outcome = execute(p, c, token, null, CodiAgentModel.Part.call("rule", "f2r_attendance_mark",
            Map.of("studentId", c.selected.id(), "eventType", command.eventType())));
      }
    } catch (AccessDeniedException | ResponseStatusException error) {
      if (error instanceof ResponseStatusException status && status.getStatusCode().value() != 403) throw error;
      outcome = rejectedTool(c, error);
      c.choice = null;
    }
    if (c.choice == null) {
      c.attendanceCommand = null;
      c.selected = null;
    }
    return remember(c, request, new Answer(token, outcome.message(), outcome.cards(), outcome.usage()));
  }

  private Outcome search(AuthenticatedPrincipal p, Context c, String query) {
    return search(p, c, query, query);
  }

  private Outcome search(AuthenticatedPrincipal p, Context c, String query, String withoutParticle) {
    c.selected = null;
    c.choice = null;
    var result = attendance.search(p, new DashboardAttendanceService.Search(c.business, query));
    if (!withoutParticle.equals(query) && result.get("matches") instanceof List<?> matches
        && (matches.isEmpty() || Boolean.TRUE.equals(result.get("similarName")))) {
      result = attendance.search(p, new DashboardAttendanceService.Search(c.business, withoutParticle));
    }
    if ("BUSINESS_REQUIRED".equals(result.get("status"))) {
      List<EasyBusinessResponse> businesses = ((List<?>) result.get("businesses")).stream()
          .map(EasyBusinessResponse.class::cast).toList();
      return chooseBusiness(c, businesses);
    }
    c.business = number(result.get("businessId"));
    Map<String, Object> values = new LinkedHashMap<>();
    List<Choice> choices = new ArrayList<>();
    for (Object value : (List<?>) result.get("matches")) {
      @SuppressWarnings("unchecked") Map<String, Object> row = (Map<String, Object>) value;
      Student student = new Student(number(row.get("studentId")), field(row, "studentRef", 2000));
      if (c.batch != null && c.batch.roster != null && !c.batch.roster.contains(student.id())) continue;
      String id = UUID.randomUUID().toString();
      values.put(id, student);
      choices.add(new Choice(id, studentLabel(row.get("displayName"), row.get("grade"), row.get("classes"))));
    }
    if (values.size() == 1 && (c.attendanceCommand != null || c.batch != null)
        && (Boolean.TRUE.equals(result.get("similarName")) || c.attendanceCommand != null && Boolean.FALSE.equals(result.get("exactNameMatch")))) {
      return choose(c, "SELECT_STUDENT", "비슷한 이름의 학생입니다. 맞는지 확인해 주세요.", values, choices);
    }
    if (values.size() == 1) {
      c.selected = (Student) values.values().iterator().next();
      c.verified.put(c.selected.id(), c.selected);
      return new Outcome("학생을 확인했습니다.", List.of(), null,
          Map.of("studentId", c.selected.id(), "displayName", choices.getFirst().label(), "businessId", c.business), false);
    }
    if (choices.isEmpty()) {
      boolean continueBatch = c.batch == null && !c.verified.isEmpty();
      if (continueBatch) c.missing.add(CoordinatorService.maskName(query));
      return new Outcome("연결된 학생을 찾지 못했습니다. 이름을 다시 확인해 주세요.",
          List.of(), null, Map.of("matches", List.of()), !continueBatch);
    }
    String prompt = (c.batch == null ? "" : CoordinatorService.maskName(withoutParticle) + " 학생 · ")
        + "같은 이름 또는 비슷한 학생이 여러 명입니다. 학년·반으로 직접 골라 주세요.";
    return choose(c, "SELECT_STUDENT", prompt, values, choices);
  }

  private Outcome chooseBusiness(Context c, List<EasyBusinessResponse> businesses) {
    Map<String, Object> values = new LinkedHashMap<>();
    List<Choice> choices = new ArrayList<>();
    for (EasyBusinessResponse business : businesses) {
      String id = UUID.randomUUID().toString();
      values.put(id, business.businessId());
      choices.add(new Choice(id, business.name()));
    }
    return choose(c, "SELECT_BUSINESS", "어느 학원 사업체인가요?", values, choices);
  }

  private Outcome choose(Context c, String type, String message, Map<String, Object> values, List<Choice> choices) {
    c.choice = new ChoiceGate(UUID.randomUUID().toString(), type, Map.copyOf(values), List.copyOf(choices));
    return new Outcome(message, List.of(new Card(c.choice.id(), type, message, choices, "choice_required", false)), null,
        Map.of("status", "HUMAN_SELECTION_REQUIRED"), true);
  }

  private Answer attachment(AuthenticatedPrincipal p, Context c, UUID token, Request request, CodiGradingPhotos photos, String digest) {
    c.attendanceCommand = null;
    c.batch = null;
    c.rosterIds.clear();
    c.verified.clear();
    String message = request.message().strip();
    var command = GRADING_COMMAND.matcher(message);
    var loose = LOOSE_GRADING_COMMAND.matcher(message);
    boolean exact = command.matches();
    boolean namedGrading = exact || loose.find();
    clearPhotoChoice(c);
    c.pending = null;
    c.choice = null;
    c.selected = null;
    c.business = null;
    c.businessLabel = null;
    c.awaitingAttachmentTask = false;
    c.attachmentReviewed = false;
    if (!namedGrading) {
      String task = message;
      String reply;
      String modelId = null;
      if (task.isEmpty() || task.equals("저장") || task.contains("저장") && task.contains("채점")) {
        holdPhotos(c, new PendingGrading(photos, "", null, request.requestId(), Instant.now().plus(PHOTO_TTL)));
        c.gradingChoice = false;
        c.awaitingAttachmentTask = true;
        reply = task.isEmpty() ? "무엇을 할까요? 사진 설명, 문서 요약, 학생부 채점을 할 수 있어요."
            : "기록할 학생 이름과 ‘채점’을 알려 주세요. 아직 기록하지 않았습니다.";
      } else {
        if (!budget.tryAcquireCodi(p.userId())) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "AI 사용 한도에 도달했습니다.");
        String instruction = task.contains("채점") ? "기록 없이 답안을 검토하세요." :
            task.contains("설명") ? "사진의 내용을 설명하세요." : "문서의 핵심 내용을 요약하세요.";
        var description = vision.describe(photos, instruction);
        modelId = description.model();
        reply = reads.maskAttachmentText(p, description.text());
        holdPhotos(c, new PendingGrading(photos, "", null, request.requestId(), Instant.now().plus(PHOTO_TTL)));
        c.gradingChoice = false;
        c.attachmentReviewed = true;
      }
      var answer = new Answer(token, reply, List.of(), null, modelId);
      return rememberAttachment(c, request, answer, digest);
    }
    var input = new PendingGrading(photos, exact ? command.group(1).strip() : loose.group(1), exact ? command.group(2) : null, request.requestId(),
        Instant.now().plus(PHOTO_TTL));
    Outcome outcome = searchForGrading(p, c, input);
    if (c.choice != null) holdPhotos(c, input);
    Answer answer = new Answer(token, outcome.message(), outcome.cards(), null, (String) outcome.data().get("_responseModel"));
    return rememberAttachment(c, request, answer, digest);
  }

  private Answer continueGrading(AuthenticatedPrincipal p, Context c, UUID token, Request request, Action action) {
    ChoiceGate gate = c.choice;
    PendingGrading input = photoChoice(c);
    if (input == null || gate == null || !gate.type().equals(action.type()) || !gate.id().equals(action.cardId())
        || action.choiceId() == null || !gate.values().containsKey(action.choiceId())) {
      throw conflict("사진 또는 후보가 만료됐습니다. 새로 첨부해 주세요.");
    }
    Object value = gate.values().get(action.choiceId());
    Long previousBusiness = c.business;
    try {
      Outcome outcome;
      if (value instanceof Student student) {
        c.selected = student;
        c.choice = null;
        outcome = analyzeGrading(p, c, input);
      } else {
        c.business = (Long) value;
        outcome = searchForGrading(p, c, input);
      }
      if (c.choice == null) clearPhotoChoice(c);
      return remember(c, request, new Answer(token, outcome.message(), outcome.cards(), null, (String) outcome.data().get("_responseModel")));
    } catch (RuntimeException error) {
      c.choice = gate;
      c.selected = null;
      c.business = previousBusiness;
      throw error;
    }
  }

  private Outcome searchForGrading(AuthenticatedPrincipal p, Context c, PendingGrading input) {
    Outcome result = search(p, c, input.query());
    return c.selected == null ? result : analyzeGrading(p, c, input);
  }

  private Outcome analyzeGrading(AuthenticatedPrincipal p, Context c, PendingGrading input) {
    // Identity is checked locally. Neither the typed name nor the selected roster row goes to Vision.
    String examCode = input.examCode();
    var key = grading.answerKey(p, c.scope.academy(), c.business, c.selected.id(), c.selected.ref(), examCode);
    model.requireAvailable();
    var result = gradePhotos(p, input.photos(), key);
    if (key.isEmpty()) {
      String candidate = CodiGradingVision.examCodeCandidate(result);
      if (candidate != null && !candidate.equals(examCode)) {
        key = grading.answerKey(p, c.scope.academy(), c.business, c.selected.id(), c.selected.ref(), candidate);
        if (!key.isEmpty()) {
          examCode = candidate;
          result = gradePhotos(p, input.photos(), key);
        }
      }
    }
    var analysis = CodiGradingVision.analysis(result, key.isEmpty() ? null : examCode, input.query());
    String results = CodiGradingVision.itemResults(result,input.query());
    String masked = results.isBlank() ? "" : reads.maskAttachmentText(p,results);
    var outcome = analysis == null ? new Outcome(
        "확인 필요: 판독할 수 있는 채점 근거가 부족합니다. 번호가 잘 보이는 학생 답안·문제지·정답지를 다시 첨부해 주세요.",
        List.of(), null, Map.of(), true) : stage(c, new Draft(grading.preview(p, c.scope.academy(), c.business,
            c.selected.id(), c.selected.ref(), input.requestId(), analysis)));
    String message = masked.isBlank() ? outcome.message() : masked;
    var data = new LinkedHashMap<>(outcome.data());
    data.put("_responseModel",result.get("_responseModel"));
    return new Outcome(message,outcome.cards(),outcome.usage(),data,true);
  }

  private Map<String, Object> gradePhotos(AuthenticatedPrincipal p, CodiGradingPhotos photos, Map<String, Object> key) {
    if (!budget.tryAcquireCodi(p.userId())) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "학원 업무 AI 사용 한도에 도달했습니다.");
    }
    return vision.grade(photos, key);
  }

  private synchronized void holdPhotos(Context c, PendingGrading input) {
    expireConversations();
    if (pendingPhotos.size() >= MAX_PENDING_PHOTO_REQUESTS) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "사진 채점이 많습니다. 잠시 후 다시 보내 주세요.");
    }
    pendingPhotos.put(c, input);
    c.gradingChoice = true;
  }

  private synchronized PendingGrading photoChoice(Context c) {
    expireConversations();
    return pendingPhotos.get(c);
  }

  private synchronized void clearPhotoChoice(Context c) {
    pendingPhotos.remove(c);
    c.gradingChoice = false;
  }

  private Outcome stage(Context c, Draft draft) {
    c.drafts.values().removeIf(old -> old.receipt == null || !old.approveUntil.isAfter(Instant.now()));
    c.drafts.put(draft.id, draft);
    c.selected = null;
    c.pending = draft.id;
    String message = "승인 전 · 아직 기록하지 않았습니다. 내용을 확인해 주세요.";
    return new Outcome(message, List.of(new Card(draft.id, draft.kind, draft.summary, List.of(), "review_required", false, draft.rows)), null,
        Map.of("draftId", draft.id, "summary", draft.summary, "status", "review_required"), true);
  }
  private Answer complete(Context c, Request request, UUID token, List<CodiAgentModel.Turn> messages, int start, String modelId, Outcome outcome) {
    var answer = new Answer(token, outcome.message(), List.copyOf(outcome.cards()), outcome.usage(), modelId);
    return rememberGroup(c, request, answer, messages.subList(start, messages.size()), null);
  }

  private Answer remember(Context c, Request request, Answer answer) {
    String question = request.action() == null ? "학원 업무 요청" : "사용자가 카드에서 선택한 작업";
    return rememberGroup(c, request, answer, List.of(CodiAgentModel.Turn.text("user", question),
        CodiAgentModel.Turn.text("assistant", answer.message())), null);
  }

  private Answer rememberAttachment(Context c, Request request, Answer answer, String digest) {
    return rememberGroup(c, request, answer, List.of(CodiAgentModel.Turn.text("user", "첨부 자료 요청"),
        CodiAgentModel.Turn.text("assistant", answer.message())), digest);
  }

  private Answer rememberGroup(Context c, Request request, Answer answer, List<CodiAgentModel.Turn> group, String digest) {
    c.history.addLast(group.stream().map(turn -> new CodiAgentModel.Turn(turn.role(),
        turn.parts().stream().filter(part -> part.thought() == null).toList())).toList());
    if (c.history.size() > CodiLimits.HISTORY) {
      var oldest = c.history.removeFirst();
      String question = oldest.getFirst().parts().getFirst().text();
      String reply = oldest.getLast().parts().getLast().text();
      c.summary = CodiConversationSummary.add(c.summary, Objects.toString(question, ""), Objects.toString(reply, ""));
    }
    c.expires = Instant.now().plus(CodiLimits.MEMORY);
    c.responses.put(request.requestId(), new Cached(request, digest, answer));
    return answer;
  }
  private synchronized Context context(UUID token, Scope scope, boolean create) {
    expireConversations();
    Context c = contexts.get(token);
    if (c == null && create) {
      if (contexts.size() >= CodiLimits.CONTEXTS) pendingPhotos.remove(contexts.remove(contexts.keySet().iterator().next()));
      c = new Context(scope); contexts.put(token, c);
    }
    if (c == null || !c.scope.equals(scope)) throw new ResponseStatusException(HttpStatus.GONE, "학원 업무 대화가 만료됐습니다. 새 대화를 시작해 주세요.");
    return c;
  }
  @Scheduled(fixedDelay = 60000)
  synchronized void expireConversations() {
    Instant now = Instant.now();
    contexts.values().removeIf(c -> !c.expires.isAfter(now));
    pendingPhotos.entrySet().removeIf(entry -> !entry.getKey().expires.isAfter(now) || !entry.getValue().expires().isAfter(now));
  }
  private static String attendanceSummary(Object value) {
    if (!(value instanceof Map<?, ?> summary)) return String.valueOf(value);
    String type = switch (String.valueOf(summary.get("eventType"))) {
      case "CHECK_IN" -> "등원"; case "ABSENT" -> "결석"; case "LATE" -> "지각"; case "EARLY_LEAVE" -> "조퇴";
      default -> "출결";
    };
    String time = CARD_TIME.format(LocalDateTime.parse(String.valueOf(summary.get("occurredAt"))));
    return studentLabel(summary.get("student"), summary.get("grade"), summary.get("classes"))
        + "\n" + type + " · " + time;
  }

  private static String studentLabel(Object name, Object grade, Object classes) {
    var fields = new StringJoiner(" · ").add(String.valueOf(name));
    if (grade instanceof Number number && number.intValue() > 0) fields.add(number.intValue() + "학년");
    if (classes instanceof List<?> names) {
      names.stream().filter(String.class::isInstance).map(String.class::cast).map(String::strip)
          .filter(label -> !label.isBlank() && !label.matches("\\[?\\d{4}\\s+진행표\\s+전체\\]?"))
          .distinct().forEach(fields::add);
    }
    return fields.toString();
  }
  private static String field(Map<String, Object> args, String key, int max) {
    Object value = args.get(key);
    if (!(value instanceof String s) || s.isBlank() || s.length() > max) throw bad("도구 입력을 확인해 주세요.");
    return s.strip();
  }
  private static String optional(Map<String, Object> args, String key, int max) { return args.get(key) == null ? null : field(args, key, max); }
  private static long number(Object value) {
    if (!(value instanceof Number n) || n.longValue() <= 0 || n.doubleValue() != n.longValue()) throw bad("식별자를 확인해 주세요.");
    return n.longValue();
  }
  private static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
  private static ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
}
