package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class CodiWorkProgressTest {
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 10, 0);
  final CoordJobRepository jobs = mock();
  final CoordJobEventRepository events = mock();
  @SuppressWarnings("unchecked")
  final ObjectProvider<CodiWorkerDispatch> dispatch = mock();
  @SuppressWarnings("unchecked")
  final ObjectProvider<ServerTaskUsage> usage = mock();
  final CodiWorkProgress progress = new CodiWorkProgress(jobs, events, dispatch, usage,
      Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC));
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");

  static CoordJob job(String id, String kind, String plan) {
    var job = new CoordJob(id, 7L, 0L, "r-" + id, kind, "MCP", null, plan, "h", NOW, NOW.plusDays(1));
    job.moveTo(CoordJob.QUEUED, NOW);
    return job;
  }

  static CoordJobEvent event(String jobId, String actor, String message) {
    return new CoordJobEvent(jobId, NOW, actor, null, null, null, message);
  }

  @Test
  void givenProductionJob_whenPhasesChange_thenCardMovesQueuedStartedReviewDone() {
    // given
    var job = job("00000000-0000-4000-8000-000000000001", CoordPcTaskService.KIND, "{\"title\":\"제작 작업 · 중2 학습지\"}");

    // when
    String queued = CodiWorkProgress.phase(job, List.of());
    String started = CodiWorkProgress.phase(job, List.of(event(job.getJobId(), CodiWorkerDispatch.ACTOR, "제작 시작됨")));
    job.moveTo(CoordJob.RUNNING, NOW);
    String running = CodiWorkProgress.phase(job, List.of());
    String review = CodiWorkProgress.phase(job, List.of(event(job.getJobId(), CoordPcTaskService.REVIEW_ACTOR, "검수")));
    job.complete("{\"downloads\":[{\"label\":\"PDF\",\"url\":\"/f/1\"}]}", NOW);
    var done = progress.card(job, List.of(), 7L);

    // then
    assertThat(List.of(queued, started, running, review)).containsExactly("QUEUED", "STARTED", "STARTED", "REVIEW");
    assertThat(done.phase()).isEqualTo("DONE");
    assertThat(done.title()).isEqualTo("세븐이 「중2 학습지」 끝냈어요.");
    assertThat(done.downloads()).containsExactly(java.util.Map.of("label", "PDF", "url", "/f/1"));
  }

  @Test
  void givenServerTaskWithApprovals_whenDone_thenSevenPreparedAndCostOnlyInMore() {
    // given
    var job = job("00000000-0000-4000-8000-000000000002", ServerTaskService.KIND, "{\"type\":\"LEDGER\",\"title\":\"장부 정리\"}");
    job.moveTo(CoordJob.RUNNING, NOW);
    job.complete("{\"summary\":\"분개 3건 준비\",\"approvals\":3}", NOW);
    var meter = mock(ServerTaskUsage.class);
    when(usage.getIfAvailable()).thenReturn(meter);
    when(meter.jobCost(job.getJobId())).thenReturn(BigDecimal.valueOf(120));
    when(meter.monthTotal(7L)).thenReturn(BigDecimal.valueOf(1200));
    when(meter.label(any(), any())).thenReturn("이번 일 약 120원 · 이번 달 청구 예정 1,200원 (MVP 기간 무료)");

    // when
    var card = progress.card(job, List.of(), 7L);

    // then
    assertThat(card.title()).startsWith("세븐이 장부 입력·분개를 준비했어요");
    assertThat(card.title()).doesNotContain("원");
    assertThat(card.detail()).isEqualTo("분개 3건 준비");
    assertThat(card.approvals()).isEqualTo(3);
    assertThat(card.more()).contains("이번 일 약 120원 · 이번 달 청구 예정 1,200원 (MVP 기간 무료)");
  }

  @Test
  void givenDispatchDisconnected_whenQueuedProduction_thenNeedsConnection() {
    // given
    var worker = mock(CodiWorkerDispatch.class);
    when(dispatch.getIfAvailable()).thenReturn(worker);
    when(worker.configured()).thenReturn(false);
    when(worker.disconnectedNotice()).thenReturn(java.util.Optional.of("연결이 끊겼어요"));
    var job = job("00000000-0000-4000-8000-000000000003", CoordPcTaskService.KIND, "{\"title\":\"예상문제\"}");

    // when
    var card = progress.card(job, List.of(), 7L);

    // then
    assertThat(card.needsConnection()).isTrue();
    assertThat(card.title()).isEqualTo("세븐에게 「예상문제」 맡겼어요.");
  }

  @Test
  void givenOtherUsersJobs_whenCards_thenOnlyOwnJobsQueried() {
    // given
    when(jobs.findTop50ByUserIdOrderByCreatedAtDesc(7L)).thenReturn(List.of());

    // when
    var cards = progress.cards(owner);

    // then
    assertThat(cards).isEmpty();
    verify(jobs).findTop50ByUserIdOrderByCreatedAtDesc(7L);
    verify(jobs, never()).findTop50ByUserIdOrderByCreatedAtDesc(8L);
  }

  @Test
  void givenFailedJob_whenTitle_thenNoBrokenParticle() {
    // given / when
    String title = CodiWorkProgress.title("FAILED", "장부 정리", "LEDGER", true, 0);

    // then
    assertThat(title).isEqualTo("세븐이 「장부 정리」 끝내지 못했어요.");
  }
}
