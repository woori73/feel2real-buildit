package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class CoordFactoryStalledTest {
  private static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "ADMIN");
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 16, 0);
  private static final String FIRST = "10000000-0000-0000-0000-000000000001";
  private static final String SECOND = "10000000-0000-0000-0000-000000000002";
  private final CoordJobRepository jobs = mock(CoordJobRepository.class);
  private final CoordJobEventRepository events = mock(CoordJobEventRepository.class);
  private final CoordFactoryService factory = new CoordFactoryService(null, jobs, events, mock(FactoryExamPublisher.class), null,
      Clock.fixed(NOW.atZone(KstTime.ZONE).toInstant(), KstTime.ZONE));

  @Test
  void givenJobsAtCutoff_whenReadingBoard_thenOnlyUnchangedActiveJobIsStalled() {
    // given
    var queued = job(FIRST, 7L, CoordJob.QUEUED, NOW.minusHours(24));
    var running = job(SECOND, 7L, CoordJob.RUNNING, NOW.minusDays(2));
    var progress = new CoordJobEvent(SECOND, NOW.minusMinutes(5), "WEB", "owner",
        CoordJob.RUNNING, CoordJob.RUNNING, "자료 검수");
    when(jobs.findTop100ByUserIdAndKindOrderByCreatedAtDesc(7L, CoordPcTaskService.KIND))
        .thenReturn(List.of(queued, running));
    when(events.findAllByJobIdInOrderByAtAscEventIdAsc(List.of(FIRST, SECOND))).thenReturn(List.of(progress));

    // when / then
    assertThat(factory.board(OWNER).get("jobs").toString()).contains("stalled=true", "stateLabel=멈춤", "stalled=false");
    assertThat(CoordFactoryService.stalled(queued, List.of(), NOW.minusSeconds(1))).isFalse();
    assertThat(CoordFactoryService.stalled(running, List.of(progress), NOW)).isFalse();
    assertThat(CoordFactoryService.stalled(job(SECOND, 7L, CoordJob.COMPLETED, NOW.minusDays(3)), List.of(), NOW)).isFalse();
  }

  @Test
  void givenOwnerSelectsTwoJobs_whenOneWasUpdated_thenOnlyStalledJobIsCancelledAndAudited() {
    // given
    var stale = job(FIRST, 7L, CoordJob.RUNNING, NOW.minusDays(3));
    var fresh = job(SECOND, 7L, CoordJob.QUEUED, NOW.minusMinutes(10));
    when(jobs.findLockedByJobIdAndKind(FIRST, CoordPcTaskService.KIND)).thenReturn(Optional.of(stale));
    when(jobs.findLockedByJobIdAndKind(SECOND, CoordPcTaskService.KIND)).thenReturn(Optional.of(fresh));

    // when
    var result = factory.cancelStalled(OWNER, List.of(SECOND, FIRST, FIRST));

    // then
    assertThat(result).containsEntry("cancelled", List.of(FIRST)).containsEntry("skipped", 1);
    assertThat(stale.getStatus()).isEqualTo(CoordJob.CANCELLED);
    assertThat(fresh.getStatus()).isEqualTo(CoordJob.QUEUED);
    verify(events).save(argThat(e -> FIRST.equals(e.getJobId()) && CoordJob.CANCELLED.equals(e.getToStatus())));
  }

  @Test
  void givenOneForeignJob_whenOwnerRequestsBatchCancel_thenEntireRequestIsRejected() {
    // given
    var own = job(FIRST, 7L, CoordJob.QUEUED, NOW.minusDays(3));
    when(jobs.findLockedByJobIdAndKind(FIRST, CoordPcTaskService.KIND)).thenReturn(Optional.of(own));
    when(jobs.findLockedByJobIdAndKind(SECOND, CoordPcTaskService.KIND))
        .thenReturn(Optional.of(job(SECOND, 8L, CoordJob.QUEUED, NOW.minusDays(3))));

    // when / then
    assertThatThrownBy(() -> factory.cancelStalled(OWNER, List.of(FIRST, SECOND)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(own.getStatus()).isEqualTo(CoordJob.QUEUED);
    verifyNoInteractions(events);
  }

  private static CoordJob job(String id, long owner, String status, LocalDateTime updated) {
    var job = new CoordJob(id, owner, null, id, CoordPcTaskService.KIND, "WEB",
        "test", "{\"title\":\"시험\",\"type\":\"EXPECTED\",\"track\":\"SCHOOL_ENGLISH\"}", "", updated, updated.plusDays(7));
    job.moveTo(status, updated);
    return job;
  }
}
