package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

@SuppressWarnings("unchecked")
class CodiWorkCancelTest {
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 10, 0);
  final CoordJobRepository jobs = mock();
  final CoordJobEventRepository events = mock();
  final CoordPcTaskService pcTasks = mock();
  final CoordLectureService lectures = mock();
  final ServerTaskService serverTasks = mock();
  final Map<String, CoordJob> store = new LinkedHashMap<>();
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  CodiWorkCancel work;

  static <T> ObjectProvider<T> provider(T bean) {
    ObjectProvider<T> p = mock();
    when(p.getObject()).thenReturn(bean);
    return p;
  }

  @BeforeEach
  void setUp() {
    when(jobs.findById(anyString())).thenAnswer(i -> Optional.ofNullable(store.get(i.<String>getArgument(0))));
    when(jobs.findTop50ByUserIdOrderByCreatedAtDesc(anyLong())).thenAnswer(i -> new ArrayList<>(store.values()));
    when(events.findAllByJobIdInOrderByAtAscEventIdAsc(anyList())).thenReturn(List.of());
    work = new CodiWorkCancel(jobs, events, provider(pcTasks), provider(lectures), provider(serverTasks),
        Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneOffset.UTC));
  }

  CoordJob job(String id, long userId, String kind, String status, String plan) {
    var job = new CoordJob(id, userId, 0L, "r-" + id, kind, "MCP", null, plan, "h", NOW, NOW.plusDays(14));
    job.moveTo(status, NOW);
    store.put(id, job);
    return job;
  }

  @Test
  void givenCardsOfEveryKind_whenOpen_thenListsJobIdKindAndWhichMayBeCancelled() {
    // given — 지금은 이틀 뒤라 처리 중 제작·렌더 중 인강은 멈춘 상태
    job("pc-queued", 7L, CoordPcTaskService.KIND, CoordJob.QUEUED, "{\"title\":\"제작 작업 · 중2 학습지\"}");
    job("pc-stalled", 7L, CoordPcTaskService.KIND, CoordJob.RUNNING, "{\"title\":\"직보\"}");
    job("lecture", 7L, CoordLectureService.KIND, CoordJob.APPROVED, "{\"concept\":\"Lesson 8\"}");
    job("lecture-render", 7L, CoordLectureService.KIND, CoordJob.RUNNING, "{\"concept\":\"Lesson 9\"}");
    job("server", 7L, ServerTaskService.KIND, CoordJob.QUEUED, "{\"title\":\"장부 정리\"}");
    job("done", 7L, ServerTaskService.KIND, CoordJob.COMPLETED, "{\"title\":\"장부 정리\"}");

    // when
    var open = work.open(owner);

    // then
    assertThat(open).extracting(r -> r.get("jobId"))
        .containsExactly("pc-queued", "pc-stalled", "lecture", "lecture-render", "server");
    assertThat(open).extracting(r -> r.get("cancellable")).containsExactly(true, true, true, true, true);
    assertThat(open.get(2)).containsEntry("kind", CoordLectureService.KIND).containsEntry("title", "인강 · Lesson 8")
        .containsEntry("phase", "QUEUED");
  }

  @Test
  void givenLectureRenderingWithRecentChange_whenOpen_thenNotCancellable() {
    // given — 렌더 시작이 지금(2026-12-14) 직전이라 멈춤 아님
    var fresh = job("lecture-fresh", 7L, CoordLectureService.KIND, CoordJob.RUNNING, "{\"concept\":\"Lesson 10\"}");
    fresh.moveTo(CoordJob.RUNNING, LocalDateTime.of(2026, 12, 14, 9, 0));

    // when
    var open = work.open(owner);

    // then
    assertThat(open).singleElement().satisfies(r -> assertThat(r).containsEntry("cancellable", false));
  }

  @Test
  void givenOwnJobsOfEachKind_whenCancel_thenEachKindUsesItsOwnCancelRule() {
    // given
    job("pc", 7L, CoordPcTaskService.KIND, CoordJob.QUEUED, "{}");
    job("lecture", 7L, CoordLectureService.KIND, CoordJob.APPROVED, "{}");
    job("server", 7L, ServerTaskService.KIND, CoordJob.QUEUED, "{}");

    // when
    var out = work.cancel(owner, List.of("pc", "lecture", "server"));

    // then
    assertThat((List<String>) out.get("cancelled")).containsExactly("pc", "lecture", "server");
    verify(pcTasks).cancel(owner, "pc");
    verify(lectures).cancel(owner, "lecture");
    verify(serverTasks).cancel(owner, "server");
  }

  @Test
  void givenOtherUsersJobOrRefusedRule_whenCancel_thenSkippedWithReason() {
    // given
    job("theirs", 8L, ServerTaskService.KIND, CoordJob.QUEUED, "{}");
    job("rendering", 7L, CoordLectureService.KIND, CoordJob.RUNNING, "{}");
    when(lectures.cancel(owner, "rendering")).thenThrow(new IllegalStateException("콘티·승인 상태의 인강만 취소할 수 있습니다."));

    // when
    var out = work.cancel(owner, List.of("theirs", "rendering"));

    // then
    assertThat((List<String>) out.get("cancelled")).isEmpty();
    assertThat((List<Map<String, String>>) out.get("skipped")).extracting(m -> m.get("jobId"))
        .containsExactly("theirs", "rendering");
    verify(serverTasks, never()).cancel(any(), anyString());
  }

  @Test
  void givenNoJobIds_whenCancel_thenAsksToPick() {
    // given / when / then
    assertThatThrownBy(() -> work.cancel(owner, List.of())).isInstanceOf(IllegalArgumentException.class);
  }
}
