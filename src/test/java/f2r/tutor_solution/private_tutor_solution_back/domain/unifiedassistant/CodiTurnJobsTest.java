package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

class CodiTurnJobsTest {
  private static final UUID ROOM = UUID.fromString("7f0c51f0-5a55-4bd8-9d3f-8c8b8e3c1a10");

  private static CodiWorkAgent.Answer answer(String message) {
    return new CodiWorkAgent.Answer(ROOM, message, List.of(), null, "시험 모델", null, List.of(), List.of());
  }

  private static CodiTurnJobs.Key key() {
    return new CodiTurnJobs.Key(7L, 12L, UUID.randomUUID());
  }

  @Test
  void givenRunningTurn_whenSameRequestIdArrivesAgain_thenWorkRunsOnceAndBothSeeOneAnswer() throws Exception {
    // given: 사진 읽기처럼 오래 걸리는 턴 하나가 돌고 있다
    var jobs = new CodiTurnJobs();
    var key = key();
    var runs = new AtomicInteger();
    var release = new CountDownLatch(1);
    var first = jobs.start(key, activity -> {
      runs.incrementAndGet();
      await(release);
      return answer("채점 끝");
    });
    // when: 같은 턴 id로 다시 보낸다(화면 복귀 뒤 재전송·같은 요청 다시 확인)
    var second = jobs.start(key, activity -> {
      runs.incrementAndGet();
      return answer("두 번째 실행");
    });
    release.countDown();
    // then: 같은 작업에 붙고 한 번만 돈다
    assertThat(second).isSameAs(first);
    assertThat(second.await().message()).isEqualTo("채점 끝");
    assertThat(runs).hasValue(1);
    // when: 끝난 뒤 또 오면
    var third = jobs.start(key, activity -> { runs.incrementAndGet(); return answer("세 번째 실행"); });
    // then: 다시 돌리지 않고 같은 답
    assertThat(third.await().message()).isEqualTo("채점 끝");
    assertThat(runs).hasValue(1);
  }

  @Test
  void givenListenerLeavesMidTurn_whenWorkFinishes_thenAnswerIsKeptForReattach() throws Exception {
    // given: 화면이 진행 글을 받다가 다른 앱으로 넘어가 연결을 놓는다
    var jobs = new CodiTurnJobs();
    var key = key();
    var release = new CountDownLatch(1);
    var job = jobs.start(key, activity -> {
      activity.accept("사진 1~3장 읽는 중");
      activity.progress("photos", "사진 나눠 읽기", "1/2", false);
      await(release);
      return answer("6장 모두 읽었어요");
    });
    var events = job.subscribe();
    assertThat(events.poll(5, TimeUnit.SECONDS).text()).isEqualTo("사진 1~3장 읽는 중");
    job.unsubscribe(events);
    // when: 서버 작업은 화면 없이 끝난다
    release.countDown();
    job.await();
    // then: 다시 붙으면 끝난 답과 지금까지의 글·단계를 그대로 받는다
    var again = jobs.find(key).snapshot();
    assertThat(again.state()).isEqualTo(CodiTurnJobs.State.DONE);
    assertThat(again.answer().message()).isEqualTo("6장 모두 읽었어요");
    assertThat(again.text()).isEqualTo("사진 1~3장 읽는 중");
    assertThat(again.tools()).extracting(CodiToolActivity.Step::label).containsExactly("사진 나눠 읽기");
    var replay = jobs.find(key).subscribe();
    assertThat(replay.poll().text()).isEqualTo("사진 1~3장 읽는 중");
    assertThat(replay.poll().tool().label()).isEqualTo("사진 나눠 읽기");
    var end = replay.poll();
    assertThat(end.end()).isTrue();
    assertThat(end.answer().message()).isEqualTo("6장 모두 읽었어요");
  }

