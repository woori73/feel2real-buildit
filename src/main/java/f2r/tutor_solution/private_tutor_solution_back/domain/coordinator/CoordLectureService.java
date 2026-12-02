package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코디 인강 제작 대기열(2026-12-02, 대표 지시: 전용 도구 개발). 설계서 {@code docs/codi/LECTURE_VIDEO_SPEC_r2.md}.
 *
 * <p>원장이 클로드 앱(F2R 코디)에서 "덕명중 L5 관계대명사 20초 인강 만들어줘"처럼 말하면 {@code f2r_lecture_request}로 인강 작업을
 * CONTI(콘티 작업) 상태로 만든다. 코디와 장면별 콘티(시간·화면·내레이션·연출)를 함께 다듬으며 {@code f2r_lecture_conti_save}로 버전을
 * 쌓고({@link CoordJobEvent}), {@code f2r_lecture_conti_read}로 최신·이전·버전 수를 본다. 승인·렌더(APPROVED→RENDERING→DONE)와
 * 요금 고지는 2단계에서 붙인다.
 *
 * <p>저장은 기존 {@code coord_jobs}(kind = LECTURE)를 쓴다 — 새 테이블 없음. 콘티 최신본은 {@code plan_json.scenes},
 * 버전 변경 기록은 {@code coord_job_events}(actor = LECTURE). 본인(같은 계정) 작업만 다룬다.
 *
 * <p>1단계 권한: 관리자(F2R 내부)만. 학원 원장(TUTOR) 개방은 요금 예약·차감이 붙는 2단계와 함께 연다(과금 전 무료 생성 방지).
 */
@Service
public class CoordLectureService {

  public static final String KIND = "LECTURE";
  /** 콘티 작업 중(승인 전). CoordJob status 컬럼 길이 20 안. */
  public static final String CONTI = "conti";
  static final String ACTOR = "LECTURE";
  static final int KEEP_DAYS = 30;
  static final int MIN_LENGTH_SEC = 20;
  static final int MAX_LENGTH_SEC = 600;
  static final int MAX_SCENES = 30;
  static final int MAX_SCENE_SEC = 120;
  /** 장면 시간 합이 목표 길이에서 이만큼까지 벗어나도 허용(대략 맞으면 됨). */
  static final double LENGTH_TOLERANCE = 0.3;
  static final Set<String> STYLES = Set.of("CHALK", "SLIDE", "CHARACTER", "MIX");
  static final Map<String, String> STYLE_LABEL = Map.of("CHALK", "칠판형", "SLIDE", "슬라이드형",
      "CHARACTER", "캐릭터 영상형", "MIX", "혼합형");
  /** 대표 결정 2026-12-02: 초기에는 칠판형((가))만. */
  static final String DEFAULT_STYLE = "CHALK";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final CoordJobRepository jobs;
  private final CoordJobEventRepository events;
  private final CodiProductionUsage usage;
  private final Clock clock;

  @Autowired
  public CoordLectureService(CoordJobRepository jobs, CoordJobEventRepository events, CodiProductionUsage usage) {
    this(jobs, events, usage, Clock.system(KstTime.ZONE));
  }

  CoordLectureService(CoordJobRepository jobs, CoordJobEventRepository events, CodiProductionUsage usage, Clock clock) {
    this.jobs = jobs;
    this.events = events;
    this.usage = usage;
    this.clock = clock;
  }

