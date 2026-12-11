package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("CodiWorkerDispatch — 맡기면 GitHub repository_dispatch로 클라우드 작업자를 바로 깨운다")
class CodiWorkerDispatchTest {

  static final String JOB = "0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0";
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 11, 15, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  final List<String[]> calls = new ArrayList<>();
  final List<CoordJobEvent> saved = new ArrayList<>();
  CoordJobRepository jobs;
  CoordJobEventRepository events;
  int status = 204;
  boolean fail;

  @BeforeEach
  void setUp() {
    jobs = mock(CoordJobRepository.class);
    events = mock(CoordJobEventRepository.class);
    when(events.save(any())).thenAnswer(i -> { saved.add(i.getArgument(0)); return i.getArgument(0); });
    when(events.existsByJobIdAndActor(anyString(), anyString()))
        .thenAnswer(i -> saved.stream().anyMatch(e -> e.getJobId().equals(i.getArgument(0)) && e.getActor().equals(i.getArgument(1))));
  }

  CodiWorkerDispatch dispatcher(String repo, String token) {
    CodiWorkerDispatch.Sender sender = (r, t, body) -> {
      calls.add(new String[] {r, t, body});
      if (fail) throw new java.io.IOException("connection reset");
      return status;
    };
    return new CodiWorkerDispatch(repo, token, jobs, events, sender, Runnable::run, clock);
  }

  @Test
  @DisplayName("given 저장소·토큰 설정 / when 작업이 대기열에 오름 / then 작업 id·종류만 담아 한 번 보내고 「제작 시작됨」 기록을 남긴다")
  void jobReadySendsIdAndKindOnly() {
    // given
    var dispatch = dispatcher("owner/f2r-worker", "pat-test");

    // when
    dispatch.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);

    // then
    assertThat(calls).hasSize(1);
    assertThat(calls.get(0)[0]).isEqualTo("owner/f2r-worker");
    assertThat(calls.get(0)[1]).isEqualTo("pat-test");
    var body = JsonMapper.builder().build().readTree(calls.get(0)[2]);
    assertThat(body.path("event_type").asText()).isEqualTo("f2r-work");
    assertThat(body.path("client_payload").propertyNames()).containsExactlyInAnyOrder("jobId", "kind");
    assertThat(body.path("client_payload").path("jobId").asText()).isEqualTo(JOB);
    assertThat(body.path("client_payload").path("kind").asText()).isEqualTo("PC_TASK");
    assertThat(saved).singleElement().satisfies(e -> {
      assertThat(e.getActor()).isEqualTo(CodiWorkerDispatch.ACTOR);
      assertThat(e.getMessage()).startsWith("제작 시작됨");
    });
  }

  @Test
  @DisplayName("given 환경변수 하나라도 없음 / when 작업이 대기열에 오름 / then GitHub를 부르지 않는다")
  void missingEnvDoesNothing() {
    // given
    var noRepo = dispatcher("", "pat-test");
    var noToken = dispatcher("owner/f2r-worker", "");
    var badRepo = dispatcher("not a repo", "pat-test");

    // when
    noRepo.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);
    noToken.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);
    badRepo.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);
    noRepo.retryPending();

    // then
    assertThat(calls).isEmpty();
    assertThat(noRepo.configured()).isFalse();
    verify(jobs, never()).findUndispatchedCloudJobs(any());
  }

  @Test
  @DisplayName("given GitHub 호출 실패(500·연결 끊김) / when 작업이 대기열에 오름 / then 예외 없이 끝나고 기록이 없어 다음 재시도에서 다시 보낸다")
  void failureLeavesJobQueuedAndRetriesLater() {
    // given
    var dispatch = dispatcher("owner/f2r-worker", "pat-test");
    status = 500;

    // when
    dispatch.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);
    fail = true;
    dispatch.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);

    // then
    assertThat(saved).isEmpty();
    assertThat(calls).hasSize(2);

    // given 다음 재시도 때는 GitHub가 정상
    fail = false;
    status = 204;
    CoordJob job = mock(CoordJob.class);
    when(job.getJobId()).thenReturn(JOB);
    when(job.getKind()).thenReturn("PC_TASK");
    when(job.getStatus()).thenReturn(CoordJob.QUEUED);
    when(jobs.findUndispatchedCloudJobs(any())).thenReturn(List.of(job));

    // when
    dispatch.retryPending();

    // then
    assertThat(calls).hasSize(3);
    assertThat(saved).hasSize(1);
  }

  @Test
  @DisplayName("given 이미 호출에 성공한 작업 / when 다시 대기열 신호가 와도 / then 두 번 보내지 않는다")
  void successfulDispatchIsNotRepeated() {
    // given
    var dispatch = dispatcher("owner/f2r-worker", "pat-test");
    dispatch.jobReady(JOB, "LECTURE", CoordJob.APPROVED);

    // when
    boolean again = dispatch.dispatch(JOB, "LECTURE", CoordJob.APPROVED);

    // then
    assertThat(again).isFalse();
    assertThat(calls).hasSize(1);
  }

  @Test
  @DisplayName("given 같은 작업 호출이 진행 중 / when 같은 작업을 또 부름 / then 진행 중인 것 하나만 보낸다")
  void inFlightDispatchIsDebounced() {
    // given
    List<Runnable> pending = new ArrayList<>();
    CodiWorkerDispatch.Sender slow = (r, t, body) -> { calls.add(new String[] {r, t, body}); return 204; };
    var holder = new CodiWorkerDispatch[1];
    CodiWorkerDispatch.Sender reentrant = (r, t, body) -> {
      // 보내는 도중 같은 작업 신호가 한 번 더 들어온다.
      pending.add(() -> holder[0].dispatch(JOB, "PC_TASK", CoordJob.QUEUED));
      pending.get(0).run();
      return slow.send(r, t, body);
    };
    holder[0] = new CodiWorkerDispatch("owner/f2r-worker", "pat-test", jobs, events, reentrant, Runnable::run, clock);

    // when
    boolean first = holder[0].dispatch(JOB, "PC_TASK", CoordJob.QUEUED);

    // then
    assertThat(first).isTrue();
    assertThat(calls).hasSize(1);
  }

  @Test
  @DisplayName("given 호출 결과 / when 기록 줄을 만들면 / then codi-metric worker_dispatch kind·ok가 들어간다")
  void metricLine() {
    // given + when
    String line = CodiWorkerDispatch.metric("LECTURE", false, 500);

    // then
    assertThat(line).isEqualTo("codi-metric worker_dispatch kind=LECTURE ok=false status=500");
  }

  @Test
  @DisplayName("given DISPATCH 기록이 있는 대기 작업 / when 제작 현황판 단계를 정하면 / then 「제작 시작됨」으로 보인다")
  void factoryStageShowsStarted() {
    // given
    var history = List.of(new CoordJobEvent(JOB, LocalDateTime.now(clock), CodiWorkerDispatch.ACTOR, null,
        CoordJob.QUEUED, CoordJob.QUEUED, "제작 시작됨 · 클라우드 작업 세션을 불렀습니다"));

    // when
    var started = FactoryStage.of(CoordJob.QUEUED, true, history);
    var waiting = FactoryStage.of(CoordJob.QUEUED, true, List.of());

    // then
    assertThat(started.label()).startsWith("제작 시작됨");
    assertThat(waiting.label()).startsWith("대기 중");
  }
}
