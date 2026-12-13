package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 맡긴 작업 상태 카드(코디 「먼저 알리기」 재료). 본인의 제작(PC_TASK)·인강(LECTURE)·서버 작업(SERVER_TASK) 중
 * 진행 중이거나 하루 안에 끝난 것을 단계(QUEUED → STARTED → REVIEW → DONE / FAILED)와 함께 돌려준다.
 * 사용 금액과 작업 번호는 펼침 줄(more)에만 둔다.
 */
@Service
public class CodiWorkProgress {
  static final int MAX = 3;
  static final int DONE_HOURS = 24;
  static final Set<String> KINDS = Set.of(CoordPcTaskService.KIND, CoordLectureService.KIND, ServerTaskService.KIND);
  static final Set<String> OPEN = Set.of(CoordJob.QUEUED, CoordJob.APPROVED, CoordJob.RUNNING);
  private static final JsonMapper JSON = JsonMapper.builder().build();

  /**
   * phase: QUEUED·STARTED·REVIEW·DONE·FAILED. downloads: 완성 파일 [{label,url}]. approvals: 코디 승인 카드로 넘긴 초안 수.
   * needsConnection: 자동 시작 연결이 없어 대기열에 머무는 작업. more: 펼침 줄(금액·작업 번호).
   */
  public record Card(String jobId, String kind, String type, String phase, String title, String detail,
      List<Map<String, String>> downloads, int approvals, boolean needsConnection, List<String> more) {}

  private final CoordJobRepository jobs;
  private final CoordJobEventRepository events;
  private final ObjectProvider<CodiWorkerDispatch> dispatch;
  private final ObjectProvider<ServerTaskUsage> usage;
  private final Clock clock;

  @Autowired
  public CodiWorkProgress(CoordJobRepository jobs, CoordJobEventRepository events,
      ObjectProvider<CodiWorkerDispatch> dispatch, ObjectProvider<ServerTaskUsage> usage) {
    this(jobs, events, dispatch, usage, Clock.system(KstTime.ZONE));
  }