  /** 인강 맡기기: concept·lengthSec·style?·voice?·source?·deliverTo?. 같은 requestId는 같은 작업(중복 방지). */
  @Transactional
  public Map<String, Object> request(AuthenticatedPrincipal p, String clientName, JsonNode a) {
    CoordinatorService.requireAdmin(p);
    var account = new CodiProductionUsage.Account(CodiProductionUsage.F2R_ACADEMY, CodiProductionUsage.F2R_BUSINESS);
    String req = CoordinatorService.requireRequestId(text(a, "requestId"));
    jobs.lockDraftOwner(p.userId());
    var existing = jobs.findByUserIdAndRequestId(p.userId(), req);
    if (existing.isPresent()) {
      CoordJob job = existing.get();
      if (!KIND.equals(job.getKind())) throw new AccessDeniedException("다른 업무에 사용된 요청 ID입니다.");
      return view(job, true);
    }
    String concept = text(a, "concept");
    if (concept.isBlank()) throw new IllegalArgumentException("concept(무엇을 가르칠지)를 적어 주세요.");
    int lengthSec = a.hasNonNull("lengthSec") ? a.get("lengthSec").asInt() : 0;
    if (lengthSec < MIN_LENGTH_SEC || lengthSec > MAX_LENGTH_SEC) {
      throw new IllegalArgumentException("lengthSec는 " + MIN_LENGTH_SEC + "~" + MAX_LENGTH_SEC + "초 사이로 주세요.");
    }
    String style = a.hasNonNull("style") ? text(a, "style").toUpperCase() : DEFAULT_STYLE;
    if (!STYLES.contains(style)) {
      throw new IllegalArgumentException("style은 CHALK(칠판형)·SLIDE·CHARACTER·MIX 중 하나입니다.");
    }

    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("concept", clip(concept, 500));
    plan.put("lengthSec", lengthSec);
    plan.put("style", style);
    if (a.hasNonNull("voice")) plan.put("voice", clip(text(a, "voice"), 100));
    if (a.hasNonNull("source")) plan.put("source", JSON.convertValue(a.get("source"), Map.class));
    if (a.hasNonNull("deliverTo")) plan.put("deliverTo", clip(text(a, "deliverTo"), 200));
    plan.put("academyId", account.academyId());
    plan.put("contiVersion", 0);
    plan.put("scenes", List.of());
    String title = "인강 · " + STYLE_LABEL.get(style) + " · " + lengthSec + "초 · " + clip(concept, 40);
    plan.put("title", title);
    plan.put("aiTitle", title);

    String planJson = JSON.writeValueAsString(plan);
    LocalDateTime now = now();
    CoordJob job = new CoordJob(UUID.randomUUID().toString(), p.userId(), account.businessId(), req, KIND, "MCP",
        clientName == null ? null : clip(clientName, 100), planJson, CoordinatorService.sha256(planJson), now,
        now.plusDays(KEEP_DAYS));
    job.moveTo(CONTI, now);
    jobs.save(job);
    log(job, p.loginId(), null, CONTI, "인강 요청 · " + title);
    Map<String, Object> out = view(job, true);
    out.put("message", "인강 작업을 만들었습니다. 코디와 장면별 콘티를 정한 뒤 f2r_lecture_conti_save로 저장하세요."
        + " 승인·요금 고지·렌더는 다음 단계에서 붙습니다.");
    return out;
  }

  /** 콘티 저장(새 버전). scenes[{no, sec, screen, narration, visual?}]. 장면 시간 합이 목표 길이에 대략 맞아야 한다. */
  @Transactional
  public Map<String, Object> contiSave(AuthenticatedPrincipal p, String jobId, JsonNode a) {
    CoordJob job = requireContiJob(p, jobId);
    JsonNode scenesNode = a.get("scenes");
    if (scenesNode == null || !scenesNode.isArray() || scenesNode.isEmpty()) {
      throw new IllegalArgumentException("scenes(장면 목록)를 하나 이상 주세요.");
    }
    if (scenesNode.size() > MAX_SCENES) {
      throw new IllegalArgumentException("장면은 최대 " + MAX_SCENES + "개까지입니다.");
    }
    List<Map<String, Object>> scenes = new ArrayList<>();
    int sumSec = 0;
    for (int i = 0; i < scenesNode.size(); i++) {
      JsonNode s = scenesNode.get(i);
      int sec = s.hasNonNull("sec") ? s.get("sec").asInt() : 0;
      if (sec < 1 || sec > MAX_SCENE_SEC) {
        throw new IllegalArgumentException((i + 1) + "번 장면의 sec(초)는 1~" + MAX_SCENE_SEC + " 사이여야 합니다.");
      }
      String narration = s.hasNonNull("narration") ? s.get("narration").asText() : "";
      if (narration.isBlank()) throw new IllegalArgumentException((i + 1) + "번 장면의 narration(내레이션)이 비어 있습니다.");
      Map<String, Object> scene = new LinkedHashMap<>();
      scene.put("no", s.hasNonNull("no") ? s.get("no").asInt() : i + 1);
      scene.put("sec", sec);
      scene.put("screen", s.hasNonNull("screen") ? clip(s.get("screen").asText(), 500) : "");
      scene.put("narration", clip(narration, 1000));
      if (s.hasNonNull("visual")) scene.put("visual", clip(s.get("visual").asText(), 500));
      scenes.add(scene);
      sumSec += sec;
    }
    Map<String, Object> plan = JSON.convertValue(JSON.readTree(job.getPlanJson()), Map.class);
    int lengthSec = ((Number) plan.getOrDefault("lengthSec", 0)).intValue();
    double lo = lengthSec * (1 - LENGTH_TOLERANCE);
    double hi = lengthSec * (1 + LENGTH_TOLERANCE);
    if (sumSec < lo || sumSec > hi) {
      throw new IllegalArgumentException("장면 시간 합(" + sumSec + "초)이 목표 길이(" + lengthSec + "초)와 너무 다릅니다."
          + " " + (int) Math.ceil(lo) + "~" + (int) Math.floor(hi) + "초 사이로 맞춰 주세요.");
    }
    int nextVersion = ((Number) plan.getOrDefault("contiVersion", 0)).intValue() + 1;
    plan.put("contiVersion", nextVersion);
    plan.put("scenes", scenes);
    String planJson = JSON.writeValueAsString(plan);
    job.replacePlan(planJson, CoordinatorService.sha256(planJson), now());
    jobs.save(job);
    log(job, p.loginId(), CONTI, CONTI, "콘티 v" + nextVersion + " 저장 · 장면 " + scenes.size() + "개 · " + sumSec + "초");
    Map<String, Object> out = view(job, true);
    out.put("message", "콘티 v" + nextVersion + "를 저장했습니다. 장면 " + scenes.size() + "개, 합계 " + sumSec + "초.");
    return out;
  }

