package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/**
 * 코디 「비서들에게 묻기」(원장 지시 2026-12-13, docs/codi/CODI_ASK_ASSISTANTS_r1.md).
 *
 * <ol>
 *   <li>준비({@link #plan}): 모델이 ask_assistants를 부르면 보낼 비서·길(도우미/직접)·정확한 지시문을 정해 승인 카드 하나로 보인다.</li>
 *   <li>시작({@link #start}): 원장이 카드에서 승인하면 질문을 비서방에 「코디」 글로 올리고, 코디 도우미로 보낼 비서는 한 곳씩 차례로
 *       「앱 열기 → 지시 넣기 → 보내기 → 다음 앱」을 한다(답을 기다리지 않고 넘어간다). 코디 앱이 공유 화면으로 입력칸을 먼저 채우면
 *       도우미는 보내기만 누른다. 연결이 안 된 비서는 [지시 채우기] 단추(넘기기)로 남긴다.</li>
 *   <li>모으기({@link #tick}): 비서방에 그 비서의 답이 오면(서버가 정한 글쓴이 표지로만 가림) 도착 시각을 적는다. 화면은 2초마다 본다.</li>
 *   <li>종합: 보낸 곳이 모두 답하면 종합 의견 한 번(스트리밍). 기다림(기본 60초)이 지나면 한 줄 상태만, 상한(기본 3분)이 지나면
 *       도착한 답으로 종합하고 답하지 않은 비서를 밝힌다. 그 뒤 온 답은 「추가 답변 도착」 한 줄.</li>
 * </ol>
 * 진행 중인 상태(스트리밍 글·링크 지시문)는 서버 메모리에 둔다(EC2 한 대 전제, 다시 뜨면 화면 조회가 이어서 맞춘다).
 */
@Service
public class CodiAskAssistants {
  private static final Logger LOG = LoggerFactory.getLogger(CodiAskAssistants.class);
  static final int BUSY_RETRIES = 4;
  /** 상한 뒤에도 늦은 답을 지켜보는 시간. */
  static final int LATE_WATCH_SECONDS = 600;
  private static final Set<String> ROLES = Set.of("TUTOR", "ADMIN");

  public record Target(String assistantId, String name, String route, String reason, String androidPackage, String method,
      String instruction) {}

  /** 승인 카드 재료. arguments는 승인 때 그대로 돌아온다. */
  /** top2: 코디가 고른 두 곳에 함께 묻고 먼저 맞게 끝낸 답으로 이어 감(원장 결정 2026-12-15). category: 고를 때 쓴 분야 slug. */
  public record Plan(String requestId, String code, long roomId, String question, List<Target> targets, String summary,
      boolean top2, String category) {
    public Plan(String requestId, String code, long roomId, String question, List<Target> targets, String summary) {
      this(requestId, code, roomId, question, targets, summary, false, null);
    }

    public Map<String, Object> arguments() {
      var out = new LinkedHashMap<String, Object>();
      out.put("requestId", requestId);
      out.put("code", code);
      out.put("question", question);
      out.put("assistants", targets.stream().map(Target::assistantId).toList());
      if (top2) out.put("pick", CodiAskRun.TOP2);
      if (category != null) out.put("category", category);
      return out;
    }
  }

  public record AnswerView(String assistantId, String name, String state, String route, String note, Integer seconds,
      Integer dispatchSeconds, Long postId, String body, String rating, String adoption, String adoptionReason,
      String handoffText, String dispatchText, String androidPackage, String method, List<String> labels,
      String stageLine) {}

  public record RunView(long askId, String code, long roomId, String status, List<AnswerView> arrived,
      List<AnswerView> pending, List<String> waiting, String statusLine, String summary, boolean summarizing,
      boolean untrusted, long elapsedSeconds, Long totalSeconds, Map<String, Long> timings, int waitSeconds,
      int capSeconds, boolean top2, String winner) {}

  public record StatsView(String category, List<Map<String, String>> categories, List<CodiAsk.Stat> assistants,
      String note) {}

  private final AssistantRoomService rooms;
  private final AssistantRoomLinks links;
  private final AssistantCatalog catalog;
  private final AssistantLineup lineup;
  private final AssistantMenu menu;
  private final AssistantRoomPostRepository posts;
  private final CodiAskRunRepository runs;
  private final CodiAskAnswerRepository answers;
  private final AskDispatchTable table;
  private final PhoneTaskRunner phoneTasks;
  private final ObjectProvider<AskSynthesizer> synthesizer;
  private final ObjectProvider<CodiAgentMcp.OwnerDraftInbox> inbox;
  private final ObjectProvider<AssistantRoomRoster> roster;
  private final Executor background;
  private final Runnable pause;
  private final Clock clock;
  private final Map<Long, Object> locks = new ConcurrentHashMap<>();
  private final Map<Long, StringBuilder> drafts = new ConcurrentHashMap<>();
  private final Map<Long, Map<String, String>> texts = new ConcurrentHashMap<>();
  private final Map<Long, AuthenticatedPrincipal> owners = new ConcurrentHashMap<>();

  @Value("${codi.ask.wait-seconds:60}")
  int waitSeconds = 60;

  @Value("${codi.ask.cap-seconds:180}")
  int capSeconds = 180;

  @Value("${app.mcp.public-base-url:https://feel2real.co.kr}")
  String base = "https://feel2real.co.kr";

  @Autowired
  public CodiAskAssistants(AssistantRoomService rooms, AssistantRoomLinks links, AssistantCatalog catalog,
      AssistantLineup lineup, AssistantMenu menu,
      AssistantRoomPostRepository posts, CodiAskRunRepository runs, CodiAskAnswerRepository answers, AskDispatchTable table,
      PhoneTaskRunner phoneTasks, ObjectProvider<AskSynthesizer> synthesizer,
      ObjectProvider<CodiAgentMcp.OwnerDraftInbox> inbox, ObjectProvider<AssistantRoomRoster> roster) {
    this(rooms, links, catalog, lineup, menu, posts, runs, answers, table, phoneTasks, synthesizer, inbox, roster,
        Executors.newVirtualThreadPerTaskExecutor(), CodiAskAssistants::second, Clock.systemUTC());
  }

  CodiAskAssistants(AssistantRoomService rooms, AssistantRoomLinks links, AssistantCatalog catalog, AssistantLineup lineup,
      AssistantMenu menu,
      AssistantRoomPostRepository posts, CodiAskRunRepository runs, CodiAskAnswerRepository answers, AskDispatchTable table,
      PhoneTaskRunner phoneTasks, ObjectProvider<AskSynthesizer> synthesizer,
      ObjectProvider<CodiAgentMcp.OwnerDraftInbox> inbox, ObjectProvider<AssistantRoomRoster> roster, Executor background,
      Runnable pause, Clock clock) {
    this.rooms = rooms;
    this.links = links;
    this.catalog = catalog;
    this.lineup = lineup;
    this.menu = menu;
    this.posts = posts;
    this.runs = runs;
    this.answers = answers;
    this.table = table;
    this.phoneTasks = phoneTasks;
    this.synthesizer = synthesizer;
    this.inbox = inbox;
    this.roster = roster;
    this.background = background;
    this.pause = pause;
    this.clock = clock;
  }

