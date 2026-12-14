package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코디 「맡긴 일」 카드(제작·인강·서버 작업)를 대화에서 보고 취소한다. 취소는 종류마다 기존 규칙을 그대로 쓴다:
 * 제작 = 대기 중 또는 하루 넘게 멈춘 처리 중, 인강 = 콘티·승인(렌더 대기) 또는 하루 넘게 멈춘 렌더 중(예약 환원·청구 없음),
 * 서버 작업 = 대기 중. 본인 작업만.
 */
@Service
public class CodiWorkCancel {
  static final int MAX_IDS = 50;
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final CoordJobRepository jobs;
  private final CoordJobEventRepository events;
  private final ObjectProvider<CoordPcTaskService> pcTasks;
  private final ObjectProvider<CoordLectureService> lectures;
  private final ObjectProvider<ServerTaskService> serverTasks;
  private final Clock clock;

  @Autowired
  public CodiWorkCancel(CoordJobRepository jobs, CoordJobEventRepository events, ObjectProvider<CoordPcTaskService> pcTasks,
      ObjectProvider<CoordLectureService> lectures, ObjectProvider<ServerTaskService> serverTasks) {
    this(jobs, events, pcTasks, lectures, serverTasks, Clock.system(KstTime.ZONE));
  }

  CodiWorkCancel(CoordJobRepository jobs, CoordJobEventRepository events, ObjectProvider<CoordPcTaskService> pcTasks,
      ObjectProvider<CoordLectureService> lectures, ObjectProvider<ServerTaskService> serverTasks, Clock clock) {
    this.jobs = jobs;
    this.events = events;
    this.pcTasks = pcTasks;
    this.lectures = lectures;
    this.serverTasks = serverTasks;
    this.clock = clock;
  }

  /** 끝나지 않은 본인 작업 전부(새것부터): jobId·kind·status·phase·title·cancellable. 카드와 같은 기준. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> open(AuthenticatedPrincipal p) {
    if (p == null || p.userId() == null) return List.of();
    var open = jobs.findTop50ByUserIdOrderByCreatedAtDesc(p.userId()).stream()
        .filter(j -> CodiWorkProgress.KINDS.contains(j.getKind()) && CodiWorkProgress.OPEN.contains(j.getStatus()))
        .toList();
    if (open.isEmpty()) return List.of();
    Map<String, List<CoordJobEvent>> history = events
        .findAllByJobIdInOrderByAtAscEventIdAsc(open.stream().map(CoordJob::getJobId).toList()).stream()
        .collect(Collectors.groupingBy(CoordJobEvent::getJobId));
    LocalDateTime now = LocalDateTime.now(clock);
    var out = new ArrayList<Map<String, Object>>();
    for (CoordJob j : open) {
      var h = history.getOrDefault(j.getJobId(), List.of());
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("jobId", j.getJobId());
      row.put("kind", j.getKind());
      row.put("status", j.getStatus());
      row.put("phase", CodiWorkProgress.phase(j, h));
      row.put("title", CodiWorkProgress.name(j.getKind(), JSON.readTree(j.getPlanJson())));
      row.put("cancellable", cancellable(j, h, now));
      out.add(row);
    }
    return out;
  }

  static boolean cancellable(CoordJob j, List<CoordJobEvent> history, LocalDateTime now) {
    String status = j.getStatus();
    return switch (j.getKind()) {
      case CoordPcTaskService.KIND -> CoordJob.QUEUED.equals(status) || CoordFactoryService.stalled(j, history, now);
      case CoordLectureService.KIND -> CoordLectureService.CONTI.equals(status) || CoordJob.APPROVED.equals(status)
          || CoordFactoryService.stalled(j, history, now);
      case ServerTaskService.KIND -> CoordJob.QUEUED.equals(status);
      default -> false;
    };
  }

  /** 고른 작업을 종류별 취소 규칙으로 하나씩 취소한다. 안 되는 작업은 건너뛰고 이유를 돌려준다. */
  public Map<String, Object> cancel(AuthenticatedPrincipal p, List<String> jobIds) {
    if (jobIds == null || jobIds.isEmpty() || jobIds.size() > MAX_IDS) {
      throw new IllegalArgumentException("취소할 작업(jobIds)을 1~" + MAX_IDS + "개 골라 주세요.");
    }
    List<String> cancelled = new ArrayList<>();
    List<Map<String, String>> skipped = new ArrayList<>();
    for (String id : jobIds.stream().distinct().toList()) {
      try {
        CoordJob job = jobs.findById(id == null ? "" : id)
            .filter(j -> p != null && j.getUserId().equals(p.userId()))
            .orElseThrow(() -> new IllegalArgumentException("본인 작업이 아니거나 없는 작업입니다."));
        switch (job.getKind()) {
          case CoordPcTaskService.KIND -> pcTasks.getObject().cancel(p, id);
          case CoordLectureService.KIND -> lectures.getObject().cancel(p, id);
          case ServerTaskService.KIND -> serverTasks.getObject().cancel(p, id);
          default -> throw new IllegalArgumentException("코디가 맡긴 일이 아닙니다.");
        }
        cancelled.add(id);
      } catch (RuntimeException e) {
        skipped.add(Map.of("jobId", String.valueOf(id), "reason", e.getMessage() == null ? "취소하지 못했어요." : e.getMessage()));
      }
    }
    return Map.of("cancelled", cancelled, "skipped", skipped);
  }
}