  @Test
  void givenFailedTurn_whenSameRequestIdIsRetried_thenWorkRunsAgain() {
    // given
    var jobs = new CodiTurnJobs();
    var key = key();
    var failed = jobs.start(key, activity -> { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY); });
    assertThatThrownBy(failed::await).isInstanceOf(ResponseStatusException.class);
    // when: 원장이 「같은 요청 다시 확인」을 누른다
    var retried = jobs.start(key, activity -> answer("다시 해서 됐어요"));
    // then
    assertThat(retried).isNotSameAs(failed);
    assertThat(retried.await().message()).isEqualTo("다시 해서 됐어요");
  }

  @Test
  void givenFinishedTurn_whenKeepTimePasses_thenServerMemoryForgetsIt() {
    // given
    var now = new AtomicReference<>(Instant.parse("2026-12-11T05:00:00Z"));
    InstantSource clock = now::get;
    var jobs = new CodiTurnJobs(Executors.newSingleThreadExecutor(), clock);
    var key = key();
    jobs.start(key, activity -> answer("끝")).await();
    assertThat(jobs.find(key)).isNotNull();
    // when
    now.set(now.get().plus(CodiTurnJobs.KEEP).plus(Duration.ofSeconds(1)));
    // then: 그 뒤에는 대화 DB에 저장된 답으로 확인한다
    assertThat(jobs.find(key)).isNull();
  }

  @Test
  void givenTurnRunsAfterRequestThread_whenToolWritesRequestAttribute_thenDetachedRequestKeepsIt() {
    // given
    var jobs = new CodiTurnJobs();
    // when: 연결과 떨어진 작업 스레드에서 도구가 요청 속성(제작 프로젝트)을 쓰고 읽는다
    var job = jobs.start(key(), activity -> {
      var request = ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
      request.setAttribute("f2r.studio.mcpProjectId", "sample-project");
      return answer(request.getAttribute("f2r.studio.mcpProjectId") + "|" + request.getParameterValues("projectId"));
    });
    // then
    assertThat(job.await().message()).isEqualTo("sample-project|null");
  }

  @Test
  void givenRunningTurn_whenOwnerPressesStop_thenTurnEndsStoppedAndWorkIsWokenAndCutAtNextStep() throws Exception {
    // given: 모델 답을 기다리는 턴
    var jobs = new CodiTurnJobs();
    var started = new CountDownLatch(1);
    var interrupted = new CountDownLatch(1);
    var afterStop = new AtomicReference<Throwable>();
    var job = jobs.start(key(), activity -> {
      started.countDown();
      try {
        Thread.sleep(10_000);
      } catch (InterruptedException woken) {
        interrupted.countDown();
      }
      try {
        activity.accept("멈춘 뒤 흐르는 글");
      } catch (RuntimeException cut) {
        afterStop.set(cut);
        throw cut;
      }
      return answer("나오면 안 되는 답");
    });
    assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
    // when: 원장이 ■ 정지를 누른다
    boolean stopped = job.stop();
    // then: 턴은 바로 STOPPED로 끝나고, 작업 스레드는 깨어나 다음 단계에서 끊긴다
    assertThat(stopped).isTrue();
    assertThat(job.snapshot().state()).isEqualTo(CodiTurnJobs.State.STOPPED);
    assertThatThrownBy(job::await).isInstanceOf(CodiTurnJobs.Stopped.class);
    assertThat(interrupted.await(5, TimeUnit.SECONDS)).isTrue();
    for (int i = 0; i < 200 && afterStop.get() == null; i++) Thread.sleep(10);
    assertThat(afterStop.get()).isInstanceOf(CodiTurnJobs.Stopped.class);
    assertThat(job.snapshot().text()).isEmpty();
  }

  @Test
  void givenFinishedTurn_whenStopArrivesLate_thenAnswerIsKept() {
    // given: 이미 답을 낸 턴
    var jobs = new CodiTurnJobs();
    var job = jobs.start(key(), activity -> answer("끝난 답"));
    job.await();
    // when: 늦게 ■ 정지가 온다
    boolean stopped = job.stop();
    // then: 끝난 답은 그대로다
    assertThat(stopped).isFalse();
    assertThat(job.snapshot().state()).isEqualTo(CodiTurnJobs.State.DONE);
    assertThat(job.await().message()).isEqualTo("끝난 답");
  }

  private static void await(CountDownLatch latch) {
    try {
      if (!latch.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