  private static void second() {
    try {
      Thread.sleep(1_000);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  // ---------------------------------------------------------------- 준비(승인 카드)

  /** 보낼 비서와 길·지시문을 정한다. 비서 id가 비면 코디가 이 일에 가장 잘할 두 곳을 고른다. 아직 아무것도 보내거나 쓰지 않는다. */
  public Plan plan(AuthenticatedPrincipal owner, String rawQuestion, List<String> assistantIds) {
    return plan(owner, rawQuestion, assistantIds, null);
  }

  /**
   * category(분야 slug, 없으면 모든 분야의 기록)는 비서를 고를 때만 쓴다. 이름을 말하면 그 비서들에게(묶음에 없거나 꺼진 비서도),
   * 말하지 않으면 고정 비서 + 켠 선택·추가 비서 중 {@link CodiAsk#topTwo}로 두 곳.
   */
  public Plan plan(AuthenticatedPrincipal owner, String rawQuestion, List<String> assistantIds, String category) {
    long user = owner(owner);
    String question = question(rawQuestion);
    boolean top2 = assistantIds == null || assistantIds.stream().allMatch(id -> id == null || id.isBlank());
    CodiAsk.Category picked = category == null || category.isBlank() ? null : CodiAsk.Category.of(category);
    List<CodiAsk.Pick> picks = top2 ? CodiAsk.topTwo(lineup.pool(user), answers.statRows(user), picked, question) : List.of();
    if (top2 && picks.isEmpty()) throw bad("물을 비서가 없어요. 설정의 비서 목록에서 비서를 켜 주세요.");
    var entries = top2 ? picks.stream().map(CodiAsk.Pick::entry).toList() : chosen(user, assistantIds);
    var room = rooms.ensureDefault(owner);
    String code = newCode(user);
    String safe = forApps(user, question);
    var targets = targets(owner, entries, room.roomId(), code, safe, null);
    String summary = summary(question, targets);
    if (top2) summary = birdLine(picks, question) + pickLine(picks) + "\n" + summary;
    return new Plan(UUID.randomUUID().toString(), code, room.roomId(), question, targets, summary, top2,
        picked == null ? null : picked.slug);
  }

  /** 네이버 일인데 버드가 아직 휴대폰에 없을 때(후보에 없을 때) 알리는 줄. 그 밖에는 빈 글. */
  static String birdLine(List<CodiAsk.Pick> picks, String question) {
    if (!CodiAsk.naverTask(question)) return "";
    if (picks.stream().anyMatch(p -> CodiAsk.NAVER_ID.equals(p.entry().id()))) return "";
    return "네이버 일은 버드에게 먼저 맡기는데, 버드가 아직 없어요. 지금 길로 이어서 할게요.\n";
  }

  /** 승인 카드 첫 줄: 고른 두 곳과 까닭. */
  static String pickLine(List<CodiAsk.Pick> picks) {
    var parts = picks.stream().map(p -> p.entry().name() + "(" + p.why() + ")").toList();
    return "가장 잘할 " + picks.size() + "곳에 함께 묻고 먼저 맞게 끝낸 답으로 이어 가요: " + String.join(" · ", parts);
  }

  private List<AssistantCatalog.Entry> chosen(long user, List<String> ids) {
    var available = lineup.entries(user).stream().filter(e -> e.status() == AssistantCatalog.Status.AVAILABLE).toList();
    if (ids == null || ids.isEmpty()) return lineup.pool(user);
    var out = new ArrayList<AssistantCatalog.Entry>();
    for (String id : ids) {
      var entry = lineup.find(user, id)
          .orElseThrow(() -> bad("비서 목록에 없는 비서입니다: " + id + ". 쓸 수 있는 id: "
              + String.join(", ", available.stream().map(AssistantCatalog.Entry::id).toList())));
      if (entry.status() != AssistantCatalog.Status.AVAILABLE) throw bad(entry.name() + "는 아직 나오지 않았어요.");
      if (out.stream().noneMatch(e -> e.id().equals(entry.id()))) out.add(entry);
    }
    if (out.isEmpty()) throw bad("물을 비서를 하나 이상 골라 주세요.");
    return out;
  }

  /**
   * 비서마다 길: 비서방에 들어온 적이 있고(서버 활동 표시) 코디 도우미가 지금 연결돼 있으면 HELPER, 아니면 HANDOFF(사용자가 [지시 채우기]).
   * 읽기만 하는 비서(READ)는 비서방에 직접 쓰지 못해 늘 HANDOFF. linkUrls가 null이면 미리보기(링크 자리 표시).
   */
  List<Target> targets(AuthenticatedPrincipal owner, List<AssistantCatalog.Entry> entries, long roomId, String code,
      String question, Map<String, String> linkUrls) {
    var active = AssistantMenu.activeIds(lineup.entries(owner.userId()), posts.activitySignals(owner.userId()));
    boolean helper = menu.helperReady(owner.userId());
    var out = new ArrayList<Target>();
    for (var entry : entries) {
      String route, reason;
      if (entry.join() == AssistantCatalog.Join.RELAY) {
        route = helper ? CodiAskAnswer.Route.RELAY.name() : CodiAskAnswer.Route.HANDOFF.name();
        reason = helper ? "코디 도우미가 앱에 묻고 답을 옮겨요." : "코디 도우미가 연결돼 있지 않아 직접 물어 주세요.";
      } else if (entry.join() == AssistantCatalog.Join.READ) {
        route = CodiAskAnswer.Route.HANDOFF.name();
        reason = "비서방에 직접 쓰지 못하는 비서라 직접 보내고 답을 옮겨 주세요.";
      } else if (entry.androidPackage() == null) {
        route = CodiAskAnswer.Route.HANDOFF.name();
        reason = "휴대폰 앱 패키지를 몰라 코디 도우미가 보낼 수 없어요. 직접 보내 주세요.";
      } else if (!active.contains(entry.id())) {
        route = CodiAskAnswer.Route.HANDOFF.name();
        reason = "아직 비서방에 들어온 적이 없어요. 처음 한 번은 그 앱에서 F2R 연결 허용을 직접 눌러 주세요.";
      } else if (!helper) {
        route = CodiAskAnswer.Route.HANDOFF.name();
        reason = "코디 도우미가 연결돼 있지 않아 직접 보내 주세요.";
      } else {
        route = CodiAskAnswer.Route.HELPER.name();
        reason = "코디 도우미가 보내요.";
      }
      String text = entry.join() == AssistantCatalog.Join.RELAY ? CodiAsk.oneLine(question)
          : linkUrls == null ? CodiAsk.preview(entry, roomId, code, question)
          : CodiAsk.instruction(entry, roomId, code, question, linkUrls.get(entry.id()));
      out.add(new Target(entry.id(), entry.name(), route, reason, entry.androidPackage(),
          table.route(entry.id()).method().name(), text));
    }
    return out;
  }

  static String summary(String question, List<Target> targets) {
    var lines = new ArrayList<String>();
    lines.add("비서들에게 묻기");
    lines.add("질문: " + question);
    var helper = targets.stream().filter(t -> CodiAskAnswer.Route.HELPER.name().equals(t.route())).map(Target::name).toList();
    var handoff = targets.stream().filter(t -> CodiAskAnswer.Route.HANDOFF.name().equals(t.route())).map(Target::name).toList();
    if (!helper.isEmpty()) lines.add("코디 도우미가 차례로 보냄: " + String.join("·", helper));
    var relay = targets.stream().filter(t -> CodiAskAnswer.Route.RELAY.name().equals(t.route())).map(Target::name).toList();
    if (!relay.isEmpty()) lines.add("코디 도우미가 앱에 직접 묻고 답을 옮김(한 곳에 몇 분): " + String.join("·", relay));
    if (!handoff.isEmpty()) lines.add("직접 보내기(누르면 지시가 채워져요): " + String.join("·", handoff));
    var first = targets.getFirst();
    lines.add("보낼 지시(" + first.name() + "): 「" + first.instruction() + "」");
    return String.join("\n", lines);
  }

  // ---------------------------------------------------------------- 시작(승인 뒤)

  /** 승인 카드의 「비서들에게 묻기」를 누름. 같은 requestId 재시도는 같은 묻기를 돌려준다. */
  public Map<String, Object> start(AuthenticatedPrincipal owner, long academy, JsonNode args) {
    long user = owner(owner);
    String requestId = requestId(args.path("requestId").asText(""));
    var existing = runs.findByOwnerUserIdAndRequestId(user, requestId);
    if (existing.isPresent()) return started(existing.get(), answers.findByRunIdOrderByIdAsc(existing.get().getId()));
    String code = args.path("code").asText("");
    if (!code.matches("[0-9a-f]{6}") || runs.existsByOwnerUserIdAndCode(user, code)) code = newCode(user);
    String question = question(args.path("question").asText(""));
    var ids = new ArrayList<String>();
    args.path("assistants").forEach(n -> ids.add(n.asText("")));
    var entries = chosen(user, ids);
    boolean top2 = CodiAskRun.TOP2.equals(args.path("pick").asText(""));
    String category = args.path("category").asText("");
    var room = rooms.ensureDefault(owner);
    var post = rooms.postAsCodi(owner, room.roomId(), requestId, CodiAsk.questionPost(code, question), null);
    String safe = forApps(user, question);
    var urls = new LinkedHashMap<String, String>();
    for (var entry : entries)
      if (entry.join() == AssistantCatalog.Join.LINK || entry.join() == AssistantCatalog.Join.READ) urls.put(entry.id(), base + links.issueKeepingOthers(owner, room.roomId(), entry.roomLabel()).path());
    var targets = targets(owner, entries, room.roomId(), code, safe, urls);
    long relays = targets.stream().filter(t -> CodiAskAnswer.Route.RELAY.name().equals(t.route())).count();
    var run = runs.save(CodiAskRun.start(user, academy, room.roomId(), post.postId(), code, requestId, question,
        Math.max(10, waitSeconds), capFor(Math.max(waitSeconds, capSeconds), relays), now()));
    if (top2) {
      run.top2(category.isBlank() ? null : CodiAsk.Category.of(category).slug);
      run = runs.save(run);
    }
    var made = new ArrayList<CodiAskAnswer>();
    var instruction = new ConcurrentHashMap<String, String>();
    for (var t : targets) {
      made.add(answers.save(CodiAskAnswer.of(run.getId(), t.assistantId(), t.name(), CodiAskAnswer.Route.valueOf(t.route()),
          CodiAskAnswer.Route.HANDOFF.name().equals(t.route()) ? t.reason() : null)));
      instruction.put(t.assistantId(), t.instruction());
    }
    texts.put(run.getId(), instruction);
    owners.put(run.getId(), owner);
    long runId = run.getId();
    LOG.info("codi-metric ask_start assistants={} helper={}", targets.size(),
        targets.stream().filter(t -> CodiAskAnswer.Route.HELPER.name().equals(t.route())).count());
    afterCommit(() -> background.execute(() -> {
      try {
        // 두 곳 묻기는 먼저 맞게 끝낸 답을 바로 잡아야 하므로, 휴대폰이 다음 앱에 묻는 동안에도 답 맞추기를 함께 돌린다.
        if (top2) background.execute(() -> watch(runId));
        dispatch(runId, user);
        relay(runId, user, academy);
        watch(runId);
      } catch (RuntimeException e) {
        LOG.warn("codi ask background stopped run={}", runId, e);
      }
    }));
    return started(run, made);
  }

  /**
   * 승인 카드의 시작은 코디 대화의 트랜잭션 안에서 불린다. 그 안에서 바로 뒤 작업을 띄우면 다른 스레드가 아직 저장(커밋)되지 않은
   * 묻기·비서 행을 읽지 못해 아무 곳에도 보내지 않고 끝난다. 트랜잭션이 있으면 저장된 뒤에, 없으면 바로 띄운다.
   */
  static void afterCommit(Runnable work) {
    if (!org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
      work.run();
      return;
    }
    org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
        new org.springframework.transaction.support.TransactionSynchronization() {
          @Override
          public void afterCommit() {
            work.run();
          }
        });
  }

  private Map<String, Object> started(CodiAskRun run, List<CodiAskAnswer> list) {
    long helper = list.stream().filter(a -> CodiAskAnswer.Route.HELPER.name().equals(a.getRoute())).count();
    String message = helper > 0
        ? "비서 " + list.size() + "곳에 묻는 중이에요. 코디 도우미가 " + helper + "곳에 차례로 보내요."
        : "비서 " + list.size() + "곳에 물을 준비가 됐어요. 아래 단추로 지시를 채워 보내 주세요.";
    var out = new LinkedHashMap<String, Object>();
    out.put("askId", run.getId());
    out.put("status", "QUEUED");
    out.put("message", message);
    out.put("askPanelUrl", "/codi/ask/" + run.getId());
    return out;
  }

  /** 코디 도우미가 한 곳씩: 앱 열기 → 지시 넣기 → 보내기 → 코디로 돌아옴. 답은 기다리지 않고 다음 앱으로 간다. */
  void dispatch(long runId, long userId) {
    for (var answer : answers.findByRunIdOrderByIdAsc(runId)) {
      if (!CodiAskAnswer.Route.HELPER.name().equals(answer.getRoute())) continue;
      var entry = lineup.find(userId, answer.getAssistantId()).orElse(null);
      String text = texts.getOrDefault(runId, Map.of()).get(answer.getAssistantId());
      if (entry == null || text == null) continue;
      synchronized (lock(runId)) {
        var at = now();
        answer.sending(at);
        answers.save(answer);
        runs.findById(runId).ifPresent(run -> {
          run.dispatched(at);
          runs.save(run);
        });
      }
      PhoneTaskRunner.Result result = null;
      try {
        for (int attempt = 0; attempt < BUSY_RETRIES; attempt++) {
          result = phoneTasks.deliverInvite(userId, entry.androidPackage(), entry.name(), text);
          if (result.status() != PhoneTaskRunner.Status.BUSY) break;
          pause.run();
        }
      } catch (RuntimeException e) {
        LOG.warn("codi ask dispatch failed run={} assistant={}", runId, entry.id(), e);
      }
      synchronized (lock(runId)) {
        var fresh = answers.findById(answer.getId()).orElse(answer);
        if (result != null && result.status() == PhoneTaskRunner.Status.DONE) fresh.sent(now());
        else fresh.stopped(stopText(entry, result));
        answers.save(fresh);
      }
      LOG.info("codi-metric ask_dispatch assistant={} status={}", entry.id(), result == null ? "ERROR" : result.status());
    }
  }

  /** 코디가 대신 묻는 비서 한 곳에 줄 시간(앱 열기·묻기·답 기다려 읽기). 상한을 이만큼 늘린다. */
  static final int RELAY_SECONDS = 300;

  static int capFor(int cap, long relays) {
    return (int) Math.min(Integer.MAX_VALUE, cap + relays * RELAY_SECONDS);
  }

  /**
   * 코디가 대신 묻는 비서(RELAY)에 한 곳씩: 도우미가 앱을 이름으로 열어 질문을 넣고 보내고, 답이 다 나오면 읽어 온다.
   * 읽어 온 답은 고치지 않고 「{방 이름} · 코디 전달」로 비서방 질문 글에 답글로 올린다(맞추기가 그 글을 그 비서의 답으로 본다).
   * AI 앱 대화창의 「전송」은 서버가 확인해 바로 누르고(학생 이름·연락처가 든 글은 승인 카드), 결제·발급·로그인은 누르지 않는다.
   * 원장이 묻기 카드에서 승인한 그 앱·그 질문의 「전송」 한 번은 앱마다 다시 묻지 않는다({@link #grant}).
   */
  void relay(long runId, long userId, long academy) {
    for (var answer : answers.findByRunIdOrderByIdAsc(runId)) {
      if (!CodiAskAnswer.Route.RELAY.name().equals(answer.getRoute())) continue;
      var entry = lineup.find(userId, answer.getAssistantId()).orElse(null);
      String question = texts.getOrDefault(runId, Map.of()).get(answer.getAssistantId());
      if (entry == null || question == null || question.isBlank()) continue;
      synchronized (lock(runId)) {
        var at = now();
        answer.sending(at);
        answers.save(answer);
        runs.findById(runId).ifPresent(run -> {
          run.dispatched(at);
          runs.save(run);
        });
      }
      long answerId = answer.getId();
      var reached = new java.util.concurrent.atomic.AtomicBoolean();
      var sent = new java.util.concurrent.atomic.AtomicBoolean();
      PhoneTaskRunner.Result result = null;
      String reply = "";
      // 답이 질문과 맞지 않으면(거절·되묻기·딴소리) 같은 앱에 같은 질문(카드에서 승인한 글 그대로)을 한 번만 다시 묻는다.
      // 두 번째도 맞지 않으면 멈추고 「확인 필요」로 원장에게 보인다(종합에서 채택하지 않는다).
      for (int ask = 0; ask < 2; ask++) {
        result = askRelay(runId, userId, academy, entry, question, answerId, reached, sent);
        reply = result != null && result.status() == PhoneTaskRunner.Status.DONE ? relayText(result.summary()) : "";
        if (reply.isEmpty() || !CodiAsk.nonAnswer(reply)) break;
        boolean again = ask == 0;
        mark(runId, answerId, a -> a.check(again ? CodiAsk.RETRIED : CodiAsk.OFF_TOPIC, true));
        LOG.info("codi-metric ask_off_topic assistant={} retry={}", entry.id(), again);
      }
      String finalReply = reply;
      mark(runId, answerId, a -> {
        if (!finalReply.isEmpty()) a.stage(CodiAsk.ANSWER, String.valueOf(a.since(now())));
        else if (!reached.get()) a.stage(CodiAsk.FOUND, CodiAsk.FAILED);
        else if (!sent.get()) a.stage(CodiAsk.SENT, CodiAsk.FAILED);
        else a.stage(CodiAsk.ANSWER, CodiAsk.FAILED);
      });
      boolean posted = false;
      if (!reply.isEmpty()) {
        var run = runs.findById(runId).orElse(null);
        var owner = owners.get(runId);
        if (run != null && owner != null && run.getRoomId() != null) {
          try {
            rooms.postAsRelay(owner, run.getRoomId(), "ask-" + run.getCode() + "-" + entry.id(), entry.roomLabel(),
                CodiAsk.MARK + run.getCode() + "\n" + reply, run.getQuestionPostId());
            posted = true;
          } catch (RuntimeException e) {
            LOG.warn("codi ask relay post failed run={} assistant={}", runId, entry.id(), e);
          }
        }
      }
      synchronized (lock(runId)) {
        var fresh = answers.findById(answer.getId()).orElse(answer);
        if (posted) {
          fresh.sent(now());
          fresh.stage(CodiAsk.POSTED, String.valueOf(fresh.since(now())));
        } else {
          if (!reply.isEmpty()) fresh.stage(CodiAsk.POSTED, CodiAsk.FAILED);
          fresh.stopped(relayStop(entry, result));
        }
        answers.save(fresh);
      }
      LOG.info("codi-metric ask_relay assistant={} status={} posted={}", entry.id(),
          result == null ? "ERROR" : result.status(), posted);
    }
  }

  /** 대신 묻기 한 번(휴대폰이 바쁘면 잠깐 기다려 다시). 단계(앱 찾음·보낸 글 확인)는 오는 대로 그 비서 줄에 초로 적는다. */
  private PhoneTaskRunner.Result askRelay(long runId, long userId, long academy, AssistantCatalog.Entry entry, String question,
      long answerId, java.util.concurrent.atomic.AtomicBoolean reached, java.util.concurrent.atomic.AtomicBoolean sent) {
    java.util.function.Consumer<PhoneTaskRunner.GrantStage> stages = stage -> {
      switch (stage) {
        case REACHED -> {
          reached.set(true);
          mark(runId, answerId, a -> a.stage(CodiAsk.FOUND, String.valueOf(a.since(now()))));
        }
        case SENT -> {
          reached.set(true);
          sent.set(true);
          mark(runId, answerId, a -> a.stage(CodiAsk.SENT, String.valueOf(a.since(now()))));
        }
        case SENT_UNSEEN -> {
          reached.set(true);
          sent.set(true);
          mark(runId, answerId, a -> a.stage(CodiAsk.SENT, CodiAsk.UNSEEN));
        }
      }
    };
    PhoneTaskRunner.Result result = null;
    try {
      for (int attempt = 0; attempt < BUSY_RETRIES; attempt++) {
        result = phoneTasks.start(userId, academy, relayGoal(entry, question), "codi-ask-" + runId + "-" + entry.id(), null,
            late -> {}, grant(entry, question, stages));
        if (result.status() != PhoneTaskRunner.Status.BUSY) break;
        pause.run();
      }
    } catch (RuntimeException e) {
      LOG.warn("codi ask relay failed run={} assistant={}", runId, entry.id(), e);
    }
    return result;
  }

  /** 그 비서 줄을 잠금 안에서 새로 읽어 고치고 저장한다. */
  private void mark(long runId, long answerId, java.util.function.Consumer<CodiAskAnswer> change) {
    synchronized (lock(runId)) {
      answers.findById(answerId).ifPresent(a -> {
        change.accept(a);
        answers.save(a);
      });
    }
  }

  /**
   * 승인 카드로 미리 승인한 보내기(원장 결정 2026-12-15 「카드 승인으로 보내기」): 카드가 보인 그 앱(패키지, 카카오톡은 대화방 이름)에
   * 카드가 보인 그 질문을 보내는 「전송」 한 번. 휴대폰 쪽이 다른 검사를 모두 다시 하고 한 번만 쓴다.
   */
  static PhoneTaskRunner.SendGrant grant(AssistantCatalog.Entry entry, String question) {
    return grant(entry, question, null);
  }

  static PhoneTaskRunner.SendGrant grant(AssistantCatalog.Entry entry, String question,
      java.util.function.Consumer<PhoneTaskRunner.GrantStage> stages) {
    return new PhoneTaskRunner.SendGrant(question, entry.androidPackage(), entry.roomLabel(), stages);
  }

  /** 도우미에게 주는 목표: 그 앱을 열어 질문을 그대로 묻고, 답이 끝날 때까지 기다려 답 전체를 고치지 않고 돌려준다. */
  static String relayGoal(AssistantCatalog.Entry entry, String question) {
    String open = entry.androidPackage() != null && entry.androidPackage().equals("com.kakao.talk")
        ? "카카오톡을 열고 채팅 탭 위쪽이나 친구 탭의 「" + entry.roomLabel() + "」 대화방(모두의 AI)을 여세요."
            + " 거기 없으면 아래 「더보기」 탭에서 「모두의AI」 아이콘을 눌러 「" + entry.roomLabel() + "」 대화방을 여세요."
        : entry.relayHow() != null ? entry.relayHow()
        : "「" + entry.roomLabel() + "」 앱을 phone_open_app으로 여세요(이름: " + entry.roomLabel() + ").";
    return entry.name() + "에게 질문하고 답을 받아 오는 일입니다. " + open
        + " 대화 입력칸에 아래 질문을 한 글자도 바꾸지 말고 넣고 「전송」을 phone_tap으로 누르세요. 답이 다 나올 때까지(글이 더 늘지 않을 때까지)"
        + " 기다렸다가 답 글 전체를 읽고, 필요하면 아래로 넘겨 끝까지 읽으세요. phone_done의 result에는 그 비서의 답만 고치지 말고 그대로 넣으세요."
        + " 결제·예매 확정·발급·신청·동의·로그인 단추는 누르지 마세요. 로그인·본인 확인 화면이 나오면 멈추세요. 질문: " + question;
  }

  /** 읽어 온 답: 앞뒤 공백을 자르고 비서방 글 길이 안으로. */
  static String relayText(String raw) {
    String text = raw == null ? "" : raw.strip();
    return text.length() > 3500 ? text.substring(0, 3500) + "…" : text;
  }

  static String relayStop(AssistantCatalog.Entry entry, PhoneTaskRunner.Result result) {
    String why = result == null || result.summary() == null || result.summary().isBlank()
        ? entry.name() + "의 답을 가져오지 못했어요." : result.summary();
    return why + " " + entry.name() + " 앱에서 직접 물어봐 주세요.";
  }

  /** 아직 답을 맞출 곳이 있는가: 보냈는데 답이 없거나, 상한까지 답하지 않은 곳(늦은 답을 「추가 답변 도착」으로 알린다). */
  static boolean open(List<CodiAskAnswer> list) {
    return list.stream().anyMatch(a -> !a.answered()
        && (CodiAsk.expected(a) || CodiAskAnswer.State.TIMEOUT.name().equals(a.getState())));
  }

  static String stopText(AssistantCatalog.Entry entry, PhoneTaskRunner.Result result) {
    String why = result == null ? null : result.summary();
    return (why == null || why.isBlank() ? entry.name() + "에 보내지 못했어요." : why) + " 아래 단추로 직접 보내 주세요.";
  }

  /** 다 모이거나 상한 + 늦은 답 시간이 지날 때까지 1초마다 맞춘다. */
  void watch(long runId) {
    while (true) {
      var run = runs.findById(runId).orElse(null);
      if (run == null) return;
      tick(run, owners.get(runId));
      run = runs.findById(runId).orElse(null);
      if (run == null) return;
      var list = answers.findByRunIdOrderByIdAsc(runId);
      boolean settled = CodiAskRun.Status.DONE.name().equals(run.getStatus()) && !open(list);
      if (settled || elapsed(run) > run.getCapSeconds() + LATE_WATCH_SECONDS) return;
      pause.run();
    }
  }

  // ---------------------------------------------------------------- 맞추기

  /** 답 도착을 적고, 때가 되면 종합 의견을 시작하고, 종합 뒤 늦은 답을 한 줄로 알린다. principal은 대화에 올릴 때만 쓴다. */
  void tick(CodiAskRun given, AuthenticatedPrincipal principal) {
    boolean summarize = false;
    synchronized (lock(given.getId())) {
      var run = runs.findById(given.getId()).orElse(given);
      var list = new ArrayList<>(answers.findByRunIdOrderByIdAsc(run.getId()));
      var found = run.getRoomId() == null || run.getQuestionPostId() == null ? List.<AssistantRoomPost>of()
          : posts.findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(run.getRoomId(), run.getQuestionPostId());
      CodiAskAnswer offTopic = null;
      for (var answer : list) {
        if (answer.answered()) continue;
        var entry = lineup.find(run.getOwnerUserId(), answer.getAssistantId()).orElse(null);
        if (entry == null) continue;
        var post = CodiAsk.answerOf(entry, found, run.getQuestionPostId(), run.getCode());
        if (post.isEmpty()) continue;
        var at = post.get().getCreatedAt() == null ? now() : post.get().getCreatedAt();
        String body = post.get().getBody();
        answer.arrived(post.get().getId(), at, body == null ? 0 : body.length(), run.getCreatedAt());
        // 출처 표시 기본값(종합에서 모델이 다시 본다). 코디가 직접 몰지 않는 비서의 답이 질문과 맞지 않으면 다른 비서 한 곳에 넘긴다(묻기마다 한 번).
        answer.check(CodiAsk.NO_SOURCE, !CodiAsk.cited(body));
        if (!CodiAskAnswer.Route.RELAY.name().equals(answer.getRoute()) && CodiAsk.nonAnswer(body)) {
          answer.check(CodiAsk.OFF_TOPIC, true);
          if (offTopic == null) offTopic = answer;
        }
        answers.save(answer);
        run.answered(at);
        LOG.info("codi-metric ask_answer assistant={} seconds={}", answer.getAssistantId(), answer.getAnswerSeconds());
      }
      if (offTopic != null) {
        handOff(run, list, offTopic, principal != null ? principal : owners.get(run.getId()));
        answers.save(offTopic);
      }
      // 두 곳 묻기: 먼저 맞게 끝낸 답이 오면 그 비서로 정하고 다른 곳을 기다리지 않고 종합한다(다른 곳의 답도 오는 대로 적는다).
      boolean won = false;
      if (run.isTop2() && run.getWinnerAssistantId() == null) {
        var first = CodiAsk.firstPassing(list);
        if (first.isPresent() && run.win(first.get().getAssistantId())) {
          won = true;
          LOG.info("codi-metric ask_top2_winner assistant={} seconds={} category={}", first.get().getAssistantId(),
              first.get().getAnswerSeconds(), run.getCategory());
        }
      }
      boolean all = CodiAsk.allAnswered(list);
      if (all) run.allAnswered(list.stream().filter(CodiAskAnswer::answered).map(CodiAskAnswer::getAnsweredAt)
          .max(LocalDateTime::compareTo).orElse(now()));
      long elapsed = elapsed(run);
      boolean helpersBusy = list.stream().anyMatch(a -> CodiAskAnswer.State.WAITING.name().equals(a.getState())
          || CodiAskAnswer.State.SENDING.name().equals(a.getState()));
      boolean capped = elapsed >= run.getCapSeconds();
      if (run.getSummaryStartedAt() == null && (won || (all && !helpersBusy) || capped)) {
        if (capped) list.stream().filter(CodiAsk::expected).forEach(a -> {
          a.timedOut();
          answers.save(a);
        });
        summarize = run.beginSummary(now());
      }
      if (run.getSummaryDoneAt() != null) {
        for (var answer : list) {
          if (!answer.answered() || answer.isLateNoticed()) continue;
          if (answer.getAnsweredAt().isAfter(run.getSummaryStartedAt())) {
            answer.noticeLate();
            answers.save(answer);
            post(run, principal, "추가 답변 도착: " + answer.getAssistantName() + " (" + answer.getAnswerSeconds()
                + "초). 위 「비서들에게 묻는 중」에서 볼 수 있어요. 다시 종합이 필요하면 말해 주세요.");
          }
        }
      }
      runs.save(run);
    }
    if (summarize) {
      long id = given.getId();
      background.execute(() -> synthesize(id, principal));
    }
  }

  /**
   * 질문과 맞지 않는 답이 온 비서 대신 다른 비서 한 곳에 같은 질문을 넘긴다(묻기마다 한 번, 원장 규칙 2026-12-15: 다시 묻기든 넘기기든 한 번).
   * 카드에서 승인하지 않은 앱이라 코디가 보내지 않고 [지시 채우기] 단추(넘기기)로 둔다. 고르는 기준은 실제로 끝낸 기록({@link CodiAsk#handoffTarget}).
   * 넘긴 비서의 답도 맞지 않으면 더 넘기지 않고 「확인 필요」로 둔다. 넘길 곳이 없으면 아무것도 하지 않는다.
   */
  void handOff(CodiAskRun run, List<CodiAskAnswer> list, CodiAskAnswer off, AuthenticatedPrincipal owner) {
    if (owner == null || run.getSummaryStartedAt() != null || list.stream().anyMatch(a -> a.checked(CodiAsk.HANDED))) return;
    var exclude = new java.util.HashSet<String>();
    list.forEach(a -> exclude.add(a.getAssistantId()));
    var target = CodiAsk.handoffTarget(lineup.pool(run.getOwnerUserId()),
        CodiAsk.stats(answers.statRows(run.getOwnerUserId()), null), exclude);
    if (target.isEmpty()) return;
    var entry = target.get();
    String safe = forApps(run.getOwnerUserId(), run.getQuestion());
    String link = null;
    try {
      if (entry.join() == AssistantCatalog.Join.LINK)
        link = base + links.issueKeepingOthers(owner, run.getRoomId(), entry.roomLabel()).path();
    } catch (RuntimeException e) {
      LOG.warn("codi ask handoff link failed run={} assistant={}", run.getId(), entry.id(), e);
      return;
    }
    var made = answers.save(CodiAskAnswer.of(run.getId(), entry.id(), entry.name(), CodiAskAnswer.Route.HANDOFF,
        off.getAssistantName() + "의 답이 질문과 맞지 않아 " + entry.name() + "에게 넘겨요. 아래 단추로 보내 주세요."));
    made.check(CodiAsk.HANDED, true);
    answers.save(made);
    off.check(CodiAsk.HANDED, true);
    list.add(made);
    texts.computeIfAbsent(run.getId(), id -> new ConcurrentHashMap<>())
        .put(entry.id(), CodiAsk.instruction(entry, run.getRoomId(), run.getCode(), safe, link));
    LOG.info("codi-metric ask_handoff from={} to={}", off.getAssistantId(), entry.id());
  }

  /** 종합 의견 쓰기(한 번). 글 조각은 화면 조회에 바로 보이고, 끝나면 대화에 코디의 말로 올린다. */
  void synthesize(long runId, AuthenticatedPrincipal principal) {
    var run = runs.findById(runId).orElseThrow();
    var list = answers.findByRunIdOrderByIdAsc(runId);
    var all = CodiAsk.arrivalOrder(list);
    // 질문과 맞지 않는 답(다시 물어도·넘겨도 맞지 않음)은 종합에 넣지 않고 「확인 필요」로 둔다.
    var offTopic = all.stream().filter(a -> a.checked(CodiAsk.OFF_TOPIC)).toList();
    var arrived = all.stream().filter(a -> !a.checked(CodiAsk.OFF_TOPIC)).toList();
    for (var a : offTopic) {
      a.adopt(CodiAskAnswer.Adoption.NOT_USED, OFF_TOPIC_REASON);
      answers.save(a);
    }
    var missing = list.stream().filter(a -> !a.answered() && CodiAsk.expected(a) || CodiAskAnswer.State.TIMEOUT.name()
        .equals(a.getState())).map(CodiAskAnswer::getAssistantName).distinct().toList();
    String text;
    CodiAsk.Category category = CodiAsk.Category.OTHER;
    if (arrived.isEmpty() && !offTopic.isEmpty()) {
      text = "질문에 맞는 답이 없어요(" + String.join("·", offTopic.stream().map(CodiAskAnswer::getAssistantName).toList())
          + " — 확인 필요). 위 답을 직접 봐 주세요.";
    } else if (arrived.isEmpty()) {
      text = "아직 답한 비서가 없어요" + (missing.isEmpty() ? "." : "(" + String.join("·", missing) + ").")
          + " 답이 오면 위 「비서들에게 묻는 중」에 바로 보여 드릴게요.";
    } else {
      var inputs = new ArrayList<CodiAsk.AnswerInput>();
      for (var a : arrived) {
        String body = posts.findByIdAndRoomId(a.getAnswerPostId(), run.getRoomId()).map(AssistantRoomPost::getBody).orElse("");
        inputs.add(new CodiAsk.AnswerInput(a.getAssistantId(), a.getAssistantName(),
            a.getAnswerSeconds() == null ? 0 : a.getAnswerSeconds(), body));
      }
      var buffer = new StringBuilder();
      drafts.put(runId, buffer);
      CodiAsk.Synthesis result;
      try {
        var writer = synthesizer.getIfAvailable();
        if (writer == null) throw new IllegalStateException("no synthesizer");
        String raw = writer.write(CodiAsk.SYSTEM, CodiAsk.input(run.getQuestion(), inputs, missing,
            offTopic.stream().map(CodiAskAnswer::getAssistantName).toList()), delta -> {
          synchronized (buffer) {
            buffer.append(delta);
          }
        });
        result = CodiAsk.parse(raw);
      } catch (RuntimeException e) {
        LOG.warn("codi ask synthesis failed run={}: {}", runId, e.getClass().getSimpleName());
        result = new CodiAsk.Synthesis("", CodiAsk.Category.OTHER, Map.of());
      }
      text = result.text().isBlank()
          ? "종합 의견을 쓰지 못했어요. 위에 도착한 답(" + arrived.size() + "곳)을 먼저 봐 주세요."
          : result.text();
      category = result.category();
      if (category == CodiAsk.Category.OTHER && run.getCategory() != null) category = CodiAsk.Category.of(run.getCategory());
      for (var a : arrived) {
        var adopted = result.adoption().get(a.getAssistantId());
        if (adopted == null) continue;
        apply(a, adopted);
        answers.save(a);
      }
    }
    String finalText = text;
    var cat = category;
    synchronized (lock(runId)) {
      var fresh = runs.findById(runId).orElse(run);
      fresh.finishSummary(finalText, cat.slug, now());
      runs.save(fresh);
      drafts.remove(runId);
      LOG.info("codi-metric ask_done answered={} asked={} first_answer_s={} all_s={} summary_s={} total_s={}",
          arrived.size(), list.stream().filter(CodiAsk::expected).count(),
          CodiAsk.seconds(fresh.clockStart(), fresh.getFirstAnswerAt()),
          fresh.getAllAnsweredAt() == null ? -1 : CodiAsk.seconds(fresh.clockStart(), fresh.getAllAnsweredAt()),
          CodiAsk.seconds(fresh.getSummaryStartedAt(), fresh.getSummaryDoneAt()),
          CodiAsk.seconds(fresh.getCreatedAt(), fresh.getSummaryDoneAt()));
      post(fresh, principal, winnerLine(fresh, list) + "종합 의견 · 비서 " + arrived.size() + "곳\n" + finalText);
    }
  }

  static final String OFF_TOPIC_REASON = "확인 필요: 질문과 맞지 않는 답";

  /** 두 곳 묻기의 첫 줄: 먼저 맞게 끝낸 비서와 걸린 초, 이어서 할 일도 그 비서에게. 두 곳 묻기가 아니거나 아직 없으면 빈 글. */
  static String winnerLine(CodiAskRun run, List<CodiAskAnswer> list) {
    if (!run.isTop2() || run.getWinnerAssistantId() == null) return "";
    var winner = list.stream().filter(a -> a.getAssistantId().equals(run.getWinnerAssistantId())).findFirst().orElse(null);
    if (winner == null) return "";
    return "먼저 맞게 끝낸 비서: " + winner.getAssistantName()
        + (winner.getAnswerSeconds() == null ? "" : " (" + winner.getAnswerSeconds() + "초)")
        + ". 이어서 할 일도 " + winner.getAssistantName() + "에게 맡길게요(assistants에 " + winner.getAssistantId() + ").\n";
  }

  /** 종합의 판정을 그 비서 줄에: 질문과 맞지 않으면 「확인 필요」+미채택, 출처 판정이 있으면 「출처 없음」을 맞춘다. */
  static void apply(CodiAskAnswer answer, CodiAsk.Adopted adopted) {
    if (Boolean.FALSE.equals(adopted.relevant())) {
      answer.check(CodiAsk.OFF_TOPIC, true);
      answer.adopt(CodiAskAnswer.Adoption.NOT_USED, OFF_TOPIC_REASON);
    } else {
      answer.adopt(adopted.use(), adopted.why());
    }
    if (adopted.sourced() != null) answer.check(CodiAsk.NO_SOURCE, !adopted.sourced());
  }

  private void post(CodiAskRun run, AuthenticatedPrincipal principal, String text) {
    var box = inbox == null ? null : inbox.getIfAvailable();
    var who = principal != null ? principal : owners.get(run.getId());
    if (box == null || who == null) return;
    try {
      box.post(who, run.getAcademyId(), McpRedaction.withoutCredentials(text), List.of());
    } catch (RuntimeException e) {
      LOG.warn("codi ask chat post failed run={}: {}", run.getId(), e.getClass().getSimpleName());
    }
  }

  // ---------------------------------------------------------------- 화면

  /** 패널 조회(2초마다). 원장 본인 묻기만, 다른 계정은 404. 볼 때마다 답 도착을 맞춘다(서버가 다시 떠도 이어 간다). */
  public RunView view(AuthenticatedPrincipal owner, long askId) {
    var found = run(owner, askId);
    owners.putIfAbsent(found.getId(), owner);
    if (!CodiAskRun.Status.DONE.name().equals(found.getStatus())
        || open(answers.findByRunIdOrderByIdAsc(askId)) && elapsed(found) <= found.getCapSeconds() + LATE_WATCH_SECONDS)
      tick(found, owner);
    var run = runs.findById(askId).orElse(found);
    var list = answers.findByRunIdOrderByIdAsc(askId);
    var bodies = new LinkedHashMap<Long, String>();
    for (var a : list)
      if (a.answered())
        bodies.put(a.getAnswerPostId(),
            posts.findByIdAndRoomId(a.getAnswerPostId(), run.getRoomId()).map(AssistantRoomPost::getBody).orElse(""));
    long user = run.getOwnerUserId();
    var arrived = CodiAsk.arrivalOrder(list).stream()
        .map(a -> answerView(user, a, bodies.get(a.getAnswerPostId()), null, null)).toList();
    var instructions = texts.getOrDefault(askId, Map.of());
    var pending = list.stream().filter(a -> !a.answered())
        .map(a -> answerView(user, a, null, handoffText(run, a, instructions), dispatchText(a, instructions))).toList();
    long elapsed = elapsed(run);
    var waiting = CodiAsk.waiting(list);
    String status = null;
    if (run.getSummaryStartedAt() == null && elapsed >= run.getWaitSeconds() && !waiting.isEmpty())
      status = CodiAsk.statusLine(list);
    var draft = drafts.get(askId);
    String summary = run.getSummaryText();
    if (summary == null && draft != null) {
      synchronized (draft) {
        summary = CodiAsk.visible(draft.toString());
      }
    }
    var timings = new LinkedHashMap<String, Long>();
    timings.put("firstDispatch", secondsOrNull(run.getCreatedAt(), run.getFirstDispatchAt()));
    timings.put("firstAnswer", secondsOrNull(run.clockStart(), run.getFirstAnswerAt()));
    timings.put("allAnswered", secondsOrNull(run.clockStart(), run.getAllAnsweredAt()));
    timings.put("summary", secondsOrNull(run.getSummaryStartedAt(), run.getSummaryDoneAt()));
    Long total = run.getSummaryDoneAt() == null ? null : CodiAsk.seconds(run.getCreatedAt(), run.getSummaryDoneAt());
    return new RunView(run.getId(), CodiAsk.MARK + run.getCode(), run.getRoomId() == null ? 0 : run.getRoomId(), run.getStatus(),
        arrived, pending, waiting, status, summary,
        CodiAskRun.Status.SUMMARIZING.name().equals(run.getStatus()), !arrived.isEmpty(),
        CodiAsk.seconds(run.getCreatedAt(), now()), total, timings, run.getWaitSeconds(), run.getCapSeconds(), run.isTop2(),
        run.getWinnerAssistantId());
  }

  private AnswerView answerView(long user, CodiAskAnswer a, String body, String handoffText, String dispatchText) {
    Integer dispatch = a.getDispatchStartedAt() == null || a.getSentAt() == null ? null
        : (int) CodiAsk.seconds(a.getDispatchStartedAt(), a.getSentAt());
    var entry = lineup.find(user, a.getAssistantId());
    return new AnswerView(a.getAssistantId(), a.getAssistantName(), a.getState(), a.getRoute(), a.getNote(),
        a.getAnswerSeconds(), dispatch, a.getAnswerPostId(), body, a.getRating(), a.getAdoption(), a.getAdoptionReason(),
        handoffText, dispatchText, entry.map(AssistantCatalog.Entry::androidPackage).orElse(null),
        table.route(a.getAssistantId()).method().name(), CodiAsk.labels(a.getChecks()), CodiAsk.stageLine(a.getStages()));
  }

  /**
   * 코디 도우미가 지금 그 앱에 보내는 중이고 표가 공유 화면(SHARE_INTENT)이면, 코디 앱이 그 앱 입력칸을 먼저 채우도록 같은 지시문을 준다
   * (도우미는 채워진 칸을 보고 보내기만 누른다 — 빠름). 아니면 null.
   */
  private String dispatchText(CodiAskAnswer a, Map<String, String> instructions) {
    if (!CodiAskAnswer.Route.HELPER.name().equals(a.getRoute()) || !CodiAskAnswer.State.SENDING.name().equals(a.getState()))
      return null;
    if (table.route(a.getAssistantId()).method() != AskDispatchTable.Method.SHARE_INTENT) return null;
    return instructions.get(a.getAssistantId());
  }

  /** 넘기기 단추에 채울 지시문. 링크 비서의 링크는 서버가 다시 뜨면 메모리에서 사라지므로 MCP 비서만 다시 만든다. */
  private String handoffText(CodiAskRun run, CodiAskAnswer a, Map<String, String> instructions) {
    if (!CodiAskAnswer.Route.HANDOFF.name().equals(a.getRoute()) || CodiAskAnswer.State.TIMEOUT.name().equals(a.getState()))
      return null;
    String kept = instructions.get(a.getAssistantId());
    if (kept != null) return kept;
    var entry = lineup.find(run.getOwnerUserId(), a.getAssistantId()).orElse(null);
    if (entry == null || entry.join() != AssistantCatalog.Join.MCP || run.getQuestion() == null) return null;
    return CodiAsk.instruction(entry, run.getRoomId(), run.getCode(), forApps(run.getOwnerUserId(), run.getQuestion()), null);
  }

  /** 사용자가 [지시 채우기]로 그 앱을 열었다: 이제 그 비서의 답을 기다린다(보낸 곳에 든다). */
  public RunView handoffOpened(AuthenticatedPrincipal owner, long askId, String assistantId) {
    var run = run(owner, askId);
    synchronized (lock(askId)) {
      var answer = answer(askId, assistantId);
      if (CodiAskAnswer.Route.HANDOFF.name().equals(answer.getRoute()) && !answer.answered() && answer.getSentAt() == null) {
        answer.sending(now());
        answer.sent(now());
        answers.save(answer);
        run.dispatched(now());
        runs.save(run);
      }
    }
    return view(owner, askId);
  }

  /** 답 카드의 👍·👎(한 번 누름, 바꿀 수 있음, null이면 지움). */
  public void rate(AuthenticatedPrincipal owner, long askId, String assistantId, String rating) {
    run(owner, askId);
    CodiAskAnswer.Rating value = null;
    if (rating != null && !rating.isBlank()) {
      try {
        value = CodiAskAnswer.Rating.valueOf(rating.strip().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException e) {
        throw bad("rating은 UP·DOWN 또는 빈 값입니다.");
      }
    }
    synchronized (lock(askId)) {
      var answer = answer(askId, assistantId);
      if (!answer.answered()) throw new ResponseStatusException(HttpStatus.CONFLICT, "답이 온 뒤에 평가할 수 있어요.");
      answer.rate(value);
      answers.save(answer);
    }
  }

  /** 원장 본인의 비서별 모음(공개 아님). category가 있으면 그 분류만. */
  public StatsView stats(AuthenticatedPrincipal owner, String category) {
    long user = owner(owner);
    String slug = category == null || category.isBlank() ? null : CodiAsk.Category.of(category).slug;
    var categories = new ArrayList<Map<String, String>>();
    for (var c : CodiAsk.Category.values()) categories.add(Map.of("slug", c.slug, "label", c.label));
    return new StatsView(slug, categories, CodiAsk.stats(answers.statRows(user), slug),
        "원장 본인만 보는 모음이에요. 공개하려면 충분한 표본·공개한 방법·원장 승인이 필요해요.");
  }

  /** 비서 id → 이 원장의 지난 묻기 성적(모델이 비서를 고를 때 보는 것, 글 없음). {@link CodiAsk#trackRecords} */
  public Map<String, Map<String, Object>> trackRecords(AuthenticatedPrincipal owner) {
    return CodiAsk.trackRecords(answers.statRows(owner(owner)));
  }

  // ---------------------------------------------------------------- 도움

  private CodiAskRun run(AuthenticatedPrincipal owner, long askId) {
    return runs.findByIdAndOwnerUserId(askId, owner(owner))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "묻기를 찾을 수 없습니다."));
  }

