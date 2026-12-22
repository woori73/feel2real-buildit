package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 비서방 맡긴 일 판.
 *
 * <ul>
 *   <li>맡기기: 코디가 원장 승인 뒤 원장의 비서방에 「[코디 위임 #작업-코드] 비서에게 …」 글을 올리고 일 하나를 만든다.
 *       지시 글에 열쇠·비밀번호·전화번호·이메일 형태가 있으면 거절한다(가려서 올리지 않고 아예 받지 않음).</li>
 *   <li>완료: 그 비서(외부 연결·비서 링크·코디 전달 글)가 맡긴 글에 답글(replyTo)로, 또는 「#작업-코드」를 적어 글을 올리면 서버가 바로 완료로 바꾼다.
 *       원장·코디 글과 맡지 않은 다른 비서의 글은 결과로 세지 않는다(원장 승인 2026-12-22).</li>
 *   <li>시간 초과: 기한이 지나도 답이 없으면 TIMED_OUT(부드러운 다시 부탁 카드). 늦게라도 답이 오면 완료.</li>
 *   <li>모든 조회·변경은 원장 계정 단위다. 다른 계정의 일은 없는 것처럼 404.</li>
 * </ul>
 */
@Service
public class AssistantTaskBoard {
  private static final Logger LOG = LoggerFactory.getLogger(AssistantTaskBoard.class);
  public static final int INSTRUCTION_LIMIT = 1000;
  public static final int DEFAULT_DUE_MINUTES = 120;
  public static final int MIN_DUE_MINUTES = 10;
  public static final int MAX_DUE_MINUTES = 4320;
  /** 맡긴 글과 결과 글을 잇는 표시. 글 안에 「#작업-a1b2c3」로 쓴다. */
  public static final String MARK = "#작업-";
  public static final String DEFAULT_ROOM_TITLE = "내 비서방";
  static final int PREVIEW = 120;
  static final int RESULT_CARD_DAYS = 3;
  private static final Set<String> RESULT_AUTHORS = Set.of(AssistantRoomPost.AuthorKind.AI_CONNECTOR.name(),
      AssistantRoomPost.AuthorKind.AI_LINK.name(), AssistantRoomPost.AuthorKind.RELAYED.name());

  public record TaskView(long taskId, String code, long roomId, long taskPostId, String assignee, String instruction,
      String expectedOutput, String status, Long resultPostId, String resultAuthor, String resultPreview, String dueAt,
      String createdAt, String updatedAt) {}

  /** 맡기기 결과. handoffMessage는 그 비서 앱에 넘길 글(휴대폰 넘기기 카드용), woken은 비서 깨우기 장치가 보냈는가. */
  public record Assigned(TaskView task, String handoffMessage, boolean woken) {}

  /** 코디 「먼저 알리기」 카드 재료. kind = DONE(결과 도착) 또는 LATE(시간 초과). */
  public record Card(String kind, TaskView task) {}

  private final AssistantTaskRepository tasks;
  private final AssistantRoomService rooms;
  private final AssistantRoomPostRepository posts;
  private final ObjectProvider<AssistantTaskWaker> waker;
  private final Clock clock;

  @Autowired
  public AssistantTaskBoard(AssistantTaskRepository tasks, AssistantRoomService rooms, AssistantRoomPostRepository posts,
      ObjectProvider<AssistantTaskWaker> waker) {
    this(tasks, rooms, posts, waker, Clock.systemUTC());
  }

  AssistantTaskBoard(AssistantTaskRepository tasks, AssistantRoomService rooms, AssistantRoomPostRepository posts,
      ObjectProvider<AssistantTaskWaker> waker, Clock clock) {
    this.tasks = tasks;
    this.rooms = rooms;
    this.posts = posts;
    this.waker = waker;
    this.clock = clock;
  }

  /**
   * 맡기기(코디가 원장 승인 뒤 부른다). roomId가 없으면 가장 최근 열린 방, 없으면 「내 비서방」을 만든다.
   * 같은 requestId 재시도는 같은 일을 돌려준다.
   */
  @Transactional
  public Assigned assign(AuthenticatedPrincipal owner, Long roomId, String assignee, String instruction,
      String expectedOutput, Integer dueMinutes, String requestId) {
    long user = ownerId(owner);
    String request = requestId(requestId);
    var existing = tasks.findByOwnerUserIdAndRequestId(user, request);
    if (existing.isPresent()) return new Assigned(view(existing.get()), handoff(existing.get()), false);
    String name = AssistantRoomService.relayName(assignee);
    String text = instruction(instruction);
    var output = output(expectedOutput);
    int minutes = dueMinutes == null ? DEFAULT_DUE_MINUTES : dueMinutes;
    if (minutes < MIN_DUE_MINUTES || minutes > MAX_DUE_MINUTES)
      throw bad("dueMinutes는 " + MIN_DUE_MINUTES + "~" + MAX_DUE_MINUTES + "분입니다.");
    long room = roomId != null ? rooms.room(owner, roomId).getId() : defaultRoom(owner);
    String code = newCode(user);
    var post = rooms.postAsCodi(owner, room, request, taskPost(name, text, output, code), null);
    var now = now();
    var task = tasks.save(AssistantTask.requested(user, room, post.postId(), code, name, text, output, request,
        now.plusMinutes(minutes), now));
    boolean woken = wake(owner, task);
    if (woken) {
      task.move(AssistantTask.Status.IN_PROGRESS, now);
      tasks.save(task);
    }
    LOG.info("codi-metric assistant_task_assign output={} woken={}", output, woken);
    return new Assigned(view(task), handoff(task), woken);
  }

  /** 최근 맡긴 일 20개(새것부터). 보기 전에 답글·시간 초과를 맞춘다. */
  @Transactional
  public List<TaskView> list(AuthenticatedPrincipal owner) {
    long user = ownerId(owner);
    var found = tasks.findTop20ByOwnerUserIdOrderByIdDesc(user);
    found.forEach(this::reconcile);
    return found.stream().map(this::view).toList();
  }

  @Transactional
  public TaskView status(AuthenticatedPrincipal owner, long taskId) {
    var task = task(owner, taskId);
    reconcile(task);
    return view(task);
  }

  /** 코디가 휴대폰에서 그 비서 앱을 찾아가 할 일 하나(넘기기 REQUESTED · 답 가져오기 IN_PROGRESS). handoff 는 앱에 넣을 지시서. */
  public record Visit(long taskId, long ownerUserId, long roomId, long taskPostId, String code, String assignee,
      String status, String handoff) {}

  /** 기한 전 열린 일(요청됨·진행 중) — 코디가 비서 앱을 자주 찾아가 지시서를 남기고 답을 가져온다(원장 2026-12-16). */
  @Transactional(readOnly = true)
  public List<Visit> visits() {
    return tasks.findTop100ByStatusInAndDueAtAfterOrderByIdAsc(
            Set.of(AssistantTask.Status.REQUESTED.name(), AssistantTask.Status.IN_PROGRESS.name()), now()).stream()
        .map(t -> new Visit(t.getId(), t.getOwnerUserId(), t.getRoomId(), t.getTaskPostId(), t.getCode(), t.getAssignee(),
            t.getStatus(), handoff(t)))
        .toList();
  }

  /** 코디가 그 비서 앱에 지시서를 보냈다: 요청됨 → 진행 중(주인 확인). */
  @Transactional
  public void sentByCodi(long ownerUserId, long taskId) {
    tasks.findByIdAndOwnerUserId(taskId, ownerUserId).ifPresent(task -> {
      if (AssistantTask.Status.REQUESTED.name().equals(task.getStatus())) {
        task.move(AssistantTask.Status.IN_PROGRESS, now());
        tasks.save(task);
      }
    });
  }

  /** 비서에게 보냈다(휴대폰 넘기기 카드에서 그 앱을 열었음): 요청됨 → 진행 중. */
  @Transactional
  public TaskView markSent(AuthenticatedPrincipal owner, long taskId) {
    var task = task(owner, taskId);
    if (AssistantTask.Status.REQUESTED.name().equals(task.getStatus())) {
      task.move(AssistantTask.Status.IN_PROGRESS, now());
      tasks.save(task);
    }
    return view(task);
  }

  /** 사용자가 이 일을 그만둔다(비서가 못 하겠다고 했거나 다른 길로 함): 열린 일 → 실패. */
  @Transactional
  public TaskView fail(AuthenticatedPrincipal owner, long taskId) {
    var task = task(owner, taskId);
    if (task.open()) {
      task.move(AssistantTask.Status.FAILED, now());
      tasks.save(task);
    }
    return view(task);
  }

  /** 새 글이 오면 그 방의 열린 일 중 이 글이 결과인 것을 바로 완료로 바꾼다. 실패해도 글 저장은 그대로다. */
  @EventListener
  @Transactional
  public void onPosted(AssistantRoomPosted event) {
    try {
      var open = tasks.findByRoomIdAndStatusIn(event.roomId(), AssistantTask.OPEN);
      if (open.isEmpty()) return;
      var post = posts.findByIdAndRoomId(event.postId(), event.roomId());
      if (post.isEmpty()) return;
      for (var task : open) {
        if (answers(task, post.get())) {
          task.done(post.get().getId(), now());
          tasks.save(task);
          LOG.info("codi-metric assistant_task_done via=event");
        }
      }
    } catch (RuntimeException e) {
      LOG.warn("assistant task reconcile skipped: {}", e.getClass().getSimpleName());
    }
  }

  /** 「먼저 알리기」 카드: 최근 결과가 온 일(DONE)과 시간 초과된 일(LATE). 숨기기는 화면 알림 숨김 표가 맡는다. */
  @Transactional
  public List<Card> cards(AuthenticatedPrincipal owner) {
    long user = ownerId(owner);
    var out = new ArrayList<Card>();
    for (var task : tasks.findTop20ByOwnerUserIdAndUpdatedAtAfterOrderByIdDesc(user, now().minusDays(RESULT_CARD_DAYS))) {
      reconcile(task);
      if (AssistantTask.Status.DONE.name().equals(task.getStatus())) out.add(new Card("DONE", view(task)));
      else if (AssistantTask.Status.TIMED_OUT.name().equals(task.getStatus())) out.add(new Card("LATE", view(task)));
    }
    return out;
  }

  /** 열린 일 하나를 지금 상태로 맞춘다: 놓친 답글 → 완료, 닫힌 방 → 실패, 기한 지남 → 시간 초과. */
  void reconcile(AssistantTask task) {
    if (!task.open()) return;
    var now = now();
    var reply = posts.findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(task.getRoomId(), task.getTaskPostId()).stream()
        .filter(p -> answers(task, p)).findFirst();
    if (reply.isPresent()) {
      task.done(reply.get().getId(), now);
    } else if (rooms.roomById(task.getRoomId()).map(r -> !r.isOpen()).orElse(true)) {
      task.move(AssistantTask.Status.FAILED, now);
    } else if (!AssistantTask.Status.TIMED_OUT.name().equals(task.getStatus()) && !now.isBefore(task.getDueAt())) {
      task.move(AssistantTask.Status.TIMED_OUT, now);
      LOG.info("codi-metric assistant_task_timeout");
    } else {
      return;
    }
    tasks.save(task);
  }

  /** 이 글이 맡긴 일의 결과인가: 같은 방, 맡긴 글 뒤, 비서 글(원장·코디 글 제외), 맡은 그 비서의 글(코디 전달 포함), 맡긴 글에 단 답글이거나 「#작업-코드」를 적음. */
  static boolean answers(AssistantTask task, AssistantRoomPost post) {
    if (!task.getRoomId().equals(post.getRoomId()) || post.getId() == null || post.getId() <= task.getTaskPostId())
      return false;
    if (!RESULT_AUTHORS.contains(post.getAuthorKind())) return false;
    // 다른 비서가 작업 표시를 옮겨 적거나 남의 일에 답글을 달아도 완료로 세지 않는다.
    if (!assistant(task.getAssignee()).equals(assistant(post.getAuthorLabel()))) return false;
    return task.getTaskPostId().equals(post.getReplyTo())
        || post.getBody() != null && post.getBody().toLowerCase(Locale.ROOT).contains(MARK + task.getCode());
  }

  /** 같은 비서를 부르는 여러 이름. 표에 없는 이름은 띄어쓰기·대소문자만 빼고 그대로 견준다. */
  private static final java.util.Map<String, String> SAME_ASSISTANT = java.util.Map.ofEntries(
      java.util.Map.entry("클로드", "claude"), java.util.Map.entry("챗지피티", "chatgpt"), java.util.Map.entry("챗gpt", "chatgpt"),
      java.util.Map.entry("뮤즈", "muse"), java.util.Map.entry("metamuse", "muse"), java.util.Map.entry("ai비서뮤즈", "muse"),
      java.util.Map.entry("피클", "pickle"), java.util.Map.entry("그록", "grok"), java.util.Map.entry("퍼플렉시티", "perplexity"),
      java.util.Map.entry("제미나이", "gemini"), java.util.Map.entry("제미니", "gemini"), java.util.Map.entry("버드", "네이버버드"),
      java.util.Map.entry("에이닷", "에이닷올"), java.util.Map.entry("톡톡박사", "카카오톡톡박사"),
      java.util.Map.entry("이음큐브", "kt이음큐브"));

  static String assistant(String name) {
    String plain = name == null ? "" : name.replace(AssistantRoomService.RELAY_SUFFIX, "")
        .replaceAll("\\([^)]*\\)|\\s+", "").toLowerCase(Locale.ROOT);
    return SAME_ASSISTANT.getOrDefault(plain, plain);
  }

  /** 비서방에 올라가는 맡기기 글. 원장 대신 코디가 쓴 지시이며 자동 지시라는 사실을 드러낸다(「[코디 위임]」). */
  static String taskPost(String assignee, String instruction, AssistantTask.Output output, String code) {
    return "[코디 위임 " + MARK + code + "] " + assignee + "에게\n" + instruction + "\n원하는 결과: " + outputLabel(output)
        + "\n마치면 이 글에 답글로 결과를 올려 주세요(답글이 어려우면 글에 " + MARK + code + "를 적어 주세요)."
        + " 로그인·결제·보내기는 사람이 직접 합니다.";
  }

  /**
   * 휴대폰의 그 비서 앱에 넘길 글. 앱 안의 비서는 비서방에 올리거나 공유를 누를 수 없으므로(2026-12-17 제미나이 「못 올린다」),
   * 결과를 그 대화에 글로 남기게 하고 코디가 나중에 찾아가 읽어 비서방에 옮긴다(CodiAssistantVisits).
   */
  static String handoff(AssistantTask task) {
    var output = AssistantTask.Output.valueOf(task.getExpectedOutput());
    return "[코디 위임 " + MARK + task.getCode() + "]\n" + task.getInstruction() + "\n원하는 결과: " + outputLabel(output)
        + "\n찾기·내려받기·정리만 해 주세요. 보내기·결제·삭제는 하지 않습니다. 로그인이 필요하면 사용자가 직접 합니다."
        + "\n결과는 이 대화에 글로 끝까지 남겨 주세요(" + MARK + task.getCode() + " 포함)."
        + " 비서방에 직접 올리거나 공유를 누르지 않아도 됩니다. 코디가 이 대화를 읽어 비서방에 옮깁니다.";
  }

  static String outputLabel(AssistantTask.Output output) {
    return switch (output) {
      case TEXT -> "글로 정리";
      case FILE -> "파일(첨부)";
      case LEDGER_FILE -> "장부에 넣을 거래내역 파일(엑셀·CSV)";
    };
  }

  /** 지시 글: 1~1000자. 열쇠·비밀번호·전화번호·이메일 형태가 있으면 받지 않는다(바깥 비서에게 가는 글이다). */
  static String instruction(String raw) {
    String value = raw == null ? "" : raw.strip();
    if (value.isEmpty() || value.length() > INSTRUCTION_LIMIT)
      throw bad("instruction(맡길 일)은 1~" + INSTRUCTION_LIMIT + "자로 써 주세요.");
    if (!value.equals(McpRedaction.text(McpRedaction.withoutCredentials(value))))
      throw bad("맡기는 글에는 비밀번호·열쇠·전화번호·이메일을 넣지 않습니다. 로그인은 사용자가 그 비서 앱에서 직접 합니다.");
    return value;
  }

  static AssistantTask.Output output(String raw) {
    if (raw == null || raw.isBlank()) return AssistantTask.Output.TEXT;
    try {
      return AssistantTask.Output.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw bad("expectedOutput은 TEXT·FILE·LEDGER_FILE 중 하나입니다.");
    }
  }

  private boolean wake(AuthenticatedPrincipal owner, AssistantTask task) {
    var device = waker == null ? null : waker.getIfAvailable();
    if (device == null) return false;
    try {
      return device.wake(owner, task.getAssignee(), handoff(task));
    } catch (RuntimeException e) {
      LOG.warn("assistant task wake skipped: {}", e.getClass().getSimpleName());
      return false;
    }
  }

  private long defaultRoom(AuthenticatedPrincipal owner) {
    var open = rooms.list(owner, true);
    if (!open.isEmpty()) return open.getFirst().roomId();
    return rooms.create(owner, DEFAULT_ROOM_TITLE, "", null).roomId();
  }

  private String newCode(long user) {
    for (int i = 0; i < 5; i++) {
      String code = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
      if (!tasks.existsByOwnerUserIdAndCode(user, code)) return code;
    }
    throw new ResponseStatusException(HttpStatus.CONFLICT, "잠시 후 다시 맡겨 주세요.");
  }

  private AssistantTask task(AuthenticatedPrincipal owner, long taskId) {
    return tasks.findByIdAndOwnerUserId(taskId, ownerId(owner))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "맡긴 일을 찾을 수 없습니다."));
  }

  TaskView view(AssistantTask task) {
    Optional<AssistantRoomPost> result = task.getResultPostId() == null ? Optional.empty()
        : posts.findByIdAndRoomId(task.getResultPostId(), task.getRoomId());
    return new TaskView(task.getId() == null ? 0 : task.getId(), task.getCode(), task.getRoomId(), task.getTaskPostId(),
        task.getAssignee(), task.getInstruction(), task.getExpectedOutput(), task.getStatus(), task.getResultPostId(),
        result.map(AssistantRoomPost::getAuthorLabel).orElse(null), result.map(p -> preview(p.getBody())).orElse(null),
        AssistantRoomService.kst(task.getDueAt()), AssistantRoomService.kst(task.getCreatedAt()),
        AssistantRoomService.kst(task.getUpdatedAt()));
  }

  /** 결과 글 첫 줄(최대 120자). */
  static String preview(String body) {
    if (body == null) return null;
    String first = body.strip().split("\n", 2)[0].strip();
    return first.length() <= PREVIEW ? first : first.substring(0, PREVIEW) + "…";
  }

  private static long ownerId(AuthenticatedPrincipal owner) {
    if (owner == null || owner.userId() == null || !Set.of("TUTOR", "ADMIN").contains(owner.role()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "원장 계정만 비서에게 일을 맡길 수 있습니다.");
    return owner.userId();
  }

  private static String requestId(String input) {
    try {
      String canonical = input == null ? "" : input.toLowerCase(Locale.ROOT);
      if (UUID.fromString(canonical).toString().equals(canonical)) return canonical;
    } catch (IllegalArgumentException ignored) {
      // 아래에서 같은 안내로 거절한다.
    }
    throw bad("requestId는 새 UUID로 보내 주세요(재시도에는 같은 값).");
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock.withZone(ZoneOffset.UTC)).truncatedTo(ChronoUnit.MICROS);
  }

  private static ResponseStatusException bad(String reason) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
  }
}
