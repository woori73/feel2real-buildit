package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiWorkerConnection;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpWorkerJobTokens;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("CodiWorkerDispatch — 맡기면 자동 제작 연결로 클라우드 작업자를 바로 깨운다")
class CodiWorkerDispatchTest {

  static final String JOB = "0f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0";
  static final String JOB_TOKEN = "f2rj_test-job-token";
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(7L, "owner", "ADMIN");
  static final JsonMapper JSON = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 11, 15, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  final List<String[]> calls = new ArrayList<>();
  final List<CoordJobEvent> saved = new ArrayList<>();
  final CodiWorkerConnection.Access access = new CodiWorkerConnection.Access("woori73/f2r-worker", "gh-test", 7L);
  CoordJobRepository jobs;
  CoordJobEventRepository events;
  CodiWorkerConnection connection;
  McpWorkerJobTokens tokens;
  int status = 204;
  boolean fail;

  @BeforeEach
  void setUp() {
    jobs = mock(CoordJobRepository.class);
    events = mock(CoordJobEventRepository.class);
    connection = mock(CodiWorkerConnection.class);
    tokens = mock(McpWorkerJobTokens.class);
    when(connection.access()).thenReturn(Optional.of(access));
    when(connection.accessFor(7L)).thenReturn(Optional.of(access));
    when(tokens.mint(anyLong(), anyString(), anyString(), anyLong())).thenReturn(JOB_TOKEN);
    CoordJob job = job(JOB, "PC_TASK", CoordJob.QUEUED);
    when(jobs.findById(JOB)).thenReturn(Optional.of(job));
    when(events.save(any())).thenAnswer(i -> { saved.add(i.getArgument(0)); return i.getArgument(0); });
    when(events.existsByJobIdAndActor(anyString(), anyString()))
        .thenAnswer(i -> saved.stream().anyMatch(e -> e.getJobId().equals(i.getArgument(0)) && e.getActor().equals(i.getArgument(1))));
  }

  static CoordJob job(String id, String kind, String status) {
    CoordJob job = mock(CoordJob.class);
    when(job.getJobId()).thenReturn(id);
    when(job.getKind()).thenReturn(kind);
    when(job.getStatus()).thenReturn(status);
    when(job.getPlanJson()).thenReturn("{\"academyId\":3,\"preferredWorker\":\"CLOUD\"}");
    return job;
  }

  CodiWorkerDispatch dispatcher() {
    CodiWorkerDispatch.Sender sender = (r, t, body) -> {
      calls.add(new String[] {r, t, body});
      if (fail) throw new java.io.IOException("connection reset");
      return status;
    };
    return new CodiWorkerDispatch(connection, tokens, jobs, events, sender, Runnable::run, clock);
  }

  @Test
  @DisplayName("given 자동 제작 연결됨 / when 작업이 대기열에 오름 / then 그 작업 학원으로 작업 열쇠를 만들고 id·종류·열쇠만 한 번 보낸다")
  void jobReadySendsIdKindAndJobTokenOnly() {
    // given
    var dispatch = dispatcher();

    // when
    dispatch.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);

