package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 서버 작업(coord_jobs kind=SERVER_TASK): 장부 입력·분개(LEDGER), 내신 Wiki 자료 올리기(WIKI).
 * 서버 작업자가 사용자의 연결 권한으로 초안까지만 만들고, 기록은 사용자가 코디 승인 카드에서 승인한 뒤에만 된다.
 * 상태: queued → running → completed / failed. 본인 작업만 보인다.
 */
@Service
public class ServerTaskService {
  public static final String KIND = "SERVER_TASK";
  public static final Set<String> TYPES = Set.of("LEDGER", "WIKI");
  public static final Map<String, String> TYPE_LABEL = Map.of("LEDGER", "장부 정리", "WIKI", "내신 Wiki 자료 올리기");
  public static final String ACTOR = "SERVER";
  static final int KEEP_DAYS = 14;
  static final int INSTRUCTION_LIMIT = 3000;
  private static final JsonMapper JSON = JsonMapper.builder().build();

  /** 작업자가 가져간 작업: 사용자·업무 공간·연결(grant)·종류·지시. */
  public record Claimed(String jobId, long userId, String role, long academyId, String grant, String type, String title,
      String instructions, String source) {}

  private final CoordJobRepository jobs;
  private final CoordJobEventRepository events;
  private final ApplicationEventPublisher publisher;
  private final Clock clock;

  @Autowired
  public ServerTaskService(CoordJobRepository jobs, CoordJobEventRepository events, ApplicationEventPublisher publisher) {
    this(jobs, events, publisher, Clock.system(KstTime.ZONE));
  }

  ServerTaskService(CoordJobRepository jobs, CoordJobEventRepository events, ApplicationEventPublisher publisher,
      Clock clock) {
    this.jobs = jobs;
    this.events = events;
    this.publisher = publisher;
    this.clock = clock;
  }

