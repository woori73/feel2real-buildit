package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 코디 한 턴(질문 → 답)을 HTTP 연결과 떼어 서버 작업으로 돌린다. 원장이 다른 앱으로 넘어가 화면·연결이 끊겨도
 * 작업은 끝까지 돌고 답은 대화에 저장된다. 같은 requestId(턴 id)로 다시 오면 새로 돌리지 않고 같은 작업에 붙는다.
 *
 * <p>화면은 스트림(진행 글·도구 단계)을 받거나, 돌아온 뒤 {@link #find}로 상태만 읽어 이어 붙는다. 기억은 이 서버
 * 메모리에만 있으므로 끝난 작업은 {@link #KEEP} 동안만 남긴다. 그 뒤에는 대화 DB에 저장된 답으로 확인한다.
 */
@Component
class CodiTurnJobs {
  /** 끝난 작업의 진행 글·카드를 다시 붙는 화면에 보여 줄 시간. 그 뒤에는 저장된 대화로 확인한다. */
  static final Duration KEEP = Duration.ofMinutes(30);

  enum State { RUNNING, DONE, FAILED, STOPPED }

  /** 원장이 ■ 정지를 눌렀다. 돌던 턴은 다음 글·도구 단계에서 이 예외로 끝난다(답은 저장하지 않는다). */
  static final class Stopped extends RuntimeException {
    Stopped() { super("원장님이 멈췄습니다.", null, false, false); }
  }

  /** 원장·학원·턴 id. 다른 원장의 작업에는 붙을 수 없다. */
  record Key(Long owner, long academy, UUID request) {}

  /** 스트림으로 흘려보낼 한 칸. end=true면 answer 또는 failure 하나만 있다. */
  record Event(String text, CodiToolActivity.Step tool, CodiWorkAgent.Answer answer, RuntimeException failure, boolean end) {
    static Event text(String value) { return new Event(value, null, null, null, false); }
    static Event tool(CodiToolActivity.Step step) { return new Event(null, step, null, null, false); }
  }

  /** 다시 붙은 화면이 읽는 지금 상태. text는 지금까지 흐른 글 전체다. */
  record Snapshot(State state, long elapsedSeconds, String text, List<CodiToolActivity.Step> tools,
      CodiWorkAgent.Answer answer, RuntimeException failure) {}

  static final class Job {
    private final Instant started;
    private final InstantSource clock;
    private final StringBuilder text = new StringBuilder();
    private final Map<Integer, CodiToolActivity.Step> steps = new LinkedHashMap<>();
    private final List<BlockingQueue<Event>> listeners = new ArrayList<>();
    private final CompletableFuture<CodiWorkAgent.Answer> done = new CompletableFuture<>();
    /** 단계별 시간(끝날 때 INFO 한 줄). */
    final CodiTurnTiming timing = new CodiTurnTiming();
    private State state = State.RUNNING;
    private CodiWorkAgent.Answer answer;
    private RuntimeException failure;
    private Instant finished;
    private Thread worker;

    Job(InstantSource clock) {
      this.clock = clock;
      this.started = clock.instant();
    }

    private synchronized void text(String value) {
      if (state == State.STOPPED) throw new Stopped();
      if (value == null || value.isEmpty() || state != State.RUNNING) return;
      timing.text();
      text.append(value);
      publish(Event.text(value));
    }

    private synchronized void tool(CodiToolActivity.Step step) {
      if (state == State.STOPPED) throw new Stopped();
      if (step == null || state != State.RUNNING) return;
      steps.put(step.index(), step);
      publish(Event.tool(step));
    }

    private synchronized void finish(CodiWorkAgent.Answer value, RuntimeException error) {
      if (state != State.RUNNING) return;
      state = error == null ? State.DONE : State.FAILED;
      answer = value;
      failure = error;
      finished = clock.instant();
      publish(new Event(null, null, value, error, true));
      listeners.clear();
      if (error == null) done.complete(value); else done.completeExceptionally(error);
    }

    /**
     * ■ 정지: 돌던 턴을 바로 STOPPED로 끝내 기다리던 화면을 놓아주고, 작업 스레드를 깨워 다음 단계에서 멈추게 한다.
     * 이미 끝난 턴이면 아무것도 바꾸지 않는다(false).
     */
    synchronized boolean stop() {
      if (state != State.RUNNING) return false;
      var stopped = new Stopped();
      state = State.STOPPED;
      failure = stopped;
      finished = clock.instant();
      publish(new Event(null, null, null, stopped, true));
      listeners.clear();
      done.completeExceptionally(stopped);
      if (worker != null) worker.interrupt();
      return true;
    }

    private synchronized void attach(Thread thread) { worker = thread; }

    private void publish(Event event) {
      for (var listener : listeners) listener.offer(event);
    }

    /** 지금까지 흐른 글·단계를 먼저 넣은 줄을 돌려준다. 끝난 작업이면 끝 칸까지 들어 있다. */
    synchronized BlockingQueue<Event> subscribe() {
      var queue = new LinkedBlockingQueue<Event>();
      if (!text.isEmpty()) queue.offer(Event.text(text.toString()));
      steps.values().forEach(step -> queue.offer(Event.tool(step)));
      if (state == State.RUNNING) listeners.add(queue);
      else queue.offer(new Event(null, null, answer, failure, true));
      return queue;
    }

    synchronized void unsubscribe(BlockingQueue<Event> queue) {
      listeners.remove(queue);
    }

    synchronized Snapshot snapshot() {
      Instant end = finished == null ? clock.instant() : finished;
      return new Snapshot(state, Math.max(0, Duration.between(started, end).toSeconds()), text.toString(),
          List.copyOf(steps.values()), answer, failure);
    }

    synchronized State state() { return state; }

    private synchronized boolean expired(Instant now) {
      return finished != null && finished.plus(KEEP).isBefore(now);
    }

    /** 연결을 기다리지 않는 요청(JSON)이 답을 받는다. 실패는 그대로 다시 던진다. */
    CodiWorkAgent.Answer await() {
      try {
        return done.join();
      } catch (CompletionException wrapped) {
        if (wrapped.getCause() instanceof RuntimeException failure) throw failure;
        throw wrapped;
      }
    }
  }

  private final Map<Key, Job> jobs = new ConcurrentHashMap<>();
  private final ExecutorService workers;
  private final InstantSource clock;

  CodiTurnJobs() {
    this(daemonWorkers(), InstantSource.system());
  }

  CodiTurnJobs(ExecutorService workers, InstantSource clock) {
    this.workers = workers;
    this.clock = clock;
  }

  private static ExecutorService daemonWorkers() {
    var count = new AtomicInteger();
    return Executors.newCachedThreadPool(task -> {
      var thread = new Thread(task, "codi-turn-" + count.incrementAndGet());
      thread.setDaemon(true);
      return thread;
    });
  }

  /**
   * 이 턴을 서버 작업으로 시작한다. 같은 키의 작업이 돌고 있거나 이미 답을 냈으면 새로 돌리지 않고 그 작업을 돌려준다.
   * 실패한 작업은 원장이 「같은 요청 다시 확인」을 누른 것이므로 다시 돌린다.
   */
  Job start(Key key, Function<CodiToolActivity, CodiWorkAgent.Answer> work) {
    purge();
    var security = SecurityContextHolder.getContext();
    boolean memberView = CodiMemberGate.viewing();
    Job[] created = new Job[1];
    Job job = jobs.compute(key, (k, existing) -> {
      if (existing != null && existing.state() != State.FAILED) return existing;
      created[0] = new Job(clock);
      return created[0];
    });
    if (created[0] != null) workers.execute(() -> run(created[0], work, security, memberView));
    return job;
  }

  /** 다시 붙기: 이 서버가 기억하는 작업. 끝난 지 {@link #KEEP}이 지났거나 모르는 턴이면 null. */
  Job find(Key key) {
    purge();
    return jobs.get(key);
  }

  private void run(Job job, Function<CodiToolActivity, CodiWorkAgent.Answer> work, SecurityContext security, boolean memberView) {
    // 요청 스레드가 끝나도 같은 사용자 권한과, 도구가 쓰는 요청 속성 자리(서버 안에서만 쓰는 빈 요청)를 둔다.
    var attributes = new ServletRequestAttributes(CodiDetachedRequest.create());
    SecurityContextHolder.setContext(security);
    RequestContextHolder.setRequestAttributes(attributes);
    if (memberView) attributes.getRequest().setAttribute(CodiMemberGate.VIEW, true);
    CodiTurnTiming.begin(job.timing);
    job.attach(Thread.currentThread());
    try {
      job.finish(work.apply(new CodiToolActivity(job::text, job::tool)), null);
      job.timing.log("done");
    } catch (RuntimeException failure) {
      job.finish(null, failure);
      job.timing.log("failed");
    } catch (Error fatal) {
      job.finish(null, new IllegalStateException("코디 작업이 중단되었습니다.", fatal));
      throw fatal;
    } finally {
      job.attach(null);
      Thread.interrupted(); // 정지로 깨운 표시를 다음 턴에 남기지 않는다(스레드는 재사용된다).
      CodiTurnTiming.end();
      attributes.requestCompleted();
      RequestContextHolder.resetRequestAttributes();
      SecurityContextHolder.clearContext();
    }
  }

  private void purge() {
    Instant now = clock.instant();
    jobs.entrySet().removeIf(entry -> entry.getValue().expired(now));
  }

  /** 배포 중 종료: 돌던 답은 잠시 기다려 저장할 기회를 준다. 남은 작업은 화면이 다시 붙을 때 「다시 보내 주세요」로 안내된다. */
  @jakarta.annotation.PreDestroy
  void shutdown() throws InterruptedException {
    workers.shutdown();
    workers.awaitTermination(20, TimeUnit.SECONDS);
  }
}