  /** 콘티 보기: 최신 장면 + 버전 수 + 버전별 저장 기록. */
  @Transactional(readOnly = true)
  public Map<String, Object> contiRead(AuthenticatedPrincipal p, String jobId) {
    CoordJob job = requireOwnJob(p, jobId);
    Map<String, Object> out = view(job, true);
    List<Map<String, Object>> history = new ArrayList<>();
    for (CoordJobEvent e : events.findAllByJobIdOrderByAtAscEventIdAsc(job.getJobId())) {
      if (!ACTOR.equals(e.getActor())) continue;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("at", e.getAt().toString());
      row.put("message", e.getMessage());
      history.add(row);
    }
    out.put("history", history);
    return out;
  }

  /** 인강 현황: 상태·콘티 버전·(완료 시) 결과. */
  @Transactional(readOnly = true)
  public Map<String, Object> status(AuthenticatedPrincipal p, String jobId) {
    return view(requireOwnJob(p, jobId), true);
  }

  // --- 내부 ---

  private CoordJob requireOwnJob(AuthenticatedPrincipal p, String jobId) {
    CoordinatorService.requireAdmin(p);
    return jobs.findById(jobId)
        .filter(j -> KIND.equals(j.getKind()) && j.getUserId().equals(p.userId()))
        .orElseThrow(() -> new AccessDeniedException("인강 작업을 찾을 수 없습니다."));
  }

  private CoordJob requireContiJob(AuthenticatedPrincipal p, String jobId) {
    CoordJob job = requireOwnJob(p, jobId);
    if (!CONTI.equals(job.getStatus())) {
      throw new IllegalStateException("콘티를 저장할 수 있는 상태가 아닙니다(현재: " + job.getStatus() + ").");
    }
    return job;
  }

  private Map<String, Object> view(CoordJob job, boolean withScenes) {
    JsonNode plan = JSON.readTree(job.getPlanJson());
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("jobId", job.getJobId());
    out.put("status", job.getStatus());
    out.put("title", plan.path("title").asText(""));
    out.put("concept", plan.path("concept").asText(""));
    out.put("lengthSec", plan.path("lengthSec").asInt(0));
    out.put("style", plan.path("style").asText(DEFAULT_STYLE));
    if (plan.hasNonNull("voice")) out.put("voice", plan.get("voice").asText());
    out.put("contiVersion", plan.path("contiVersion").asInt(0));
    if (withScenes) out.put("scenes", JSON.convertValue(plan.path("scenes"), List.class));
    if (job.getResultJson() != null) out.put("result", JSON.convertValue(JSON.readTree(job.getResultJson()), Map.class));
    if (job.getError() != null) out.put("error", job.getError());
    return out;
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock).withSecond(0).withNano(0);
  }

  private void log(CoordJob j, String loginId, String from, String to, String message) {
    events.save(new CoordJobEvent(j.getJobId(), LocalDateTime.now(clock), ACTOR, loginId, from, to, message));
  }

  private static String text(JsonNode a, String f) {
    return a.hasNonNull(f) ? a.get(f).asText().trim() : "";
  }

  private static String clip(String s, int max) {
    return s == null ? null : s.length() > max ? s.substring(0, max) : s;
  }
}
