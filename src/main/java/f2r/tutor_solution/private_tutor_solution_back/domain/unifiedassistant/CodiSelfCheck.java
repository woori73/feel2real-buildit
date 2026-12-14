package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 코디 자동 점검(원장 승인 2026-12-14, 하루 3번 이상): 운영자(ADMIN) 원장의 실제 코디 대화 엔진에 학원 기본 업무 과제를 시키고,
 * 맞는 도구를 끝까지 썼는지와 답이 나왔는지를 기록한다. 점검 대화는 숨은 대화에서 돌고 끝나면 지운다. 읽기 과제만 시킨다.
 */
@Service
public class CodiSelfCheck {
  private static final Logger LOG = LoggerFactory.getLogger(CodiSelfCheck.class);
  static final int KEEP = 60;

  /** 과제 한 개: 코디에게 할 말과, 끝까지 마쳐야 하는 도구 단계 이름(CodiToolActivity 라벨). */
  record Task(String question, String expectedStep) {}

  static final List<Task> TASKS = List.of(
      new Task("출결부 반 목록 보여줘", "반과 수업 확인"),
      new Task("오늘 출결 알려줘", "출결 이력 확인"),
      new Task("이번 달 수강료 미납 현황 알려줘", "수강료 현황 확인"),
      new Task("이번 달 장부 요약해줘", "장부 요약 확인"));

  record Result(Instant at, String question, boolean ok, String reason, long millis) {}

  /** 점검 한 번을 실제로 돌리는 곳(시험에서는 가짜로 바꾼다). */
  interface Runner {
    CodiWorkAgent.Answer ask(AuthenticatedPrincipal owner, long academy, String question);
  }

  record Target(AuthenticatedPrincipal owner, long academy) {}

  private final boolean enabled;
  private final Runner runner;
  private final java.util.function.Supplier<List<Target>> targets;
  private final InstantSource clock;
  private final Deque<Result> recent = new ArrayDeque<>();

  @org.springframework.beans.factory.annotation.Autowired
  CodiSelfCheck(@Value("${codi.self-check.enabled:false}") boolean enabled, CodiAgentConversation conversation,
      JdbcTemplate db, UserRepository users) {
    this(enabled, conversation::selfCheck, () -> adminRooms(db, users), InstantSource.system());
  }

  CodiSelfCheck(boolean enabled, Runner runner, java.util.function.Supplier<List<Target>> targets, InstantSource clock) {
    this.enabled = enabled;
    this.runner = runner;
    this.targets = targets;
    this.clock = clock;
  }

  /** 코디에 연결(동의)한 운영자 원장의 학원 방. */
  private static List<Target> adminRooms(JdbcTemplate db, UserRepository users) {
    var rows = db.query("SELECT owner_id, academy_id FROM codi_agent_rooms WHERE grant_id IS NOT NULL AND academy_id>0",
        (r, n) -> new long[] {r.getLong(1), r.getLong(2)});
    var found = new ArrayList<Target>();
    for (var row : rows) {
      users.findById(row[0])
          .filter(u -> "ADMIN".equals(u.getRole().name()))
          .ifPresent(u -> found.add(new Target(
              new AuthenticatedPrincipal(u.getUserId(), u.getLoginId(), u.getRole().name()).forCodiAcademy(row[1]), row[1])));
    }
    return found;
  }

  /** 하루 세 번(서울 8:37·13:37·19:37). */
  @Scheduled(cron = "${codi.self-check.cron:0 37 8,13,19 * * *}", zone = "Asia/Seoul")
  public void scheduled() {
    if (!enabled) return;
    try {
      runAll();
    } catch (RuntimeException failure) {
      LOG.warn("Codi self-check skipped: {}", failure.getClass().getSimpleName());
    }
  }

  /** 모든 대상 방에 과제를 차례로 시킨다. 돌린 결과를 돌려준다. */
  List<Result> runAll() {
    var done = new ArrayList<Result>();
    for (var target : targets.get()) {
      for (var task : TASKS) {
        var result = runOne(target, task);
        done.add(result);
        LOG.info("Codi self-check task=\"{}\" ok={} reason={} ms={}", task.question(), result.ok(), result.reason(), result.millis());
        remember(result);
      }
    }
    return done;
  }

  Result runOne(Target target, Task task) {
    Instant started = clock.instant();
    try {
      var answer = runner.ask(target.owner(), target.academy(), task.question());
      long ms = Duration.between(started, clock.instant()).toMillis();
      return judge(task, answer, started, ms);
    } catch (RuntimeException failure) {
      long ms = Duration.between(started, clock.instant()).toMillis();
      String reason = failure instanceof org.springframework.web.server.ResponseStatusException status
          ? "http_" + status.getStatusCode().value() : failure.getClass().getSimpleName();
      return new Result(started, task.question(), false, reason, ms);
    }
  }

  /** 맞는 도구 단계를 끝까지(done) 마쳤고 답 글이 있으면 통과. */
  static Result judge(Task task, CodiWorkAgent.Answer answer, Instant at, long ms) {
    if (answer == null || answer.message() == null || answer.message().isBlank())
      return new Result(at, task.question(), false, "empty_reply", ms);
    var steps = answer.tools() == null ? List.<CodiToolActivity.Step>of() : answer.tools();
    boolean used = steps.stream().anyMatch(s -> task.expectedStep().equals(s.label()) && "done".equals(s.status()));
    if (!used) {
      boolean failed = steps.stream().anyMatch(s -> task.expectedStep().equals(s.label()));
      return new Result(at, task.question(), false, failed ? "tool_failed" : "tool_not_used", ms);
    }
    return new Result(at, task.question(), true, "ok", ms);
  }

  private synchronized void remember(Result result) {
    recent.addFirst(result);
    while (recent.size() > KEEP) recent.removeLast();
  }

  /** 최근 점검 결과(새것부터). */
  public synchronized List<Result> recent() {
    return List.copyOf(recent);
  }
}
