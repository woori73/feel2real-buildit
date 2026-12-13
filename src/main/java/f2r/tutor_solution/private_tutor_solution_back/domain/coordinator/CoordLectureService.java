package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AccountMailService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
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
 * 버전 변경 기록은 {@code coord_job_events}(actor = LECTURE). 본인(같은 계정)·자기 학원 작업만 다룬다.
 *
 * <p>2단계(2026-12-02): 승인({@code approve}, 요금 고지 + confirm_token = 현재 콘티 해시)·렌더 작업자({@code claim}/
 * {@code progress}/{@code finish})·완성 메일({@link FactoryResultMailer})·사용량 기록({@link CodiProductionUsage})·소프트 취소를
 * 더하고, 요청·콘티·승인·현황·취소를 학원 원장(TUTOR)에게 연다. 렌더 작업자 도구(claim/progress/finish)는 F2R 관리자 전용이다.
 * 승인 뒤 콘티를 고치면 승인이 무효가 되어 다시 승인해야 한다(토큰이 콘티 해시에 묶여 있다).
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
  /** 요금 고지 표시용 예상 원가(2026-12-02 측정: (가) 칠판형 ≈ 분당 110원, 대부분 음성값). 실제 청구가는 원장이 요금제로 정한다. */
  static final int WON_PER_MINUTE = 110;
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final CoordJobRepository jobs;
  private final CoordJobEventRepository events;
  private final CodiProductionUsage usage;
  private final Clock clock;
  /** 인강 완료 메일. 없으면(테스트 등) 메일 없이 완료만 한다. */
  private FactoryResultMailer mailer;

  /** 완성 mp4(coord_job_files). finish의 다운로드 링크가 이 작업에 올린 파일인지 확인한다. */
  private FactoryFiles factoryFiles;

  /** 클라우드 작업자 바로 깨우기(승인 = 렌더 대기열에 오름). 없거나 설정이 없으면 지금처럼 대기만. */
  private CodiWorkerDispatch workerDispatch;

  @Autowired(required = false)
  void setWorkerDispatch(CodiWorkerDispatch workerDispatch) {
    this.workerDispatch = workerDispatch;
  }

  @Autowired(required = false)
  void setMailer(FactoryResultMailer mailer) {
    this.mailer = mailer;
  }

  @Autowired
  void setFactoryFiles(FactoryFiles factoryFiles) {
    this.factoryFiles = factoryFiles;
  }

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
    if (!CoordinatorMcpPolicy.allowsOnboarding(p)) {
      throw new AccessDeniedException("관리자 또는 학원 원장만 인강을 맡길 수 있습니다.");
    }
    var account = usage.account(p);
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
    if (!text(a, "deliverTo").isEmpty()) {
      try {
        plan.put("deliverTo", AccountMailService.requireEmail(text(a, "deliverTo")));
      } catch (RuntimeException e) {
        throw new IllegalArgumentException("deliverTo(완성 링크를 받을 이메일)를 올바르게 적어 주세요.");
      }
    }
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
    CoordJob job = requireEditableJob(p, jobId);
    boolean wasApproved = CoordJob.APPROVED.equals(job.getStatus());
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
    if (wasApproved) releaseReservation(academyId(job), plan); // 승인 무효 → 예약 환원 + 표시 제거
    String planJson = JSON.writeValueAsString(plan);
    String from = job.getStatus();
    job.replacePlan(planJson, CoordinatorService.sha256(planJson), now());
    if (wasApproved) job.moveTo(CONTI, now()); // 승인 뒤 콘티를 고치면 승인 무효 → 재승인 필요
    jobs.save(job);
    log(job, p.loginId(), from, CONTI, "콘티 v" + nextVersion + " 저장 · 장면 " + scenes.size() + "개 · " + sumSec + "초"
        + (wasApproved ? " · 승인 무효(재승인 필요)" : ""));
    Map<String, Object> out = view(job, true);
    out.put("message", "콘티 v" + nextVersion + "를 저장했습니다. 장면 " + scenes.size() + "개, 합계 " + sumSec + "초."
        + (wasApproved ? " 이전 승인은 무효가 됐습니다. 다시 승인해 주세요." : ""));
    return out;
  }

  /** 콘티 보기: 최신 장면 + 버전 수 + 버전별 저장 기록. */
  @Transactional(readOnly = true)
  public Map<String, Object> contiRead(AuthenticatedPrincipal p, String jobId) {
    CoordJob job = requireOwnJob(p, jobId, false);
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
    return view(requireOwnJob(p, jobId, false), true);
  }

  /**
   * 콘티 승인. confirm_token 없이 부르면 예상 분량·요금 summary와 confirm_token(현재 콘티 해시)을 돌려준다(상태 그대로).
   * 같은 토큰으로 다시 부르면 approved(렌더 대기)로 넘어간다. 콘티가 그사이 바뀌면 토큰이 달라져 다시 확인해야 한다.
   */
  @Transactional
  public Map<String, Object> approve(AuthenticatedPrincipal p, String jobId, String confirmToken) {
    boolean confirming = confirmToken != null && !confirmToken.isBlank();
    CoordJob job = requireOwnJob(p, jobId, confirming);
    if (!CONTI.equals(job.getStatus())) {
      throw new IllegalStateException("콘티 상태의 인강만 승인할 수 있습니다(현재: " + job.getStatus() + ").");
    }
    JsonNode plan = JSON.readTree(job.getPlanJson());
    if (plan.path("contiVersion").asInt(0) < 1 || plan.path("scenes").isEmpty()) {
      throw new IllegalStateException("먼저 f2r_lecture_conti_save로 콘티를 저장해 주세요.");
    }
    int seconds = 0;
    for (JsonNode s : plan.path("scenes")) seconds += s.path("sec").asInt(0);
    int minutes = Math.max(1, (int) Math.ceil(seconds / 60.0));
    long acad = academyId(job);
    Map<String, Object> summary = new LinkedHashMap<>();
    summary.put("lengthSec", seconds);
    summary.put("lectureMinutes", minutes);
    summary.put("estimatedCostWon", minutes * WON_PER_MINUTE);
    summary.put("note", "예상 원가 기준(분당 약 " + WON_PER_MINUTE + "원, (가) 칠판형). 실제 요금은 원장이 정한 요금제로 청구됩니다.");
    summary.put("quota", usage.lectureQuotaView(acad)); // 이번 달 한도·사용·남은 분(0이면 무제한)
    String token = job.getPlanHash();
    if (!confirming) {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("jobId", job.getJobId());
      out.put("status", job.getStatus());
      out.put("needsConfirm", true);
      out.put("confirm_token", token);
      out.put("summary", summary);
      out.put("message", "예상 " + minutes + "분(" + seconds + "초) · 인강 크레딧 " + minutes + "분. 동의하시면 같은 confirm_token으로 다시 승인하세요.");
      return out;
    }
    if (!token.equals(confirmToken)) {
      throw new IllegalStateException("콘티가 바뀌었습니다. confirm_token 없이 다시 호출해 새 요금을 확인한 뒤 승인해 주세요.");
    }
    String reservePeriod = usage.reserveLecture(acad, seconds); // 월 카운터 잠금 아래 한도 확인과 예약
    Map<String, Object> planMap = JSON.convertValue(plan, Map.class);
    planMap.put("lectureReservedSec", seconds);
    planMap.put("lectureReservedPeriod", reservePeriod);
    String planJson = JSON.writeValueAsString(planMap);
    job.replacePlan(planJson, CoordinatorService.sha256(planJson), now());
    job.moveTo(CoordJob.APPROVED, now());
    jobs.save(job);
    log(job, p.loginId(), CONTI, CoordJob.APPROVED, "승인 · " + minutes + "분(" + seconds + "초) · 렌더 대기");
    if (workerDispatch != null) workerDispatch.jobReady(job.getJobId(), KIND, CoordJob.APPROVED);
    Map<String, Object> out = view(job, false);
    out.put("summary", summary);
    out.put("message", "승인했습니다(상태 approved). F2R 작업자가 렌더해 완성 링크를 이메일·앱으로 보냅니다.");
    return out;
  }

  /** (렌더 작업자·관리자 전용) 승인된 인강을 가져간다(approved → running). */
  @Transactional
  public Map<String, Object> claim(AuthenticatedPrincipal p, String jobId, String worker, String session) {
    return claim(p, jobId, worker, session, null);
  }

  /**
   * grantId(MCP 연결)가 있으면 1회용 upload_session을 묶어 준다 — 이 렌더 세션만 완성 mp4를 F2R(/factory/files)에 올릴 수 있다.
   * Studio 링크는 학원 원장이 열 수 없으므로 완성본은 반드시 이 경로로 올린다(차원연산4 검수 2026-12-02).
   */
  @Transactional
  public Map<String, Object> claim(AuthenticatedPrincipal p, String jobId, String worker, String session, String grantId) {
    CoordJob job = requireWorkerJob(p, jobId, true);
    if (!CoordJob.APPROVED.equals(job.getStatus())) {
      throw new IllegalStateException("승인된(approved) 인강만 가져갈 수 있습니다(현재: " + job.getStatus() + ").");
    }
    job.moveTo(CoordJob.RUNNING, now());
    jobs.save(job);
    log(job, p.loginId(), CoordJob.APPROVED, CoordJob.RUNNING,
        "렌더 시작 · " + clip(worker == null ? "" : worker, 40) + (session == null ? "" : " · " + clip(session, 60)));
    Map<String, Object> out = view(job, true);
    if (grantId != null) {
      String token = UUID.randomUUID().toString();
      job.bindFactoryUpload(uploadClaimHash(grantId, token));
      out.put("upload_session", token);
    }
    out.put("message", "렌더를 시작했습니다. 콘티대로 만든 뒤 f2r_lecture_upload_begin(upload_session=이 값)으로 받은 티켓으로 완성 mp4를 올리고,"
        + " 그 응답의 URL(https://feel2real.co.kr/factory/files/…)을 f2r_lecture_finish의 downloads에 실제 길이(actualSeconds)와 함께 남기세요.");
    return out;
  }

  /** 완성 mp4 업로드 티켓 발급 전 확인: 렌더 중이고, 이 작업을 가져간 세션(grant + upload_session)인지. */
  @Transactional(readOnly = true)
  public String authorizeUpload(AuthenticatedPrincipal p, String jobId, String grantId, String token) {
    CoordJob job = requireWorkerJob(p, jobId, false);
    if (!CoordJob.RUNNING.equals(job.getStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "factory_job_not_running");
    }
    if (token == null || !token.matches("[a-f0-9-]{36}") || job.getFactoryUploadClaimHash() == null
        || !uploadClaimHash(grantId, token).equals(job.getFactoryUploadClaimHash())) {
      throw new AccessDeniedException("이 인강을 가져간 렌더 세션만 파일을 올릴 수 있습니다.");
    }
    return job.getFactoryUploadClaimHash();
  }

  private static String uploadClaimHash(String grantId, String token) {
    return CoordinatorService.sha256(grantId + "/" + token);
  }

  /** (렌더 작업자·관리자 전용) 렌더 진행률 보고. 상태는 바꾸지 않고 기록만 남긴다. */
  @Transactional
  public Map<String, Object> progress(AuthenticatedPrincipal p, String jobId, Integer percent, String note) {
    CoordJob job = requireWorkerJob(p, jobId, false);
    if (CoordJob.CANCELLED.equals(job.getStatus())) throw cancelledByOwner();
    if (!CoordJob.RUNNING.equals(job.getStatus())) {
      throw new IllegalStateException("렌더 중인 인강만 진행률을 남길 수 있습니다(현재: " + job.getStatus() + ").");
    }
    int pct = percent == null ? -1 : Math.max(0, Math.min(100, percent));
    log(job, p.loginId(), CoordJob.RUNNING, CoordJob.RUNNING,
        "진행 " + (pct < 0 ? "" : pct + "% ") + (note == null ? "" : clip(note, 200)));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("jobId", job.getJobId());
    out.put("status", job.getStatus());
    if (pct >= 0) out.put("percent", pct);
    return out;
  }

  /** (렌더 작업자·관리자 전용) 렌더 완료/실패(running → completed/failed). DONE은 downloads·actualSeconds 필요. */
  @Transactional
  public Map<String, Object> finish(AuthenticatedPrincipal p, String jobId, JsonNode a) {
    CoordJob job = requireWorkerJob(p, jobId, true);
    if (CoordJob.CANCELLED.equals(job.getStatus())) throw cancelledByOwner();
    if (!CoordJob.RUNNING.equals(job.getStatus())) {
      throw new IllegalStateException("렌더 중인 인강만 끝낼 수 있습니다(현재: " + job.getStatus() + ").");
    }
    boolean ok = !"FAILED".equalsIgnoreCase(text(a, "outcome"));
    String summary = clip(text(a, "summary"), 2000);
    if (summary.isEmpty()) throw new IllegalArgumentException("summary(무엇을 만들었는지 또는 실패 사유)가 필요합니다.");
    LocalDateTime now = now();
    if (!ok) {
      releaseReservationForJob(job, now); // 렌더 실패 → 예약 환원
      job.fail(summary, now);
      log(job, p.loginId(), CoordJob.RUNNING, CoordJob.FAILED, clip(summary, 400));
      return view(job, false);
    }
    List<Map<String, String>> downloads = CoordPcTaskService.downloads(a);
    boolean uploaded = false;
    for (var file : downloads) {
      var fileId = FactoryFiles.downloadFileId(file.get("url"));
      if (fileId.isPresent()) {
        factoryFiles.requireJobFile(job.getJobId(), fileId.get());
        uploaded = true;
      }
    }
    if (!uploaded) {
      throw new IllegalArgumentException("완성 인강은 f2r_lecture_upload_begin으로 올린 파일 링크(https://feel2real.co.kr/factory/files/…)가"
          + " downloads에 있어야 합니다. Studio 링크는 학원 원장이 열 수 없습니다.");
    }
    int actualSeconds = a.hasNonNull("actualSeconds") ? a.get("actualSeconds").asInt() : 0;
    if (actualSeconds < 1 || actualSeconds > 86400) {
      throw new IllegalArgumentException("actualSeconds(완성본 길이, 1~86400초)가 필요합니다.");
    }
    JsonNode plan = JSON.readTree(job.getPlanJson());
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("label", "인강");
    result.put("summary", summary);
    result.put("downloads", downloads);
    result.put("actualSeconds", actualSeconds);
    usage.recordLectureCompletion(academyId(job), job.getJobId(), actualSeconds);
    releaseReservationForJob(job, now); // 완료분은 confirmed로 기록됨 → 예약 환원
    if (mailer != null) {
      result.put("delivery", mailer.deliver(job.getUserId(), plan.path("deliverTo").asText(""),
          plan.path("title").asText(), summary, downloads, "인강"));
    }
    job.complete(JSON.writeValueAsString(result), now);
    log(job, p.loginId(), CoordJob.RUNNING, CoordJob.COMPLETED, clip(summary, 400) + " · " + actualSeconds + "초");
    return view(job, false);
  }

  /**
   * 인강 취소(소프트): 콘티·승인 상태, 또는 렌더 중인데 하루 넘게 아무 변화(진행률 보고 포함)가 없는 인강(원장 결정 2026-12-12).
   * 예약은 환원하고 청구도 남기지 않는다(잘못 남은 사용량은 무효 처리). 완료·한창 렌더 중인 인강은 취소하지 않는다.
   */
  @Transactional
  public Map<String, Object> cancel(AuthenticatedPrincipal p, String jobId) {
    CoordJob job = requireOwnJob(p, jobId, true);
    boolean stalled = CoordJob.RUNNING.equals(job.getStatus())
        && CoordFactoryService.stalled(job, events.findAllByJobIdOrderByAtAscEventIdAsc(job.getJobId()), LocalDateTime.now(clock));
    if (!CONTI.equals(job.getStatus()) && !CoordJob.APPROVED.equals(job.getStatus()) && !stalled) {
      throw new IllegalStateException("콘티·승인 상태이거나 하루 넘게 멈춘 렌더 중 인강만 취소할 수 있습니다(현재: " + job.getStatus() + ").");
    }
    String from = job.getStatus();
    LocalDateTime now = now();
    releaseReservationForJob(job, now); // 승인·렌더 중이었으면 예약 환원(콘티 상태면 예약 없음 → 무동작)
    usage.voidLectureUsage(job.getJobId()); // 취소 = 청구 없음: 잘못 남은 사용량이 있으면 무효(보통 없음 → 무동작)
    job.moveTo(CoordJob.CANCELLED, now);
    jobs.save(job);
    log(job, p.loginId(), from, CoordJob.CANCELLED, stalled ? "멈춘 인강 취소(예약 환원·청구 없음)" : "인강 취소");
    return view(job, false);
  }

  /**
   * (렌더 작업자·관리자 전용 f2r_lecture_usage_record) 완료 사용량 기록. 원장이 취소한 인강이면 기록하지 않는다 —
   * 늦게 끝난 작업자가 취소된 인강을 청구하지 못하게. coord_jobs에 없는 작업 ID(외부 파이프라인)는 그대로 기록한다.
   */
  @Transactional
  public void recordWorkerUsage(String jobId, long academyId, int actualSeconds) {
    findLectureJob(jobId, true).ifPresent(job -> {
      if (CoordJob.CANCELLED.equals(job.getStatus())) throw cancelledByOwner();
    });
    usage.recordLectureCompletion(academyId, jobId, actualSeconds);
  }

  // --- 내부 ---

  private static IllegalStateException cancelledByOwner() {
    return new IllegalStateException("원장이 취소한 인강입니다. 렌더를 멈추세요(상태·사용량은 기록하지 않습니다).");
  }

  /** job의 plan_json에 걸린 인강 예약을 환원하고(있으면) 예약 표시를 지운 plan으로 교체한다. */
  private void releaseReservationForJob(CoordJob job, LocalDateTime now) {
    Map<String, Object> plan = JSON.convertValue(JSON.readTree(job.getPlanJson()), Map.class);
    if (releaseReservation(academyId(job), plan)) {
      String planJson = JSON.writeValueAsString(plan);
      job.replacePlan(planJson, CoordinatorService.sha256(planJson), now);
    }
  }

  /** plan Map에 걸린 예약을 환원하고 표시를 지운다. 환원했으면 true(plan이 바뀜). */
  private boolean releaseReservation(long academyId, Map<String, Object> plan) {
    Object secObj = plan.get("lectureReservedSec");
    if (!(secObj instanceof Number sec)) return false;
    Object periodObj = plan.get("lectureReservedPeriod");
    usage.releaseLectureReservation(academyId, periodObj == null ? null : periodObj.toString(), sec.intValue());
    plan.remove("lectureReservedSec");
    plan.remove("lectureReservedPeriod");
    return true;
  }

  /** 관리자 또는 학원 원장이 자기 인강 작업을 다룰 때. 학원 원장은 자기 학원(academyId) 작업만. */
  private CoordJob requireOwnJob(AuthenticatedPrincipal p, String jobId, boolean forUpdate) {
    if (!CoordinatorMcpPolicy.allowsOnboarding(p)) {
      throw new AccessDeniedException("관리자 또는 학원 원장만 쓸 수 있습니다.");
    }
    CoordJob job = findLectureJob(jobId, forUpdate)
        .orElseThrow(() -> new AccessDeniedException("인강 작업을 찾을 수 없습니다."));
    if (!job.getUserId().equals(p.userId()) && academyId(job) != usage.account(p).academyId()) {
      throw new AccessDeniedException("본인 작업만 다룰 수 있습니다.");
    }
    return job;
  }

  /** 렌더 작업자(F2R 관리자) 전용. 승인·렌더·완료는 작업자가 처리한다. */
  private CoordJob requireWorkerJob(AuthenticatedPrincipal p, String jobId, boolean forUpdate) {
    CoordinatorService.requireAdmin(p);
    return findLectureJob(jobId, forUpdate)
        .orElseThrow(() -> new IllegalArgumentException("인강 작업을 찾을 수 없습니다."));
  }

  private Optional<CoordJob> findLectureJob(String jobId, boolean forUpdate) {
    String id = jobId == null ? "" : jobId;
    if (forUpdate) return jobs.findLockedByJobIdAndKind(id, KIND);
    return jobs.findById(id).filter(j -> KIND.equals(j.getKind()));
  }

  private CoordJob requireEditableJob(AuthenticatedPrincipal p, String jobId) {
    CoordJob job = requireOwnJob(p, jobId, true);
    if (!CONTI.equals(job.getStatus()) && !CoordJob.APPROVED.equals(job.getStatus())) {
      throw new IllegalStateException("콘티를 고칠 수 있는 상태가 아닙니다(현재: " + job.getStatus()
          + "). 렌더 중·완료·취소된 인강은 고칠 수 없습니다.");
    }
    return job;
  }

  private static long academyId(CoordJob job) {
    return JSON.readTree(job.getPlanJson()).path("academyId").asLong(CodiProductionUsage.F2R_ACADEMY);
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
    if (CoordJob.APPROVED.equals(job.getStatus()) && workerDispatch != null) {
      if (events.existsByJobIdAndActor(job.getJobId(), CodiWorkerDispatch.ACTOR)) out.put("progress", CodiWorkerDispatch.STARTED_LABEL);
      workerDispatch.disconnectedNotice().ifPresent(notice -> out.put("autoStart", notice));
    }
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