  CodiWorkProgress(CoordJobRepository jobs, CoordJobEventRepository events, ObjectProvider<CodiWorkerDispatch> dispatch,
      ObjectProvider<ServerTaskUsage> usage, Clock clock) {
    this.jobs = jobs;
    this.events = events;
    this.dispatch = dispatch;
    this.usage = usage;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<Card> cards(AuthenticatedPrincipal p) {
    if (p == null || p.userId() == null) return List.of();
    LocalDateTime since = LocalDateTime.now(clock).minusHours(DONE_HOURS);
    var shown = jobs.findTop50ByUserIdOrderByCreatedAtDesc(p.userId()).stream()
        .filter(j -> KINDS.contains(j.getKind()))
        .filter(j -> OPEN.contains(j.getStatus())
            || Set.of(CoordJob.COMPLETED, CoordJob.FAILED).contains(j.getStatus()) && j.getUpdatedAt().isAfter(since))
        .limit(MAX).toList();
    if (shown.isEmpty()) return List.of();
    Map<String, List<CoordJobEvent>> history = events
        .findAllByJobIdInOrderByAtAscEventIdAsc(shown.stream().map(CoordJob::getJobId).toList()).stream()
        .collect(Collectors.groupingBy(CoordJobEvent::getJobId));
    var out = new ArrayList<Card>();
    for (var job : shown) out.add(card(job, history.getOrDefault(job.getJobId(), List.of()), p.userId()));
    return out;
  }

  Card card(CoordJob job, List<CoordJobEvent> history, long userId) {
    JsonNode plan = JSON.readTree(job.getPlanJson());
    JsonNode result = job.getResultJson() == null ? JSON.createObjectNode() : JSON.readTree(job.getResultJson());
    String phase = phase(job, history);
    String name = name(job.getKind(), plan);
    boolean server = ServerTaskService.KIND.equals(job.getKind());
    int approvals = result.path("approvals").asInt(0);
    var downloads = new ArrayList<Map<String, String>>();
    for (JsonNode d : result.path("downloads")) {
      String url = d.path("url").asText("");
      if (!url.isEmpty()) downloads.add(Map.of("label", d.path("label").asText("파일"), "url", url));
    }
    boolean needsConnection = "QUEUED".equals(phase) && !server && needsConnection();
    String type = plan.path("type").asText("");
    String title = title(phase, name, type, server, approvals);
    String detail = switch (phase) {
      case "QUEUED" -> needsConnection ? "자동 시작 연결이 끊겨 있어요. 연결만 해 주시면 바로 시작해요." : "시작되면 여기서 바로 알려 드릴게요.";
      case "STARTED", "REVIEW" -> "끝나면 결과를 여기 바로 보여 드릴게요.";
      case "DONE" -> firstLine(result.path("summary").asText(""));
      default -> firstLine(job.getError() == null ? "" : job.getError());
    };
    var more = new ArrayList<String>();
    if (server) {
      var meter = usage.getIfAvailable();
      if (meter != null) {
        try {
          BigDecimal cost = meter.jobCost(job.getJobId());
          more.add(meter.label(cost, meter.monthTotal(userId)));
        } catch (RuntimeException ignored) {
          // 금액을 못 읽어도 상태 카드는 보인다.
        }
      }
    }
    more.add("작업 번호 " + job.getJobId().substring(0, 8));
    return new Card(job.getJobId(), job.getKind(), type, phase, title, detail,
        List.copyOf(downloads.subList(0, Math.min(2, downloads.size()))), approvals, needsConnection, List.copyOf(more));
  }

  /** 단계: 대기(호출 기록이 있으면 시작됨) · 처리 중(검수 기록이 있으면 검토 중) · 완료 · 실패. */
  static String phase(CoordJob job, List<CoordJobEvent> history) {
    String status = job.getStatus();
    if (CoordJob.COMPLETED.equals(status)) return "DONE";
    if (CoordJob.FAILED.equals(status)) return "FAILED";
    if (CoordJob.RUNNING.equals(status)) {
      boolean review = history.stream().anyMatch(e -> CoordPcTaskService.REVIEW_ACTOR.equals(e.getActor())
          || FactoryStage.STAGE_ACTOR.equals(e.getActor()) && e.getMessage() != null && e.getMessage().contains("REVIEW"));
      return review ? "REVIEW" : "STARTED";
    }
    return CodiWorkerDispatch.started(history) ? "STARTED" : "QUEUED";
  }

  /** 화면에 보이는 작업자 이름. 코디는 맡기고 알려 주고, 일은 이 이름으로 보인다. */
  public static final String WORKER = "세븐";
  private static final Map<String, String> DONE_WITH_APPROVAL = Map.of(
      "LEDGER", WORKER + "이 장부 입력·분개를 준비했어요. 승인하면 장부에 넣어요.",
      "WIKI", WORKER + "이 자료를 만들어 Wiki에 올릴 준비를 했어요. 승인하면 올려요.");

  static String title(String phase, String name, String type, boolean server, int approvals) {
    String quoted = "「" + name + "」";
    return switch (phase) {
      case "QUEUED" -> WORKER + "에게 " + quoted + " 맡겼어요.";
      case "STARTED" -> WORKER + "이 " + quoted + (server ? " 하고 있어요." : " 만들고 있어요.");
      case "REVIEW" -> WORKER + "이 " + quoted + " 검토하고 있어요.";
      case "DONE" -> approvals > 0
          ? DONE_WITH_APPROVAL.getOrDefault(type, WORKER + "이 " + quoted + " 준비했어요. 승인만 해 주세요.")
          : WORKER + "이 " + quoted + " 끝냈어요.";
      default -> WORKER + "이 " + quoted + " 끝내지 못했어요.";
    };
  }

  static String name(String kind, JsonNode plan) {
    if (CoordLectureService.KIND.equals(kind)) {
      String concept = plan.path("concept").asText("").strip();
      return "인강" + (concept.isEmpty() ? "" : " · " + clip(concept, 24));
    }
    String title = plan.path("title").asText("").replaceFirst("^제작 작업 · ", "").strip();
    return title.isEmpty() ? "맡긴 일" : clip(title, 40);
  }

  private boolean needsConnection() {
    var worker = dispatch.getIfAvailable();
    return worker != null && !worker.configured() && worker.disconnectedNotice().isPresent();
  }

  static String firstLine(String text) {
    String first = text == null ? "" : text.strip().split("\n", 2)[0].strip();
    return clip(first, 100);
  }

  private static String clip(String value, int max) {
    return value.length() <= max ? value : value.substring(0, max) + "…";
  }
}
