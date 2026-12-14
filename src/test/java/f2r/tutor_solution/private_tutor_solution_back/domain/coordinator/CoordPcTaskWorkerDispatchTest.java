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
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@DisplayName("CoordPcTaskService — 클라우드 작업자 바로 깨우기 연결")
class CoordPcTaskWorkerDispatchTest {

  static final JsonMapper JSON = JsonMapper.builder().build();
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "admin", "ADMIN");
  final Map<String, CoordJob> store = new LinkedHashMap<>();
  final Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 11, 15, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  CoordJobEventRepository events;
  CodiWorkerDispatch dispatch;
  CoordPcTaskService service;

  @BeforeEach
  void setUp() {
    CoordJobRepository jobs = mock(CoordJobRepository.class);
    events = mock(CoordJobEventRepository.class);
    when(jobs.save(any())).thenAnswer(i -> { CoordJob j = i.getArgument(0); store.put(j.getJobId(), j); return j; });
    when(jobs.findByUserIdAndRequestId(anyLong(), anyString())).thenReturn(Optional.empty());
    dispatch = mock(CodiWorkerDispatch.class);
    service = new CoordPcTaskService(jobs, events, clock, mock(CodiProductionUsage.class));
    service.setWorkerDispatch(dispatch);
  }

  ObjectNode worksheet(String requestId, String worker) {
    ObjectNode a = JSON.createObjectNode().put("requestId", requestId).put("type", "WORKSHEET").put("school", "신구중")
        .put("grade", "중2").put("year", 2026).put("semester", "2학기").put("exam", "기말");
    if (worker != null) a.put("preferredWorker", worker);
    return a;
  }

  @Test
  @DisplayName("given 작업자 호출이 설정됨 / when 클라우드 작업을 맡김 / then 그 작업 id·PC_TASK로 바로 부르고 바로 시작 안내를 준다")
  void cloudRequestDispatchesImmediately() {
    // given
    when(dispatch.configured()).thenReturn(true);

    // when
    var out = service.request(ADMIN, "Claude", worksheet("req-dispatch-0001", null));

    // then
    verify(dispatch).jobReady((String) out.get("jobId"), CoordPcTaskService.KIND, CoordJob.QUEUED);
    assertThat((String) out.get("message")).contains("바로 부릅니다").doesNotContain("매시간");
  }

  @Test
  @DisplayName("given 작업자 호출이 설정됨 / when 학원 PC에 맡김 / then 클라우드 작업자를 부르지 않는다")
  void academyPcRequestDoesNotDispatch() {
    // given
    when(dispatch.configured()).thenReturn(true);

    // when
    service.request(ADMIN, "Claude", worksheet("req-dispatch-0002", "ACADEMY_PC"));

    // then
    verify(dispatch, never()).jobReady(anyString(), anyString(), anyString());
  }

  @Test
  @DisplayName("given 작업자 호출 설정 없음 / when 클라우드 작업을 맡김 / then 부르지 않고 지금 안내(직접 세션 시작)를 그대로 준다")
  void unconfiguredKeepsCurrentBehaviour() {
    // given
    when(dispatch.configured()).thenReturn(false);

    // when
    var out = service.request(ADMIN, "Claude", worksheet("req-dispatch-0003", null));

    // then
    verify(dispatch, never()).jobReady(anyString(), anyString(), anyString());
    assertThat((String) out.get("message")).contains("F2R 대기 작업 처리해줘(worker=CLOUD)");
  }

  @Test
  @DisplayName("given 호출 성공 기록이 있는 대기 작업 / when 작업을 볼 때 / then 「제작 시작됨」으로 보인다")
  void dispatchedQueuedJobShowsStarted() {
    // given
    when(dispatch.configured()).thenReturn(true);
    String jobId = (String) service.request(ADMIN, "Claude", worksheet("req-dispatch-0004", null)).get("jobId");
    when(events.existsByJobIdAndActor(eq(jobId), eq(CodiWorkerDispatch.ACTOR))).thenReturn(true);

    // when
    var view = service.view(store.get(jobId), false);

    // then
    assertThat(view.get("progress")).isEqualTo("제작 시작됨");
    assertThat(view.get("status")).isEqualTo(CoordJob.QUEUED);
  }

  @Test
  @DisplayName("given 자동 시작이 끊김 / when 클라우드 작업을 맡기고 볼 때 / then 대기열에 그대로 두고 끊김·다시 연결 한 줄을 준다")
  void disconnectedConnectionSaysSoInOneLine() {
    // given
    String line = "자동 시작이 끊겨 있습니다(Claude 토큰이 만료되었거나 맞지 않음). 작업은 대기열에 그대로 있고, "
        + "/mcp/connections 「자동 제작 연결」에서 「다시 연결」하면 남은 작업을 바로 시작합니다.";
    when(dispatch.configured()).thenReturn(false);
    when(dispatch.disconnectedNotice()).thenReturn(Optional.of(line));

    // when
    var out = service.request(ADMIN, "Claude", worksheet("req-dispatch-0005", null));
    var view = service.view(store.get((String) out.get("jobId")), false);

    // then
    verify(dispatch, never()).jobReady(anyString(), anyString(), anyString());
    assertThat(out.get("status")).isEqualTo(CoordJob.QUEUED);
    assertThat((String) out.get("message")).contains(line).doesNotContain("매시간");
    assertThat(view.get("autoStart")).isEqualTo(line);
  }
}
