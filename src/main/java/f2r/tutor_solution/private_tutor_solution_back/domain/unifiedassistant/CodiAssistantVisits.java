package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantTaskBoard;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 코디가 비서 앱을 자주 찾아간다(원장 2026-12-16 「코디가 자주 피클 앱을 방문하여 피클에게 지시서를 남기면 된다」).
 * 비서방에서 앱으로만 들어오는 비서(피클 등)에게 맡긴 일이 있으면, 휴대폰을 사람이 쓰지 않는 때(홈 화면·코디 화면)에
 * 그 앱을 열어 지시서를 보내고(맡긴 일 자체가 승인이라 그 보내기 한 번은 묻지 않는다), 나중에 다시 가서 답을 읽어 비서방에 올린다.
 * 답 글이 올라가면 맡긴 일은 저절로 완료된다.
 */
@Component
class CodiAssistantVisits {
  private static final Logger LOG = LoggerFactory.getLogger(CodiAssistantVisits.class);
  static final String OWN_PACKAGE = "kr.co.feel2real.codi";
  /** 비서방 이름 → 휴대폰 앱 이름(설치 앱 목록에서 이 이름으로 찾는다). MCP로 직접 방을 읽는 비서는 넣지 않는다. */
  static final Map<String, String> APPS = Map.of(
      "피클", "피클", "pickle", "피클", "그록", "Grok", "grok", "Grok",
      "퍼플렉시티", "Perplexity", "perplexity", "Perplexity", "제미나이", "Gemini", "gemini", "Gemini");
  /** 같은 일을 다시 찾아가는 간격(답 기다리기). */
  static final Duration REVISIT = Duration.ofMinutes(30);
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

  private final AssistantTaskBoard board;
  private final AssistantRoomService rooms;
  private final PhoneTaskRunner phone;
  private final UserRepository users;
  private final CodiAppAccess access;
  private final InstantSource clock;
  private final boolean enabled;
  private final Map<Long, Instant> lastVisit = new ConcurrentHashMap<>();

  CodiAssistantVisits(AssistantTaskBoard board, AssistantRoomService rooms, PhoneTaskRunner phone, UserRepository users,
      CodiAppAccess access, InstantSource clock, @Value("${codi.assistant-visit.enabled:true}") boolean enabled) {
    this.board = board;
    this.rooms = rooms;
    this.phone = phone;
    this.users = users;
    this.access = access;
    this.clock = clock;
    this.enabled = enabled;
  }

  @Scheduled(fixedDelayString = "${codi.assistant-visit.every-ms:900000}",
      initialDelayString = "${codi.assistant-visit.initial-ms:180000}")
  void visit() {
    if (!enabled || !awake(clock.instant())) return;
    try {
      for (var v : due(board.visits(), lastVisit, clock.instant())) go(v);
    } catch (RuntimeException e) {
      LOG.warn("assistant visit skipped: {}", e.getClass().getSimpleName());
    }
  }

  /** 주인마다 이번에 찾아갈 일 하나(앱이 있는 비서, 마지막 방문에서 REVISIT 지남, 넘기기 먼저). */
  static List<AssistantTaskBoard.Visit> due(List<AssistantTaskBoard.Visit> open, Map<Long, Instant> last, Instant now) {
    var pick = new LinkedHashMap<Long, AssistantTaskBoard.Visit>();
    for (var v : open) {
      if (app(v.assignee()) == null) continue;
      var at = last.get(v.taskId());
      if (at != null && Duration.between(at, now).compareTo(REVISIT) < 0) continue;
      var had = pick.get(v.ownerUserId());
      if (had == null || "IN_PROGRESS".equals(had.status()) && "REQUESTED".equals(v.status())) pick.put(v.ownerUserId(), v);
    }
    return List.copyOf(pick.values());
  }

