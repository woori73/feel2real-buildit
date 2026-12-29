package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.EachServer;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneNotice;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 버드 카페 초안 올리기(원장 2026-12-17 「버드가 초안을 직접 올릴 수 있게 보내면 코디가 나를 대신해 링크로 가서 보내기. 나는 사후 점검」).
 * 버드는 네이버 정책으로 카페 글을 30분마다 살펴 댓글 초안만 만들고 올리지는 못한다. 버드 알림(카페·댓글·초안)이 오면 코디가 기억해 두었다가,
 * 원장이 휴대폰을 쓰지 않을 때(홈·코디 화면, 7~23시) 코디 손으로 버드 대화의 링크를 눌러 그 글에 초안을 댓글로 「등록」한다.
 * 올린 결과(글 제목·댓글)는 비서방에 「버드 카페 댓글 · 코디 올림」으로 남겨 원장이 나중에 보고 고친다.
 */
@Component
class CodiCafeReplies {
  private static final Logger LOG = LoggerFactory.getLogger(CodiCafeReplies.class);
  static final String NAME = "버드 카페 댓글";

  private final PhoneTaskRunner phone;
  private final AssistantRoomService rooms;
  private final UserRepository users;
  private final CodiAppAccess access;
  private final InstantSource clock;
  private final boolean enabled;
  /** 주인 → 처음 받은 버드 카페 알림 시각(올리기 전까지 하나만). */
  private final Map<Long, Instant> waiting = new ConcurrentHashMap<>();

  CodiCafeReplies(PhoneTaskRunner phone, AssistantRoomService rooms, UserRepository users, CodiAppAccess access,
      InstantSource clock, @Value("${codi.cafe-reply.enabled:true}") boolean enabled) {
    this.phone = phone;
    this.rooms = rooms;
    this.users = users;
    this.access = access;
    this.clock = clock;
    this.enabled = enabled;
  }

  @EventListener
  void received(PhoneNotice event) {
    var n = event.notice();
    if (enabled && budCafe(n.app(), n.title(), n.text())) waiting.putIfAbsent(event.userId(), clock.instant());
  }

  @EachServer
  @Scheduled(fixedDelayString = "${codi.cafe-reply.every-ms:120000}", initialDelayString = "${codi.cafe-reply.initial-ms:150000}")
  void post() {
    if (!enabled || !CodiAssistantVisits.awake(clock.instant())) return;
    for (Long user : waiting.keySet()) {
      try {
        go(user);
      } catch (RuntimeException e) {
        LOG.warn("cafe reply skipped: {}", e.getClass().getSimpleName());
      }
    }
  }

  private void go(long user) {
    if (!phone.ready(user) || phone.snapshot(user).runningGoal() != null) return;
    if (!CodiAssistantVisits.idle(phone.foregroundPackage(user))) return;
    var owner = users.findById(user)
        .map(u -> new AuthenticatedPrincipal(u.getUserId(), u.getLoginId(), u.getRole().name())).orElse(null);
    Long academy = owner == null ? null : access.workspace(owner);
    if (academy == null || waiting.remove(user) == null) return;
    var handled = new AtomicBoolean();
    java.util.function.Consumer<PhoneTaskRunner.Result> onDone = r -> {
      if (r != null && handled.compareAndSet(false, true)) finished(owner, r);
    };
    var now = phone.start(user, academy, GOAL, "cafe-reply", Duration.ofMillis(1), onDone);
    if (now != null && now.status() != PhoneTaskRunner.Status.RUNNING) onDone.accept(now);
    LOG.info("codi-metric cafe_reply started");
  }

  private void finished(AuthenticatedPrincipal owner, PhoneTaskRunner.Result r) {
    String said = report(r.status() == PhoneTaskRunner.Status.DONE, r.summary());
    if (said == null) return;
    long room = rooms.ensureDefault(owner).roomId();
    rooms.postAsRelay(owner, room, UUID.randomUUID().toString(), NAME, said, null);
  }

  /** 버드가 보낸 카페 댓글 초안 알림인가. */
  static boolean budCafe(String app, String title, String text) {
    if (app == null || !app.contains("버드")) return false;
    String all = (title == null ? "" : title) + " " + (text == null ? "" : text);
    return all.contains("카페") || all.contains("댓글");
  }

  /** 비서방에 남길 글. 올릴 초안이 없었으면 남기지 않는다(null). */
  static String report(boolean done, String summary) {
    String s = summary == null ? "" : summary.strip();
    if (done && (s.isEmpty() || s.startsWith("없음"))) return null;
    return (done ? "코디가 부실차주 카페에 버드 초안을 올렸어요(원장님 사후 점검용).\n" : "코디가 버드 카페 초안을 올리지 못했어요.\n") + s;
  }

  static final String GOAL = "「버드」 앱을 열어 가장 최근 대화에서 부실차주 카페 댓글 초안과 그 카페 글 링크를 찾으세요."
      + " 링크를 눌러 그 카페 글을 열고, 글 아래 댓글 입력칸에 초안을 한 글자도 바꾸지 말고 넣은 뒤 「등록」을 누르세요."
      + " 초안이 여러 개면 글마다 같은 방법으로 올립니다. 그 글에 같은 댓글이 이미 있으면 다시 올리지 않습니다."
      + " 링크가 없으면 버드 대화의 글 제목으로 네이버 카페 앱의 부실차주 카페에서 같은 제목 글을 찾고, 못 찾으면 다른 글에 쓰지 말고 멈춥니다."
      + " 끝나면 phone_done(result=\"글: 제목 / 댓글: 올린 글 전문\"을 글마다 한 줄씩)으로 끝내고,"
      + " 올릴 초안이 없으면 phone_done(result=\"없음\")으로 끝내세요. 로그인·비밀번호 화면이 나오면 멈춥니다.";
}