  private CodiAskAnswer answer(long askId, String assistantId) {
    String id = assistantId == null ? "" : assistantId.strip().toLowerCase(Locale.ROOT);
    return answers.findByRunIdOrderByIdAsc(askId).stream().filter(a -> a.getAssistantId().equals(id)).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "이 묻기에 없는 비서입니다."));
  }

  /** 앱에 보내는 질문: 열쇠·전화·이메일·계좌·비서방 링크를 가리고, 학원 학생 이름도 가린다. 명단을 읽지 못하면 빈 값(지시문은 질문 번호만). */
  String forApps(long ownerUserId, String question) {
    String cleaned = McpRedaction.text(McpRedaction.withoutRoomLinks(McpRedaction.withoutCredentials(question)));
    var names = roster == null ? null : roster.getIfAvailable();
    if (names == null) return cleaned;
    try {
      var list = names.names(ownerUserId);
      return list == null ? "" : McpRedaction.maskNames(cleaned, list);
    } catch (RuntimeException unknown) {
      return "";
    }
  }

  static String question(String raw) {
    String value = raw == null ? "" : raw.strip();
    if (value.isEmpty() || value.length() > CodiAsk.QUESTION_LIMIT)
      throw bad("question(물을 내용)은 1~" + CodiAsk.QUESTION_LIMIT + "자로 써 주세요.");
    return value;
  }

  private String newCode(long user) {
    for (int i = 0; i < 5; i++) {
      String code = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
      if (!runs.existsByOwnerUserIdAndCode(user, code)) return code;
    }
    throw new ResponseStatusException(HttpStatus.CONFLICT, "잠시 후 다시 물어 주세요.");
  }

  private static String requestId(String input) {
    try {
      String canonical = input.toLowerCase(Locale.ROOT);
      if (UUID.fromString(canonical).toString().equals(canonical)) return canonical;
    } catch (IllegalArgumentException ignored) {
      // 아래
    }
    throw bad("requestId가 올바르지 않습니다.");
  }

  private Object lock(long runId) {
    return locks.computeIfAbsent(runId, id -> new Object());
  }

  long elapsed(CodiAskRun run) {
    return CodiAsk.seconds(run.clockStart(), now());
  }

  private static Long secondsOrNull(LocalDateTime from, LocalDateTime to) {
    return from == null || to == null ? null : CodiAsk.seconds(from, to);
  }

  LocalDateTime now() {
    return LocalDateTime.now(clock.withZone(ZoneOffset.UTC)).truncatedTo(ChronoUnit.MICROS);
  }

  private static long owner(AuthenticatedPrincipal principal) {
    if (principal == null || principal.userId() == null || !ROLES.contains(principal.role()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "원장 계정만 비서들에게 물을 수 있습니다.");
    return principal.userId();
  }

  private static ResponseStatusException bad(String reason) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
  }
}