  private void go(AssistantTaskBoard.Visit v) {
    long user = v.ownerUserId();
    if (!phone.ready(user) || phone.snapshot(user).runningGoal() != null) return;
    if (!idle(phone.foregroundPackage(user))) return;
    var owner = users.findById(user)
        .map(u -> new AuthenticatedPrincipal(u.getUserId(), u.getLoginId(), u.getRole().name())).orElse(null);
    Long academy = owner == null ? null : access.workspace(owner);
    if (academy == null) return;
    String app = app(v.assignee());
    lastVisit.put(v.taskId(), clock.instant());
    boolean deliver = "REQUESTED".equals(v.status());
    String goal = deliver ? deliverGoal(app, v.handoff()) : collectGoal(app, v.code());
    var grant = deliver ? new PhoneTaskRunner.SendGrant(v.handoff(), null, app) : null;
    var handled = new java.util.concurrent.atomic.AtomicBoolean();
    java.util.function.Consumer<PhoneTaskRunner.Result> onDone = r -> {
      if (r == null || !handled.compareAndSet(false, true)) return;
      finished(owner, v, deliver, r);
    };
    var now = phone.start(user, academy, goal, "assistant-visit:" + v.code(), Duration.ofMillis(1), onDone, grant);
    if (now != null && now.status() != PhoneTaskRunner.Status.RUNNING) onDone.accept(now);
    LOG.info("codi-metric assistant_visit kind={} app={}", deliver ? "deliver" : "collect", app);
  }

  private void finished(AuthenticatedPrincipal owner, AssistantTaskBoard.Visit v, boolean deliver,
      PhoneTaskRunner.Result r) {
    if (r.status() != PhoneTaskRunner.Status.DONE) return;
    if (deliver && sent(r.summary())) board.sentByCodi(v.ownerUserId(), v.taskId());
    String said = answer(r.summary());
    if (said == null) return;
    if (deliver) board.sentByCodi(v.ownerUserId(), v.taskId());
    rooms.postAsRelay(owner, v.roomId(), UUID.randomUUID().toString(), v.assignee(),
        "#작업-" + v.code() + " 결과(코디가 " + app(v.assignee()) + " 앱에서 읽어 옮김)\n" + said, v.taskPostId());
  }

  /** 사람이 휴대폰을 쓰는 중이 아닌가: 홈 화면(런처)이거나 코디 화면. 모르면 쓰는 중으로 본다. */
  static boolean idle(String pkg) {
    if (pkg == null || pkg.isBlank()) return false;
    String p = pkg.toLowerCase(java.util.Locale.ROOT);
    return p.equals(OWN_PACKAGE) || p.contains("launcher") || p.endsWith(".home") || p.contains(".home.");
  }

  /** 밤에는 휴대폰을 건드리지 않는다(7시~23시). */
  static boolean awake(Instant now) {
    int hour = now.atZone(SEOUL).getHour();
    return hour >= 7 && hour < 23;
  }

  static String app(String assignee) {
    return assignee == null ? null : APPS.get(assignee.strip().toLowerCase(java.util.Locale.ROOT));
  }

  static String deliverGoal(String app, String handoff) {
    return "「" + app + "」 앱을 열어 대화 입력칸(새 대화가 있으면 새 대화)에 아래 지시서를 한 글자도 바꾸지 말고 그대로 넣고 보내세요."
        + " 보낸 뒤 답이 1~2분 안에 다 나오면 끝까지 읽어 phone_done(result=\"답: \" + 답 전문)으로 끝내고,"
        + " 오래 걸리면 phone_done(result=\"보냄\")으로 끝내세요. 다른 대화는 열지 않습니다.\n지시서:\n" + handoff;
  }

  static String collectGoal(String app, String code) {
    return "「" + app + "」 앱을 열어 「#작업-" + code + "」 지시서를 보낸 대화를 찾아 그 답을 끝까지 읽으세요."
        + " 답이 다 나왔으면 phone_done(result=\"답: \" + 답 전문), 아직이면 phone_done(result=\"아직\")으로 끝내세요."
        + " 보내기·결제·삭제는 하지 않고 다른 대화는 열지 않습니다.";
  }

  /** 넘기기 결과가 「보냄」 또는 답을 받음. */
  static boolean sent(String summary) {
    if (summary == null) return false;
    String s = summary.strip();
    return s.startsWith("보냄") || s.startsWith("답:") || s.startsWith("완료");
  }

  /** 결과 줄에서 비서의 답(「답:」 뒤). 없으면 null. */
  static String answer(String summary) {
    if (summary == null) return null;
    int at = summary.indexOf("답:");
    if (at < 0) return null;
    String said = summary.substring(at + 2).strip();
    return said.isEmpty() ? null : said;
  }
}
