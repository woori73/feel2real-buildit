package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiWorkerConnection;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpWorkerJobTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 클라우드 작업자 바로 깨우기(원장 결정 2026-12-11). 원장이 코디에게 문제제작·인강을 맡기면 대기열에 올리는 것은 그대로 두고,
 * 서버가 원장의 비공개 작업자 저장소에 GitHub {@code repository_dispatch}(event {@value #EVENT})를 보내 Claude 작업 세션을 바로 시작한다.
 * 세션은 원장 본인의 Claude 요금제(원장이 작업자 저장소 secret CLAUDE_CODE_OAUTH_TOKEN에 직접 넣은 토큰)로 돈다 — F2R API 키를 쓰지 않고,
 * F2R은 그 Claude 토큰을 받거나 보관·전달하지 않는다. F2R이 쓰는 것은 GitHub 호출 토큰 하나뿐이다.
 *
 * <ul>
 *   <li>설정은 「자동 제작 연결」({@link CodiWorkerConnection}) 한 곳. 연결이 없거나 끊겼으면 호출하지 않는다(작업은 대기열에 그대로).</li>
 *   <li>호출마다 그 작업 하나에만 쓰는 짧은 작업 열쇠({@link McpWorkerJobTokens}, 약 3시간)를 만들어 보낸다.
 *       보내는 내용은 작업 id·종류·작업 열쇠뿐 — 시험 내용·이름은 보내지 않는다.</li>
 *   <li>작업마다 호출은 한 번에 하나만. 성공하면 작업 기록(actor {@value #ACTOR})을 남겨 「제작 시작됨」으로 보인다.</li>
 *   <li>GitHub가 토큰 만료·권한 부족·저장소 없음(401/403/404)으로 거절하면 연결을 「끊김」으로 바꾼다. 작업은 대기열에 그대로다.
 *       다시 연결하거나 시험 실행이 성공하면 남은 대기 작업을 다시 부른다. 일시 오류는 5분마다 다시 부른다.</li>
 * </ul>
 */
@Service
public class CodiWorkerDispatch {
  static final String EVENT = "f2r-work";
  static final String ACTOR = "DISPATCH";
  static final String STARTED_LABEL = "제작 시작됨";
  static final String TEST_PREFIX = "TEST-";
  private static final Logger LOG = LoggerFactory.getLogger(CodiWorkerDispatch.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();

  /** GitHub 호출. 테스트에서 바꿔 끼운다. 돌려주는 값은 HTTP 상태(연결 실패는 예외). */
  interface Sender {
    int send(String repo, String token, String body) throws Exception;
  }

  private final CodiWorkerConnection connection;
  private final McpWorkerJobTokens tokens;
  private final CoordJobRepository jobs;
  private final CoordJobEventRepository events;
  private final Sender sender;
  private final Executor executor;
  private final Clock clock;
  private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

  @Autowired
  public CodiWorkerDispatch(CodiWorkerConnection connection, McpWorkerJobTokens tokens,
      CoordJobRepository jobs, CoordJobEventRepository events) {
    this(connection, tokens, jobs, events, new GitHubSender(), Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "f2r-worker-dispatch");
      t.setDaemon(true);
      return t;
    }), Clock.system(KstTime.ZONE));
  }

  CodiWorkerDispatch(CodiWorkerConnection connection, McpWorkerJobTokens tokens, CoordJobRepository jobs,
      CoordJobEventRepository events, Sender sender, Executor executor, Clock clock) {
    this.connection = connection;
    this.tokens = tokens;
    this.jobs = jobs;
    this.events = events;
    this.sender = sender;
    this.executor = executor;
    this.clock = clock;
  }

  /** 「자동 제작 연결」이 연결됨 상태인가. */
  public boolean configured() {
    return connection.access().isPresent();
  }

  /** 끊긴 연결이 있으면 코디가 그 작업 답에 붙이는 한 줄. 처음부터 설정 전이면 비어 있다. */
  public Optional<String> disconnectedNotice() {
    return connection.brokenReason().map(reason -> "자동 시작이 끊겨 있습니다(" + reason + "). 작업은 대기열에 그대로 있고, "
        + "/mcp/connections 「자동 제작 연결」에서 「다시 연결」하면 남은 작업을 바로 시작합니다.");
  }

  /**
   * 작업이 클라우드 작업자가 가져갈 수 있는 상태가 됐다(제작: 대기 · 인강: 승인). 트랜잭션 안이면 커밋 뒤에 보내고, 보내기는 별도 스레드라
   * 요청한 사람을 기다리게 하지 않는다. 연결이 없으면 아무것도 하지 않는다.
   */
  public void jobReady(String jobId, String kind, String status) {
    if (jobId == null || !configured()) return;
    Runnable send = () -> executor.execute(() -> dispatch(jobId, kind, status, false));
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          send.run();
        }
      });
    } else {
      send.run();
    }
  }

  /** 성공 기록이 없는 대기 작업을 다시 부른다(일시 오류·서버 재시작 대비). */
  @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT2M")
  public void retryPending() {
    if (!configured()) return;
    for (CoordJob job : jobs.findUndispatchedCloudJobs(LocalDateTime.now(clock))) {
      dispatch(job.getJobId(), job.getKind(), job.getStatus(), false);
    }
  }

  /** 다시 연결·시험 성공: 아직 대기 중인 작업을 (예전 호출 기록과 상관없이) 다시 부른다. */
  @EventListener
  public void onReconnected(CodiWorkerConnection.Reconnected event) {
    executor.execute(this::redispatchOpen);
  }

  void redispatchOpen() {
    if (!configured()) return;
    for (CoordJob job : jobs.findOpenCloudJobs(LocalDateTime.now(clock))) {
      dispatch(job.getJobId(), job.getKind(), job.getStatus(), true);
    }
  }

  /** 한 작업 호출. 이미 진행 중이거나(force가 아니면) 성공 기록이 있으면 건너뛴다. 성공 여부를 돌려준다. */
  boolean dispatch(String jobId, String kind, String status, boolean force) {
    if (!inFlight.add(jobId)) return false;
    boolean ok = false;
    int code = 0;
    try {
      if (!force && events.existsByJobIdAndActor(jobId, ACTOR)) return false;
      var access = connection.access();
      if (access.isEmpty()) return false;
      var job = jobs.findById(jobId);
      if (job.isEmpty()) return false;
      String token = tokens.mint(access.get().ownerUserId(), jobId, kind, academy(job.get().getPlanJson()));
      code = send(access.get(), jobId, kind, token);
      ok = code >= 200 && code < 300;
      if (ok) {
        events.save(new CoordJobEvent(jobId, LocalDateTime.now(clock), ACTOR, null, status, status,
            STARTED_LABEL + " · 클라우드 작업 세션을 불렀습니다"));
      } else {
        tokens.discard(token);
      }
    } finally {
      inFlight.remove(jobId);
    }
    LOG.info(metric(kind, ok, code));
    return ok;
  }

  /**
   * 「시험 실행」: 실제 작업이 아닌 시험 작업(kind TEST)을 보낸다. 작업 세션이 F2R·Wiki 연결을 확인하고 결과를 알려 오면
   * {@link #report}가 연결 상태를 바꾼다.
   */
  public Map<String, Object> dispatchTest(AuthenticatedPrincipal p) {
    connection.status(p); // 관리자 확인
    var access = connection.accessFor(p.userId());
    if (access.isEmpty())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "먼저 GitHub 토큰을 붙여 넣고 저장해 주세요.");
    String jobId = TEST_PREFIX + UUID.randomUUID();
    String token = tokens.mint(p.userId(), jobId, McpWorkerJobTokens.TEST_KIND, 0);
    int code = send(access.get(), jobId, McpWorkerJobTokens.TEST_KIND, token);
    boolean ok = code >= 200 && code < 300;
    LOG.info(metric(McpWorkerJobTokens.TEST_KIND, ok, code));
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("sent", ok);
    if (ok) {
      connection.markTestSent(p.userId());
      out.put("message", "시험 작업을 보냈습니다. 1~3분 뒤 이 화면을 새로 고치면 결과가 보입니다.");
    } else {
      tokens.discard(token);
      String reason = CodiWorkerConnection.reasonFor(code); // 끊김 표시는 send()가 이미 남겼다
      out.put("message", "시험 작업을 보내지 못했습니다 — " + (reason == null ? CodiWorkerConnection.REASON_GITHUB_UNREACHABLE : reason));
    }
    out.put("status", connection.status(p));
    return out;
  }

  /**
   * 작업 세션의 마지막 알림(작업 열쇠로 인증). outcome은 Claude 단계의 결과(success/failure/cancelled), 또는 작업자 저장소에
   * Claude 토큰 secret이 비어 있으면 {@value CodiWorkerConnection#OUTCOME_CLAUDE_TOKEN_MISSING}.
   * 시험 작업: 성공 → 연결됨 + 남은 작업 다시 부르기, 실패 → 끊김(GitHub의 Claude 토큰 없음/만료를 그대로 알림). 실제 작업: Claude 단계가
   * 실패했는데 작업이 아직 아무도 가져가지 않은 상태면 세션이 시작되지 못한 것으로 보고 끊김. 어느 경우든 그 작업 열쇠는 폐기한다.
   */
  public void report(String authorization, String outcome) {
    var grant = tokens.verify(authorization);
    tokens.revoke(grant.grantKey());
    long owner = grant.owner().userId();
    boolean success = "success".equals(outcome);
    boolean missing = CodiWorkerConnection.OUTCOME_CLAUDE_TOKEN_MISSING.equals(outcome);
    String claudeReason = missing ? CodiWorkerConnection.REASON_CLAUDE_MISSING : CodiWorkerConnection.REASON_CLAUDE;
    if (McpWorkerJobTokens.TEST_KIND.equals(grant.kind())) {
      if (success) connection.testPassed(owner);
      else connection.markDisconnected(owner, claudeReason);
    } else if ("failure".equals(outcome) || missing) {
      var job = jobs.findById(grant.jobId());
      if (job.isPresent() && Set.of(CoordJob.QUEUED, CoordJob.APPROVED).contains(job.get().getStatus())) {
        connection.markDisconnected(owner, claudeReason);
      }
    }
    LOG.info("codi-metric worker_report kind={} outcome={}", grant.kind(),
        success ? "success" : missing ? CodiWorkerConnection.OUTCOME_CLAUDE_TOKEN_MISSING : "failure");
  }

  private int send(CodiWorkerConnection.Access access, String jobId, String kind, String token) {
    int code;
    try {
      code = sender.send(access.repo(), access.githubToken(), body(jobId, kind, token));
    } catch (Exception e) {
      return 0;
    }
    String reason = CodiWorkerConnection.reasonFor(code);
    if (reason != null) connection.markDisconnected(access.ownerUserId(), reason);
    return code;
  }

  static long academy(String planJson) {
    return planJson == null ? 0 : JSON.readTree(planJson).path("academyId").asLong(0);
  }

  static String metric(String kind, boolean ok, int status) {
    return "codi-metric worker_dispatch kind=" + kind + " ok=" + ok + " status=" + status;
  }

  /** 작업 id·종류·작업 열쇠만 보낸다. 작업 열쇠는 워크플로가 쓰기 전에 가린다(::add-mask::). */
  static String body(String jobId, String kind, String token) {
    return JSON.writeValueAsString(Map.of("event_type", EVENT,
        "client_payload", Map.of("jobId", jobId, "kind", kind, "token", token)));
  }

  /** 화면 표시용: 이 작업에 작업자 호출 기록이 있는가. */
  static boolean started(java.util.List<CoordJobEvent> history) {
    return history.stream().anyMatch(e -> ACTOR.equals(e.getActor()));
  }

  static final class GitHubSender implements Sender {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Override
    public int send(String repo, String token, String body) throws Exception {
      var request = HttpRequest.newBuilder(URI.create("https://api.github.com/repos/" + repo + "/dispatches"))
          .timeout(Duration.ofSeconds(10))
          .header("Accept", "application/vnd.github+json")
          .header("Authorization", "Bearer " + token)
          .header("X-GitHub-Api-Version", "2022-11-28")
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(body))
          .build();
      return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
  }
}
