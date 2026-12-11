package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * 클라우드 작업자 바로 깨우기(원장 결정 2026-12-11). 원장이 코디에게 문제제작·인강을 맡기면 대기열에 올리는 것은 그대로 두고,
 * 서버가 원장의 비공개 작업자 저장소에 GitHub {@code repository_dispatch}(event {@value #EVENT})를 보내 Claude 작업 세션을 바로 시작한다.
 * 세션은 원장 본인의 Claude 요금제(CLAUDE_CODE_OAUTH_TOKEN)로 돈다 — F2R API 키를 쓰지 않는다.
 *
 * <ul>
 *   <li>설정은 서버 환경변수만: {@code F2R_WORKER_REPO}(owner/name), {@code F2R_WORKER_DISPATCH_TOKEN}(fine-grained PAT).
 *       둘 중 하나라도 없으면 아무것도 하지 않는다(지금 동작 그대로).</li>
 *   <li>보내는 내용은 작업 id와 종류뿐 — 시험 내용·이름은 보내지 않는다.</li>
 *   <li>작업마다 호출은 한 번에 하나만(진행 중이면 건너뜀). 성공하면 작업 기록(actor {@value #ACTOR})을 남겨 「제작 시작됨」으로 보인다.
 *       작업자가 이미 돌고 있으면 GitHub concurrency group이 다음 실행을 하나로 모으고, 그 실행이 남은 작업을 모두 가져간다.</li>
 *   <li>호출이 실패해도 작업은 대기열에 그대로 있고 사용자는 막히지 않는다. 5분마다 성공 기록이 없는 작업을 다시 부른다.</li>
 * </ul>
 */
@Service
public class CodiWorkerDispatch {
  static final String EVENT = "f2r-work";
  static final String ACTOR = "DISPATCH";
  static final String STARTED_LABEL = "제작 시작됨";
  private static final Logger LOG = LoggerFactory.getLogger(CodiWorkerDispatch.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final java.util.regex.Pattern REPO = java.util.regex.Pattern.compile("[A-Za-z0-9_.-]{1,100}/[A-Za-z0-9_.-]{1,100}");

  /** GitHub 호출. 테스트에서 바꿔 끼운다. 돌려주는 값은 HTTP 상태(연결 실패는 예외). */
  interface Sender {
    int send(String repo, String token, String body) throws Exception;
  }

  private final String repo;
  private final String token;
  private final CoordJobRepository jobs;
  private final CoordJobEventRepository events;
  private final Sender sender;
  private final Executor executor;
  private final Clock clock;
  private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

  @Autowired
  public CodiWorkerDispatch(@Value("${F2R_WORKER_REPO:}") String repo,
      @Value("${F2R_WORKER_DISPATCH_TOKEN:}") String token,
      CoordJobRepository jobs, CoordJobEventRepository events) {
    this(repo, token, jobs, events, new GitHubSender(), Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "f2r-worker-dispatch");
      t.setDaemon(true);
      return t;
    }), Clock.system(KstTime.ZONE));
  }

  CodiWorkerDispatch(String repo, String token, CoordJobRepository jobs, CoordJobEventRepository events,
      Sender sender, Executor executor, Clock clock) {
    this.repo = repo == null ? "" : repo.strip();
    this.token = token == null ? "" : token.strip();
    this.jobs = jobs;
    this.events = events;
    this.sender = sender;
    this.executor = executor;
    this.clock = clock;
  }

  /** 두 환경변수가 모두 있고 저장소 이름이 owner/name 형식인가. */
  public boolean configured() {
    return !token.isEmpty() && REPO.matcher(repo).matches();
  }

  /**
   * 작업이 클라우드 작업자가 가져갈 수 있는 상태가 됐다(제작: 대기 · 인강: 승인). 트랜잭션 안이면 커밋 뒤에 보내고, 보내기는 별도 스레드라
   * 요청한 사람을 기다리게 하지 않는다. 설정이 없으면 아무것도 하지 않는다.
   */
  public void jobReady(String jobId, String kind, String status) {
    if (!configured() || jobId == null) return;
    Runnable send = () -> executor.execute(() -> dispatch(jobId, kind, status));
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

  /** 성공 기록이 없는 대기 작업을 다시 부른다(호출 실패·서버 재시작 대비). */
  @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT2M")
  public void retryPending() {
    if (!configured()) return;
    for (CoordJob job : jobs.findUndispatchedCloudJobs(LocalDateTime.now(clock))) {
      dispatch(job.getJobId(), job.getKind(), job.getStatus());
    }
  }

  /** 한 작업 호출. 이미 진행 중이거나 성공 기록이 있으면 건너뛴다. 성공 여부를 돌려준다. */
  boolean dispatch(String jobId, String kind, String status) {
    if (!inFlight.add(jobId)) return false;
    boolean ok = false;
    int code = 0;
    try {
      if (events.existsByJobIdAndActor(jobId, ACTOR)) return false;
      code = sender.send(repo, token, body(jobId, kind));
      ok = code >= 200 && code < 300;
      if (ok) {
        events.save(new CoordJobEvent(jobId, LocalDateTime.now(clock), ACTOR, null, status, status,
            STARTED_LABEL + " · 클라우드 작업 세션을 불렀습니다"));
      }
    } catch (Exception e) {
      ok = false;
    } finally {
      inFlight.remove(jobId);
    }
    LOG.info(metric(kind, ok, code));
    return ok;
  }

  static String metric(String kind, boolean ok, int status) {
    return "codi-metric worker_dispatch kind=" + kind + " ok=" + ok + " status=" + status;
  }

  /** 작업 id와 종류만 보낸다. */
  static String body(String jobId, String kind) {
    return JSON.writeValueAsString(Map.of("event_type", EVENT, "client_payload", Map.of("jobId", jobId, "kind", kind)));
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
