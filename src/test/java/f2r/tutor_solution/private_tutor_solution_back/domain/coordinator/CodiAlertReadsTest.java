package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class CodiAlertReadsTest {
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 8, 0);
  private static final String OLD = "20000000-0000-0000-0000-000000000001";
  private static final String MOVING = "20000000-0000-0000-0000-000000000002";
  private final CoordJobRepository jobs = mock(CoordJobRepository.class);
  private final CoordJobEventRepository events = mock(CoordJobEventRepository.class);
  private final CodiAlertReads reads = new CodiAlertReads(jobs, events,
      Clock.fixed(NOW.atZone(KstTime.ZONE).toInstant(), KstTime.ZONE));

  @Test
  void givenOneUntouchedAndOneProgressingJob_whenCountingStalled_thenUsesTheFactoryRule() {
    // given
    var old = job(OLD, CoordJob.RUNNING, NOW.minusDays(2));
    var moving = job(MOVING, CoordJob.QUEUED, NOW.minusDays(2));
    when(jobs.findTop50ByUserIdAndKindAndStatusInOrderByCreatedAtAsc(7L, CoordPcTaskService.KIND,
        List.of(CoordJob.QUEUED, CoordJob.RUNNING))).thenReturn(List.of(old, moving));
    when(events.findAllByJobIdInOrderByAtAscEventIdAsc(List.of(OLD, MOVING))).thenReturn(List.of(
        new CoordJobEvent(MOVING, NOW.minusHours(1), "WEB", "owner", CoordJob.QUEUED, CoordJob.QUEUED, "진행")));

    // when
    int stalled = reads.stalledJobs(7L);

    // then
    assertThat(stalled).isEqualTo(1);
  }

  @Test
  void givenNoActiveJobs_whenCountingStalled_thenSkipsEventLookup() {
    // given
    when(jobs.findTop50ByUserIdAndKindAndStatusInOrderByCreatedAtAsc(7L, CoordPcTaskService.KIND,
        List.of(CoordJob.QUEUED, CoordJob.RUNNING))).thenReturn(List.of());

    // when / then
    assertThat(reads.stalledJobs(7L)).isZero();
    verifyNoInteractions(events);
  }

  @Test
  void givenUnexpiredDrafts_whenCountingApprovals_thenAsksWithTheCurrentKstTime() {
    // given
    when(jobs.countByUserIdAndStatusAndExpiresAtAfter(7L, CoordJob.REVIEW_REQUIRED, NOW)).thenReturn(3L);

    // when / then
    assertThat(reads.pendingApprovals(7L)).isEqualTo(3);
  }

  private static CoordJob job(String id, String status, LocalDateTime updated) {
    var job = new CoordJob(id, 7L, null, id, CoordPcTaskService.KIND, "WEB",
        "test", "{\"title\":\"시험\",\"type\":\"EXPECTED\",\"track\":\"SCHOOL_ENGLISH\"}", "", updated, updated.plusDays(7));
    job.moveTo(status, updated);
    return job;
  }
}