    // then
    verify(tokens).mint(7L, JOB, "PC_TASK", 3L);
    assertThat(calls).hasSize(1);
    assertThat(calls.get(0)[0]).isEqualTo("woori73/f2r-worker");
    assertThat(calls.get(0)[1]).isEqualTo("gh-test");
    var body = JSON.readTree(calls.get(0)[2]);
    assertThat(body.path("event_type").asText()).isEqualTo("f2r-work");
    assertThat(body.path("client_payload").propertyNames()).containsExactlyInAnyOrder("jobId", "kind", "token");
    assertThat(body.path("client_payload").path("token").asText()).isEqualTo(JOB_TOKEN);
    assertThat(saved).singleElement().satisfies(e -> {
      assertThat(e.getActor()).isEqualTo(CodiWorkerDispatch.ACTOR);
      assertThat(e.getMessage()).startsWith("제작 시작됨");
    });
  }

  @Test
  @DisplayName("given 자동 제작 연결 설정 없음 / when 작업이 대기열에 오름 / then 작업 열쇠도 만들지 않고 GitHub를 부르지 않는다")
  void noVaultConfigMeansNoDispatch() {
    // given
    when(connection.access()).thenReturn(Optional.empty());
    var dispatch = dispatcher();

    // when
    dispatch.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);
    dispatch.retryPending();

    // then
    assertThat(calls).isEmpty();
    assertThat(dispatch.configured()).isFalse();
    verify(tokens, never()).mint(anyLong(), anyString(), anyString(), anyLong());
    verify(jobs, never()).findUndispatchedCloudJobs(any());
  }

  @Test
  @DisplayName("given GitHub 일시 오류(500·연결 끊김) / when 작업이 대기열에 오름 / then 열쇠를 폐기하고 연결은 그대로, 다음 재시도에서 다시 보낸다")
  void transientFailureRetriesLater() {
    // given
    var dispatch = dispatcher();
    status = 500;

    // when
    dispatch.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);
    fail = true;
    dispatch.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);

    // then
    assertThat(saved).isEmpty();
    assertThat(calls).hasSize(2);
    verify(tokens, org.mockito.Mockito.times(2)).discard(JOB_TOKEN);
    verify(connection, never()).markDisconnected(anyLong(), anyString());

    // given 다음 재시도 때는 GitHub가 정상
    fail = false;
    status = 204;
    CoordJob job = job(JOB, "PC_TASK", CoordJob.QUEUED);
    when(jobs.findUndispatchedCloudJobs(any())).thenReturn(List.of(job));

    // when
    dispatch.retryPending();

    // then
    assertThat(calls).hasSize(3);
    assertThat(saved).hasSize(1);
  }

  @Test
  @DisplayName("given GitHub 토큰 만료(401) / when 작업 호출 / then 연결을 「끊김」+이유로 바꾸고 작업은 대기열에 그대로 둔다")
  void expiredTokenMarksDisconnectedAndKeepsJobQueued() {
    // given
    var dispatch = dispatcher();
    status = 401;

    // when
    boolean ok = dispatch.dispatch(JOB, "PC_TASK", CoordJob.QUEUED, false);

    // then
    assertThat(ok).isFalse();
    verify(connection).markDisconnected(7L, CodiWorkerConnection.REASON_GITHUB_AUTH);
    verify(tokens).discard(JOB_TOKEN);
    assertThat(saved).isEmpty();
  }

  @Test
  @DisplayName("given 이미 호출에 성공한 작업 / when 다시 대기열 신호가 와도 / then 두 번 보내지 않는다")
  void successfulDispatchIsNotRepeated() {
    // given
    var dispatch = dispatcher();
    dispatch.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);

    // when
    boolean again = dispatch.dispatch(JOB, "PC_TASK", CoordJob.QUEUED, false);

    // then
    assertThat(again).isFalse();
    assertThat(calls).hasSize(1);
  }

  @Test
  @DisplayName("given 같은 작업 호출이 진행 중 / when 같은 작업을 또 부름 / then 진행 중인 것 하나만 보낸다")
  void inFlightDispatchIsDebounced() {
    // given
    var holder = new CodiWorkerDispatch[1];
    CodiWorkerDispatch.Sender reentrant = (r, t, body) -> {
      holder[0].dispatch(JOB, "PC_TASK", CoordJob.QUEUED, true); // 보내는 도중 같은 작업 신호가 한 번 더
      calls.add(new String[] {r, t, body});
      return 204;
    };
    holder[0] = new CodiWorkerDispatch(connection, tokens, jobs, events, reentrant, Runnable::run, clock);

    // when
    boolean first = holder[0].dispatch(JOB, "PC_TASK", CoordJob.QUEUED, false);

    // then
    assertThat(first).isTrue();
    assertThat(calls).hasSize(1);
  }

  @Test
  @DisplayName("given 예전에 호출했던 대기 작업 / when 다시 연결(또는 시험 성공) 알림 / then 남은 대기 작업을 다시 부른다")
  void reconnectRedispatchesQueuedJobs() {
    // given
    var dispatch = dispatcher();
    dispatch.jobReady(JOB, "PC_TASK", CoordJob.QUEUED);
    CoordJob job = job(JOB, "PC_TASK", CoordJob.QUEUED);
    when(jobs.findOpenCloudJobs(any())).thenReturn(List.of(job));

    // when
    dispatch.onReconnected(new CodiWorkerConnection.Reconnected(7L));

    // then
    assertThat(calls).hasSize(2);
  }

  @Test
  @DisplayName("given GitHub 토큰만 저장(Claude 토큰은 F2R에 없음) / when 「시험 실행」 / then TEST 작업 열쇠로 해 없는 시험 작업을 보내고 보낸 시각을 남긴다")
  void testRunSendsHarmlessTestJob() {
    // given
    var dispatch = dispatcher();

    // when
    var out = dispatch.dispatchTest(ADMIN);

    // then
    assertThat(out.get("sent")).isEqualTo(true);
    var payload = JSON.readTree(calls.get(0)[2]).path("client_payload");
    assertThat(payload.path("kind").asText()).isEqualTo("TEST");
    assertThat(payload.path("jobId").asText()).startsWith("TEST-");
    verify(tokens).mint(eq(7L), anyString(), eq("TEST"), eq(0L));
    verify(connection).markTestSent(7L);
  }

  @Test
  @DisplayName("given 권한 부족 GitHub 토큰(403) / when 「시험 실행」 / then 실패와 이유 한 줄을 돌려주고 끊김으로 남긴다")
  void testRunFailureShowsReason() {
    // given
    var dispatch = dispatcher();
    status = 403;

    // when
    var out = dispatch.dispatchTest(ADMIN);

    // then
    assertThat(out.get("sent")).isEqualTo(false);
    assertThat((String) out.get("message")).contains(CodiWorkerConnection.REASON_GITHUB_PERMISSION);
    verify(connection).markDisconnected(7L, CodiWorkerConnection.REASON_GITHUB_PERMISSION);
  }

  @Test
  @DisplayName("given 시험 작업 세션 / when 성공·실패를 알려 옴 / then 성공은 연결됨(남은 작업 재호출), 실패는 Claude 토큰 끊김 · 열쇠는 폐기")
  void reportFromTestJob() {
    // given
    var dispatch = dispatcher();
    var grant = new McpWorkerJobTokens.Grant("w-test", "TEST-1", "TEST", 0, ADMIN);
    when(tokens.verify("Bearer ok")).thenReturn(grant);

    // when
    dispatch.report("Bearer ok", "success");
    dispatch.report("Bearer ok", "failure");

    // then
    verify(connection).testPassed(7L);
    verify(connection).markDisconnected(7L, CodiWorkerConnection.REASON_CLAUDE);
    verify(tokens, org.mockito.Mockito.times(2)).revoke("w-test");
  }

  @Test
  @DisplayName("given 작업자 저장소에 Claude 토큰 secret이 없음 / when 시험 세션이 claude_token_missing을 알림 / then 「GitHub에 직접 넣어 주세요」 이유로 끊김")
  void reportMissingClaudeTokenSaysSoPlainly() {
    // given
    var dispatch = dispatcher();
    when(tokens.verify("Bearer t")).thenReturn(new McpWorkerJobTokens.Grant("w-test", "TEST-1", "TEST", 0, ADMIN));

    // when
    dispatch.report("Bearer t", CodiWorkerConnection.OUTCOME_CLAUDE_TOKEN_MISSING);

    // then
    verify(connection).markDisconnected(7L, CodiWorkerConnection.REASON_CLAUDE_MISSING);
    assertThat(CodiWorkerConnection.REASON_CLAUDE_MISSING).contains("CLAUDE_CODE_OAUTH_TOKEN").contains("GitHub").contains("직접");
    assertThat(CodiWorkerConnection.REASON_CLAUDE).contains("만료").contains("GitHub").contains("직접");
    verify(tokens).revoke("w-test");
  }

  @Test
  @DisplayName("given 실제 작업 세션의 Claude 단계 실패 / when 작업이 아직 아무도 안 가져간 상태 / then 끊김, 이미 처리 중이면 그대로")
  void reportFromRealJob() {
    // given
    var dispatch = dispatcher();
    when(tokens.verify("Bearer queued")).thenReturn(new McpWorkerJobTokens.Grant("w-q", JOB, "PC_TASK", 3, ADMIN));
    String running = "1f1e2d3c-4b5a-6978-8796-a5b4c3d2e1f0";
    CoordJob runningJob = job(running, "PC_TASK", CoordJob.RUNNING);
    when(jobs.findById(running)).thenReturn(Optional.of(runningJob));
    when(tokens.verify("Bearer running")).thenReturn(new McpWorkerJobTokens.Grant("w-r", running, "PC_TASK", 3, ADMIN));

    // when
    dispatch.report("Bearer running", "failure");

    // then
    verify(connection, never()).markDisconnected(anyLong(), anyString());

    // when
    dispatch.report("Bearer queued", "failure");

    // then
    verify(connection).markDisconnected(7L, CodiWorkerConnection.REASON_CLAUDE);
  }

  @Test
  @DisplayName("given 끊긴 연결 / when 코디가 작업 답을 만들 때 / then 끊김과 다시 연결 방법을 한 줄로 준다")
  void disconnectedNoticeIsOneLine() {
    // given
    when(connection.brokenReason()).thenReturn(Optional.of(CodiWorkerConnection.REASON_CLAUDE));

    // when
    String notice = dispatcher().disconnectedNotice().orElseThrow();

    // then
    assertThat(notice).contains("자동 시작이 끊겨").contains(CodiWorkerConnection.REASON_CLAUDE).contains("다시 연결").doesNotContain("\n");
  }

  @Test
  @DisplayName("given 호출 결과 / when 기록 줄을 만들면 / then codi-metric worker_dispatch kind·ok만 들어간다(토큰 없음)")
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
