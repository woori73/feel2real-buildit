package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 코디 「먼저 알리기」가 쓰는 건수 읽기. 본인 작업만 세고, 내용·이름은 돌려주지 않는다. */
@Service
@Transactional(readOnly = true)
public class CodiAlertReads {
  private final CoordJobRepository jobs;
  private final CoordJobEventRepository events;
  private final Clock clock;

  @Autowired
  public CodiAlertReads(CoordJobRepository jobs, CoordJobEventRepository events) {
    this(jobs, events, Clock.system(KstTime.ZONE));
  }

  CodiAlertReads(CoordJobRepository jobs, CoordJobEventRepository events, Clock clock) {
    this.jobs = jobs;
    this.events = events;
    this.clock = clock;
  }

  /** 제작 현황판의 「멈춤」과 같은 규칙(24시간 동안 바뀐 것 없음)으로 내 제작 작업을 센다. */
  public int stalledJobs(Long userId) {
    var active = jobs.findTop50ByUserIdAndKindAndStatusInOrderByCreatedAtAsc(
        userId, CoordPcTaskService.KIND, List.of(CoordJob.QUEUED, CoordJob.RUNNING));
    if (active.isEmpty()) return 0;
    Map<String, List<CoordJobEvent>> byJob = events
        .findAllByJobIdInOrderByAtAscEventIdAsc(active.stream().map(CoordJob::getJobId).toList()).stream()
        .collect(Collectors.groupingBy(CoordJobEvent::getJobId));
    LocalDateTime now = LocalDateTime.now(clock);
    return (int) active.stream()
        .filter(job -> CoordFactoryService.stalled(job, byJob.getOrDefault(job.getJobId(), List.of()), now))
        .count();
  }

  /** 원장 승인을 기다리는 초안(만료 전) 수. */
  public int pendingApprovals(Long userId) {
    return (int) jobs.countByUserIdAndStatusAndExpiresAtAfter(userId, CoordJob.REVIEW_REQUIRED, LocalDateTime.now(clock));
  }
}