  /**
   * 맡기기. grant는 이 요청이 들어온 연결(작업자는 그 연결의 권한만 쓴다), academy는 업무 공간.
   * 같은 requestId 재시도는 같은 작업을 돌려준다.
   */
  @Transactional
  public Map<String, Object> request(AuthenticatedPrincipal p, String grant, long academy, JsonNode a) {
    if (p == null || p.userId() == null || !Set.of("TUTOR", "ADMIN").contains(p.role()))
      throw new AccessDeniedException("원장 계정만 맡길 수 있습니다.");
    if (grant == null || grant.isBlank()) throw new IllegalArgumentException("연결을 확인해 주세요.");
    String req = CoordinatorService.requireRequestId(text(a, "requestId"));
    jobs.lockDraftOwner(p.userId());
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      if (!KIND.equals(existing.get().getKind())) throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      return view(existing.get());
    }
    String type = text(a, "type").toUpperCase(java.util.Locale.ROOT);
    if (!TYPES.contains(type)) throw new IllegalArgumentException("type은 LEDGER·WIKI 중 하나입니다.");
    String instructions = text(a, "instructions");
    if (instructions.isEmpty() || instructions.length() > INSTRUCTION_LIMIT)
      throw new IllegalArgumentException("instructions(할 일)는 1~" + INSTRUCTION_LIMIT + "자입니다.");
    String source = clip(text(a, "source"), 300);
    String title = TYPE_LABEL.get(type);
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("academyId", academy);
    plan.put("action", KIND);
    plan.put("type", type);
    plan.put("title", title);
    plan.put("instructions", instructions);
    plan.put("source", source);
    plan.put("grant", grant);
    plan.put("role", p.role());
    String planJson = JSON.writeValueAsString(plan);
    LocalDateTime now = now();
    CoordJob job = new CoordJob(UUID.randomUUID().toString(), p.userId(), 0L, req, KIND, "MCP", null, planJson,
        CoordinatorService.sha256(planJson), now, now.plusDays(KEEP_DAYS));
    job.moveTo(CoordJob.QUEUED, now);
    jobs.save(job);
    log(job.getJobId(), null, CoordJob.QUEUED, "맡김 · " + title);
    publisher.publishEvent(new ServerTaskQueued(job.getJobId()));
    return view(job);
  }

  /** 대기 → 처리 중. 이미 누가 가져갔거나 없으면 비어 있다. */
  @Transactional
  public Optional<Claimed> claim(String jobId) {
    var found = jobs.findLockedByJobIdAndKind(jobId == null ? "" : jobId, KIND);
    if (found.isEmpty() || !CoordJob.QUEUED.equals(found.get().getStatus())) return Optional.empty();
    var job = found.get();
    job.moveTo(CoordJob.RUNNING, now());
    jobs.save(job);
    log(jobId, CoordJob.QUEUED, CoordJob.RUNNING, "시작");
    JsonNode plan = JSON.readTree(job.getPlanJson());
    return Optional.of(new Claimed(jobId, job.getUserId(), plan.path("role").asText("TUTOR"), plan.path("academyId").asLong(), plan.path("grant").asText(""),
        plan.path("type").asText(), plan.path("title").asText(), plan.path("instructions").asText(),
        plan.path("source").asText("")));
  }

  /** 본인의 대기 중 작업 취소. 작업자가 가져간 뒤(처리 중)에는 취소하지 않는다(멈춘 작업은 서버 작업자가 정리). */
  @Transactional
  public Map<String, Object> cancel(AuthenticatedPrincipal p, String jobId) {
    var job = jobs.findLockedByJobIdAndKind(jobId == null ? "" : jobId, KIND)
        .filter(j -> p != null && j.getUserId().equals(p.userId()))
        .orElseThrow(() -> new AccessDeniedException("본인 작업만 취소할 수 있습니다."));
    if (!CoordJob.QUEUED.equals(job.getStatus())) {
      throw new IllegalStateException("세븐이 이미 시작한 일이라 취소할 수 없어요.");
    }
    job.moveTo(CoordJob.CANCELLED, now());
    jobs.save(job);
    log(jobId, CoordJob.QUEUED, CoordJob.CANCELLED, "취소");
    return view(job);
  }

  /** 진행 기록(화면 상태 카드용). 내용·이름은 넣지 않는다. */
  @Transactional
  public void progress(String jobId, String message) {
    log(jobId, CoordJob.RUNNING, CoordJob.RUNNING, clip(message, 200));
  }

  /** 끝: summary는 사용자에게 보일 결과 한두 줄, approvals는 코디 승인 카드로 넘긴 초안 수. */
  @Transactional
  public void finish(String jobId, boolean ok, String summary, int approvals) {
    var found = jobs.findLockedByJobIdAndKind(jobId, KIND);
    if (found.isEmpty() || !CoordJob.RUNNING.equals(found.get().getStatus())) return;
    var job = found.get();
    String text = clip(summary == null ? "" : summary.strip(), 2000);
    if (ok) {
      job.complete(JSON.writeValueAsString(Map.of("summary", text, "approvals", approvals)), now());
      log(jobId, CoordJob.RUNNING, CoordJob.COMPLETED, "완료 · 승인 대기 " + approvals + "건");
    } else {
      job.fail(text, now());
      log(jobId, CoordJob.RUNNING, CoordJob.FAILED, "끝내지 못함");
    }
    jobs.save(job);
  }

  /** 대기 중으로 남은 작업(서버 재시작 등)과 오래 멈춘 처리 중 작업. */
  @Transactional(readOnly = true)
  public List<String> waiting(LocalDateTime queuedBefore) {
    return jobs.findTop20ByKindAndStatusAndUpdatedAtBeforeOrderByUpdatedAtAsc(KIND, CoordJob.QUEUED, queuedBefore)
        .stream().map(CoordJob::getJobId).toList();
  }

  @Transactional(readOnly = true)
  public List<String> stalled(LocalDateTime runningBefore) {
    return jobs.findTop20ByKindAndStatusAndUpdatedAtBeforeOrderByUpdatedAtAsc(KIND, CoordJob.RUNNING, runningBefore)
        .stream().map(CoordJob::getJobId).toList();
  }

  /** 본인 최근 작업(새것부터 10개). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> recent(AuthenticatedPrincipal p) {
    return jobs.findTop100ByUserIdAndKindOrderByCreatedAtDesc(p.userId(), KIND).stream().limit(10).map(this::view).toList();
  }

  Map<String, Object> view(CoordJob job) {
    JsonNode plan = JSON.readTree(job.getPlanJson());
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("jobId", job.getJobId());
    out.put("type", plan.path("type").asText());
    out.put("title", plan.path("title").asText());
    out.put("status", job.getStatus());
    if (job.getResultJson() != null) {
      JsonNode result = JSON.readTree(job.getResultJson());
      out.put("summary", result.path("summary").asText(""));
      out.put("approvals", result.path("approvals").asInt(0));
    }
    if (job.getError() != null) out.put("error", job.getError());
    return out;
  }

  private void log(String jobId, String from, String to, String message) {
    events.save(new CoordJobEvent(jobId, now(), ACTOR, null, from, to, message));
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }

  private static String text(JsonNode a, String key) {
    return a == null || !a.hasNonNull(key) ? "" : a.get(key).asText().strip();
  }

  private static String clip(String value, int max) {
    return value == null ? "" : value.length() <= max ? value : value.substring(0, max);
  }
}
