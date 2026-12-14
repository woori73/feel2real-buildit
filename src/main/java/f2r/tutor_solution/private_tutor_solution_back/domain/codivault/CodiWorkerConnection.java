package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 「자동 제작 연결」(원장 결정 2026-12-11). 원장이 /mcp/connections 화면에 <b>GitHub 호출 토큰 하나</b>만 붙여 넣는다
 * (작업자 저장소 하나만 · fine-grained · Contents 읽기/쓰기. repository_dispatch와 금고 백업에 쓴다).
 *
 * <ul>
 *   <li><b>F2R은 Claude 구독 토큰({@value #CLAUDE_SECRET})을 받지도, 보관·백업·전달하지도 않는다</b>(원장 결정 2026-12-11, 정책 준수).
 *       원장이 자기 컴퓨터에서 {@code claude setup-token}을 실행해 GitHub 작업자 저장소 secret에 직접 넣는다.
 *       API로 Claude 토큰이 들어오면 저장하지 않고 거절한다({@link #save(AuthenticatedPrincipal, Map)}).</li>
 *   <li>GitHub 토큰은 코디 금고 키({@link CodiVaultCipher}, AES-256-GCM)로 봉인해 저장하고, 화면에는 「연결됨」/「끊김」과 이유 한 줄만 보인다.</li>
 *   <li>작업 호출(repository_dispatch)에 쓰는 GitHub 토큰도 여기서 꺼낸다. 환경변수 {@code F2R_WORKER_DISPATCH_TOKEN}이 있으면 그 값이 이긴다.
 *       저장소는 {@code codi.worker.repo}(기본 woori73/f2r-worker, 환경변수 {@code F2R_WORKER_REPO}가 이김).</li>
 *   <li>토큰이 만료·무효로 밝혀지면 「끊김」과 이유를 남긴다. 다시 연결하거나 시험 실행이 성공하면 {@link Reconnected}를 알려
 *       대기 중인 작업을 다시 부르게 한다.</li>
 *   <li>토큰 값은 어디에도 기록하지 않는다(로그·예외 메시지 포함).</li>
 * </ul>
 */
@Service
public class CodiWorkerConnection {
  public static final String CLAUDE_SECRET = "CLAUDE_CODE_OAUTH_TOKEN";
  static final String CONNECTED = "CONNECTED";
  static final String DISCONNECTED = "DISCONNECTED";
  public static final String REASON_GITHUB_AUTH = "GitHub 토큰이 만료되었거나 맞지 않음";
  public static final String REASON_GITHUB_PERMISSION = "GitHub 토큰 권한이 부족함(작업자 저장소 Contents 읽기/쓰기 필요)";
  public static final String REASON_REPO_NOT_FOUND = "작업자 저장소를 찾지 못함(토큰이 이 저장소를 볼 수 있는지 확인)";
  public static final String REASON_GITHUB_UNREACHABLE = "GitHub에 연결하지 못함 — 잠시 뒤 다시 연결";
  /** 작업 세션의 Claude 단계가 실패했다 — 대부분 GitHub에 넣은 Claude 토큰이 만료되었거나 잘못된 경우다. */
  public static final String REASON_CLAUDE = "작업 세션이 Claude에 로그인하지 못함 — GitHub 작업자 저장소의 Claude 토큰("
      + CLAUDE_SECRET + ")이 만료되었거나 맞지 않을 수 있습니다. 내 컴퓨터에서 claude setup-token을 다시 실행해 GitHub에 직접 새로 넣어 주세요";
  /** 작업자 저장소에 Claude 토큰 secret이 비어 있다(워크플로가 outcome {@value #OUTCOME_CLAUDE_TOKEN_MISSING}로 알림). */
  public static final String REASON_CLAUDE_MISSING = "GitHub 작업자 저장소에 Claude 토큰(" + CLAUDE_SECRET
      + ")이 없음 — 내 컴퓨터에서 claude setup-token을 실행해 GitHub → Settings → Secrets → Actions에 직접 넣어 주세요";
  public static final String OUTCOME_CLAUDE_TOKEN_MISSING = "claude_token_missing";
  /** 화면에 늘 보이는 한 줄. */
  public static final String CLAUDE_NOTE = "Claude 토큰은 GitHub에서 직접 관리합니다";
  /** 요청에 Claude 토큰이 섞여 오면 저장하지 않고 이 이유로 거절한다. */
  static final String CLAUDE_REJECTED = "Claude 토큰은 F2R에 넣지 않습니다. GitHub 작업자 저장소 → Settings → Secrets → Actions → "
      + CLAUDE_SECRET + "에 직접 넣어 주세요.";
  /** Claude 토큰으로 보이는 요청 필드 이름(소문자·밑줄 없이 비교). */
  private static final List<String> CLAUDE_FIELDS = List.of("claudetoken", "claudecodeoauthtoken", "oauthtoken");
  static final String REASON_NOT_SET = "아직 연결하지 않음";
  private static final Logger LOG = LoggerFactory.getLogger(CodiWorkerConnection.class);
  private static final Pattern REPO = Pattern.compile("[A-Za-z0-9_.-]{1,100}/[A-Za-z0-9_.-]{1,100}");
  private static final Pattern TOKEN = Pattern.compile("[\\x21-\\x7E]{20,500}");
  private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  /** 다시 연결·시험 성공 알림. 작업 호출기가 받아 남은 대기 작업을 다시 부른다. */
  public record Reconnected(long ownerUserId) {}

  /** 작업 호출에 필요한 값: 저장소, GitHub 토큰, 연결 주인(작업 열쇠의 계정). */
  public record Access(String repo, String githubToken, long ownerUserId) {}

  /**
   * 화면 상태 한 줄. 토큰 값은 담지 않는다. {@code claudeNote}는 늘 {@value #CLAUDE_NOTE}, {@code legacyNote}는 예전에 F2R이
   * GitHub에 넣었던 Claude 토큰 정리 결과 한 줄(없으면 null, {@link CodiWorkerLegacySecretCleanup}).
   */
  public record Status(boolean connected, String label, String reason, String repo, String testSentAt, String testPassedAt,
      String claudeNote, String legacyNote) {}

  /** GitHub REST 호출. 테스트에서 바꿔 끼운다. 연결 실패는 예외. */
  public interface GitHub {
    record Reply(int status, String body) {}

    Reply call(String method, String path, String token, String body) throws Exception;
  }

  private final JdbcTemplate db;
  private final CodiVaultCipher cipher;
  private final GitHub github;
  private final ApplicationEventPublisher publisher;
  private final String repo;
  private final String envDispatchToken;
  private final Clock clock;

  @Autowired
  public CodiWorkerConnection(JdbcTemplate db, CodiVaultCipher cipher, ApplicationEventPublisher publisher,
      @Value("${codi.worker.repo:${F2R_WORKER_REPO:woori73/f2r-worker}}") String repo,
      @Value("${F2R_WORKER_DISPATCH_TOKEN:}") String envDispatchToken) {
    this(db, cipher, new HttpGitHub(), publisher, repo, envDispatchToken, Clock.system(KstTime.ZONE));
  }

  CodiWorkerConnection(JdbcTemplate db, CodiVaultCipher cipher, GitHub github, ApplicationEventPublisher publisher,
      String repo, String envDispatchToken, Clock clock) {
    this.db = db;
    this.cipher = cipher;
    this.github = github;
    this.publisher = publisher;
    this.repo = repo == null ? "" : repo.strip();
    this.envDispatchToken = envDispatchToken == null ? "" : envDispatchToken.strip();
    this.clock = clock;
  }

  public String repo() {
    return repo;
  }

  /**
   * API 요청 본문 그대로 받는다. Claude 토큰으로 보이는 필드가 값과 함께 오면 <b>아무것도 저장하지 않고</b> 400으로 거절한다
   * (F2R은 Claude 구독 토큰을 받지 않는다). 그 밖에는 {@code githubToken}만 읽는다.
   */
  public Status save(AuthenticatedPrincipal p, Map<String, ?> body) {
    requireAdmin(p);
    if (body != null) {
      for (var e : body.entrySet()) {
        String field = e.getKey() == null ? "" : e.getKey().replace("_", "").replace("-", "").toLowerCase(java.util.Locale.ROOT);
        Object value = e.getValue();
        if (CLAUDE_FIELDS.contains(field) && value != null && !value.toString().isBlank())
          throw new ResponseStatusException(HttpStatus.BAD_REQUEST, CLAUDE_REJECTED);
      }
    }
    Object github = body == null ? null : body.get("githubToken");
    return save(p, github == null ? null : github.toString());
  }

  /**
   * GitHub 호출 토큰 저장(관리자만). 저장 뒤 바로 작업자 저장소를 볼 수 있는지 확인하고 결과를 「연결됨」/「끊김」으로 남긴다.
   * 처음 연결이 아니면 빈 칸은 저장된 값을 그대로 쓴다(다시 확인만 한다).
   */
  public Status save(AuthenticatedPrincipal p, String githubToken) {
    requireAdmin(p);
    String gh = clean(githubToken);
    Map<String, Object> row = row(p.userId());
    if (row == null && gh == null)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "GitHub 토큰을 붙여 넣어 주세요.");
    if (gh != null && !TOKEN.matcher(gh).matches())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "토큰 모양이 아닙니다. 공백 없이 그대로 붙여 넣어 주세요.");
    long uid = p.userId();
    String ghSealed = gh != null ? cipher.seal(bytes(gh), aad(uid, "github")) : (String) row.get("github_token_sealed");
    Timestamp now = Timestamp.valueOf(now());
    db.update("INSERT INTO codi_worker_connections(user_id,github_token_sealed,status,status_reason,updated_at)"
            + " VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE github_token_sealed=VALUES(github_token_sealed),"
            + " status=VALUES(status), status_reason=VALUES(status_reason), updated_at=VALUES(updated_at)",
        uid, ghSealed, DISCONNECTED, "연결 확인 중", now);
    String reason = checkRepo(effectiveToken(open(ghSealed, uid, "github")));
    boolean wasConnected = row != null && CONNECTED.equals(row.get("status"));
    if (reason == null) {
      db.update("UPDATE codi_worker_connections SET status=?, status_reason=NULL, updated_at=? WHERE user_id=?",
          CONNECTED, now, uid);
      if (!wasConnected) publisher.publishEvent(new Reconnected(uid));
    } else {
      markDisconnected(uid, reason);
    }
    LOG.info("codi-metric worker_connection_save ok={}", reason == null);
    return status(p);
  }

  /** 화면·코디용 상태. 값은 돌려주지 않는다. */
  public Status status(AuthenticatedPrincipal p) {
    requireAdmin(p);
    Map<String, Object> row = row(p.userId());
    String legacy = legacyNote();
    if (row == null) return new Status(false, "끊김", REASON_NOT_SET, repo, null, null, CLAUDE_NOTE, legacy);
    boolean connected = CONNECTED.equals(row.get("status"));
    return new Status(connected, connected ? "연결됨" : "끊김", connected ? null : (String) row.get("status_reason"), repo,
        minute(row.get("test_sent_at")), minute(row.get("test_passed_at")), CLAUDE_NOTE, legacy);
  }

  /** 예전 Claude 토큰 정리 결과 한 줄. 표가 없거나(테스트·이전 스키마) 정리할 것이 없으면 null. */
  String legacyNote() {
    try {
      var rows = db.queryForList("SELECT note FROM " + CodiWorkerLegacySecretCleanup.TABLE + " WHERE id=1");
      return rows.isEmpty() ? null : (String) rows.getFirst().get("note");
    } catch (DataAccessException e) {
      return null;
    }
  }

  /** 예전 정리용: 저장된 GitHub 토큰(연결 상태와 상관없이 가장 최근 것, 환경변수가 이김). 없거나 열 수 없으면 비어 있다. */
  Optional<String> anyGithubToken() {
    if (!envDispatchToken.isEmpty()) return Optional.of(envDispatchToken);
    var rows = db.queryForList("SELECT user_id,github_token_sealed FROM codi_worker_connections ORDER BY updated_at DESC LIMIT 1");
    if (rows.isEmpty()) return Optional.empty();
    try {
      long uid = ((Number) rows.getFirst().get("user_id")).longValue();
      return Optional.of(open((String) rows.getFirst().get("github_token_sealed"), uid, "github"));
    } catch (RuntimeException e) {
      return Optional.empty();
    }
  }

  /** 작업 호출에 쓸 값. 연결된 원장이 없거나 저장소 이름이 이상하면 비어 있다(→ 호출하지 않음, 지금 동작 그대로). */
  public Optional<Access> access() {
    if (!REPO.matcher(repo).matches()) return Optional.empty();
    var rows = db.queryForList("SELECT user_id,github_token_sealed FROM codi_worker_connections WHERE status=?"
        + " ORDER BY updated_at DESC LIMIT 1", CONNECTED);
    if (rows.isEmpty()) return Optional.empty();
    long uid = ((Number) rows.getFirst().get("user_id")).longValue();
    try {
      String token = effectiveToken(open((String) rows.getFirst().get("github_token_sealed"), uid, "github"));
      return Optional.of(new Access(repo, token, uid));
    } catch (RuntimeException e) {
      // 금고 키가 없거나 바뀌었다 — 값은 기록하지 않는다.
      return Optional.empty();
    }
  }

  /** 「시험 실행」용: 이 원장이 저장한 값(연결 상태와 상관없이). */
  public Optional<Access> accessFor(long uid) {
    if (!REPO.matcher(repo).matches()) return Optional.empty();
    Map<String, Object> row = row(uid);
    if (row == null) return Optional.empty();
    try {
      return Optional.of(new Access(repo, effectiveToken(open((String) row.get("github_token_sealed"), uid, "github")), uid));
    } catch (RuntimeException e) {
      return Optional.empty();
    }
  }

  /** 연결된 원장은 없는데 끊긴 연결이 있으면 그 이유(코디가 한 줄로 알린다). 처음부터 설정 전이면 비어 있다. */
  public Optional<String> brokenReason() {
    var rows = db.queryForList("SELECT status,status_reason FROM codi_worker_connections ORDER BY updated_at DESC");
    if (rows.isEmpty() || rows.stream().anyMatch(r -> CONNECTED.equals(r.get("status")))) return Optional.empty();
    Object reason = rows.getFirst().get("status_reason");
    return Optional.of(reason == null ? REASON_CLAUDE : reason.toString());
  }

  public void markDisconnected(long uid, String reason) {
    db.update("UPDATE codi_worker_connections SET status=?, status_reason=?, updated_at=? WHERE user_id=?",
        DISCONNECTED, reason, Timestamp.valueOf(now()), uid);
    LOG.info("codi-metric worker_connection_broken");
  }

  public void markTestSent(long uid) {
    db.update("UPDATE codi_worker_connections SET test_sent_at=? WHERE user_id=?", Timestamp.valueOf(now()), uid);
  }

  /** 시험 작업 세션이 성공을 알렸다 → 연결됨 + 남은 작업 다시 부르기. */
  public void testPassed(long uid) {
    Map<String, Object> row = row(uid);
    if (row == null) return;
    Timestamp now = Timestamp.valueOf(now());
    db.update("UPDATE codi_worker_connections SET status=?, status_reason=NULL, test_passed_at=?, updated_at=? WHERE user_id=?",
        CONNECTED, now, now, uid);
    if (!CONNECTED.equals(row.get("status"))) publisher.publishEvent(new Reconnected(uid));
    CodiWorkerLegacySecretCleanup.clearDeletedNote(db);
  }

  /** GitHub 응답 상태를 원장이 읽을 이유 한 줄로. 성공·일시 오류면 null. */
  public static String reasonFor(int status) {
    return switch (status) {
      case 401 -> REASON_GITHUB_AUTH;
      case 403 -> REASON_GITHUB_PERMISSION;
      case 404 -> REASON_REPO_NOT_FOUND;
      default -> null;
    };
  }

  /** 작업자 저장소를 이 토큰으로 볼 수 있는지 확인한다(GET /repos — 값을 쓰지 않음). 성공이면 null, 아니면 끊긴 이유. */
  String checkRepo(String githubToken) {
    if (!REPO.matcher(repo).matches()) return REASON_REPO_NOT_FOUND;
    try {
      GitHub.Reply reply = github.call("GET", "/repos/" + repo, githubToken, null);
      return reply.status() == 200 ? null : orUnreachable(reasonFor(reply.status()));
    } catch (Exception e) {
      return REASON_GITHUB_UNREACHABLE;
    }
  }

  private String effectiveToken(String vaultToken) {
    return envDispatchToken.isEmpty() ? vaultToken : envDispatchToken;
  }

  private Map<String, Object> row(long uid) {
    var rows = db.queryForList("SELECT * FROM codi_worker_connections WHERE user_id=?", uid);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  private String open(String sealed, long uid, String which) {
    return new String(cipher.open(sealed, aad(uid, which)), StandardCharsets.UTF_8);
  }

  static String aad(long uid, String which) {
    return "worker-connection:" + uid + ":" + which;
  }

  private static void requireAdmin(AuthenticatedPrincipal p) {
    if (p == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "login_required");
    if (!"ADMIN".equals(p.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "admin_required");
  }

  private static String clean(String token) {
    if (token == null || token.isBlank()) return null;
    return token.strip();
  }

  private static String orUnreachable(String reason) {
    return reason == null ? REASON_GITHUB_UNREACHABLE : reason;
  }

  private static byte[] bytes(String s) {
    return s.getBytes(StandardCharsets.UTF_8);
  }

  private static String minute(Object at) {
    return at instanceof Timestamp t ? t.toLocalDateTime().format(MINUTE) : at instanceof LocalDateTime l ? l.format(MINUTE) : null;
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock).withNano(0);
  }

  static final class HttpGitHub implements GitHub {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Override
    public Reply call(String method, String path, String token, String body) throws Exception {
      var builder = HttpRequest.newBuilder(URI.create("https://api.github.com" + path))
          .timeout(Duration.ofSeconds(10))
          .header("Accept", "application/vnd.github+json")
          .header("Authorization", "Bearer " + token)
          .header("X-GitHub-Api-Version", "2022-11-28");
      if (body == null) builder.method(method, HttpRequest.BodyPublishers.noBody());
      else builder.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
      HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
      return new Reply(response.statusCode(), response.body());
    }
  }
}
