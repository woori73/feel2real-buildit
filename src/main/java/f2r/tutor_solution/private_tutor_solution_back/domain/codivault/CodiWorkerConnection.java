package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import com.goterl.lazysodium.SodiumJava;
import com.goterl.lazysodium.interfaces.Box;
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
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 「자동 제작 연결」(원장 결정 2026-12-11). 원장이 /mcp/connections 화면에 두 값을 한 번 붙여 넣는다:
 * Claude 토큰(`claude setup-token`)과 작업자 저장소용 GitHub 토큰(fine-grained: Contents·Secrets 읽기/쓰기, Actions 읽기).
 *
 * <ul>
 *   <li>두 값은 코디 금고 키({@link CodiVaultCipher}, AES-256-GCM)로 봉인해 저장하고, 화면에는 「연결됨」/「끊김」과 이유 한 줄만 보인다.</li>
 *   <li>저장(또는 교체)할 때 서버가 GitHub secrets API로 작업자 저장소의 {@value #CLAUDE_SECRET}에 Claude 토큰을 넣는다
 *       (저장소 공개키 + libsodium sealed box — GitHub가 요구하는 방식).</li>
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
  public static final String REASON_GITHUB_PERMISSION = "GitHub 토큰 권한이 부족함(Contents·Secrets 읽기/쓰기, Actions 읽기 필요)";
  public static final String REASON_REPO_NOT_FOUND = "작업자 저장소를 찾지 못함(토큰이 이 저장소를 볼 수 있는지 확인)";
  public static final String REASON_GITHUB_UNREACHABLE = "GitHub에 연결하지 못함 — 잠시 뒤 다시 연결";
  public static final String REASON_CLAUDE = "Claude 토큰이 만료되었거나 맞지 않음";
  static final String REASON_NOT_SET = "아직 연결하지 않음";
  private static final Logger LOG = LoggerFactory.getLogger(CodiWorkerConnection.class);
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Pattern REPO = Pattern.compile("[A-Za-z0-9_.-]{1,100}/[A-Za-z0-9_.-]{1,100}");
  private static final Pattern TOKEN = Pattern.compile("[\\x21-\\x7E]{20,500}");
  private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  /** 다시 연결·시험 성공 알림. 작업 호출기가 받아 남은 대기 작업을 다시 부른다. */
  public record Reconnected(long ownerUserId) {}

  /** 작업 호출에 필요한 값: 저장소, GitHub 토큰, 연결 주인(작업 열쇠의 계정). */
  public record Access(String repo, String githubToken, long ownerUserId) {}

  /** 화면 상태 한 줄. 토큰 값은 담지 않는다. */
  public record Status(boolean connected, String label, String reason, String repo, String testSentAt, String testPassedAt) {}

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
   * 두 값 저장(관리자만). 빈 칸은 저장된 값을 그대로 둔다(처음에는 둘 다 필요). 저장 뒤 바로 작업자 저장소 secret을 맞추고
   * 결과를 「연결됨」/「끊김」으로 남긴다.
   */
  public Status save(AuthenticatedPrincipal p, String claudeToken, String githubToken) {
    requireAdmin(p);
    String claude = clean(claudeToken);
    String gh = clean(githubToken);
    Map<String, Object> row = row(p.userId());
    if (row == null && (claude == null || gh == null))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Claude 토큰과 GitHub 토큰을 둘 다 붙여 넣어 주세요.");
    if (claude == null && gh == null)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "바꿀 토큰을 붙여 넣어 주세요.");
    if ((claude != null && !TOKEN.matcher(claude).matches()) || (gh != null && !TOKEN.matcher(gh).matches()))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "토큰 모양이 아닙니다. 공백 없이 그대로 붙여 넣어 주세요.");
    long uid = p.userId();
    String claudeSealed = claude != null ? cipher.seal(bytes(claude), aad(uid, "claude")) : (String) row.get("claude_token_sealed");
    String ghSealed = gh != null ? cipher.seal(bytes(gh), aad(uid, "github")) : (String) row.get("github_token_sealed");
    Timestamp now = Timestamp.valueOf(now());
    db.update("INSERT INTO codi_worker_connections(user_id,claude_token_sealed,github_token_sealed,status,status_reason,updated_at)"
            + " VALUES (?,?,?,?,?,?) ON DUPLICATE KEY UPDATE claude_token_sealed=VALUES(claude_token_sealed),"
            + " github_token_sealed=VALUES(github_token_sealed), status=VALUES(status), status_reason=VALUES(status_reason),"
            + " updated_at=VALUES(updated_at)",
        uid, claudeSealed, ghSealed, DISCONNECTED, "연결 확인 중", now);
    String reason = syncSecret(open(claudeSealed, uid, "claude"), effectiveToken(open(ghSealed, uid, "github")));
    boolean wasConnected = row != null && CONNECTED.equals(row.get("status"));
    if (reason == null) {
      db.update("UPDATE codi_worker_connections SET status=?, status_reason=NULL, secret_synced_at=?, updated_at=? WHERE user_id=?",
          CONNECTED, now, now, uid);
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
    if (row == null) return new Status(false, "끊김", REASON_NOT_SET, repo, null, null);
    boolean connected = CONNECTED.equals(row.get("status"));
    return new Status(connected, connected ? "연결됨" : "끊김", connected ? null : (String) row.get("status_reason"), repo,
        minute(row.get("test_sent_at")), minute(row.get("test_passed_at")));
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

  /** 작업자 저장소 secret에 Claude 토큰을 넣는다. 성공이면 null, 아니면 끊긴 이유. */
  String syncSecret(String claudeToken, String githubToken) {
    if (!REPO.matcher(repo).matches()) return REASON_REPO_NOT_FOUND;
    try {
      GitHub.Reply key = github.call("GET", "/repos/" + repo + "/actions/secrets/public-key", githubToken, null);
      if (key.status() != 200) return orUnreachable(reasonFor(key.status()));
      var node = JSON.readTree(key.body());
      String keyId = node.path("key_id").asText("");
      String publicKey = node.path("key").asText("");
      if (keyId.isEmpty() || publicKey.isEmpty()) return REASON_GITHUB_UNREACHABLE;
      String body = JSON.writeValueAsString(Map.of("encrypted_value", sealedBox(publicKey, claudeToken), "key_id", keyId));
      GitHub.Reply put = github.call("PUT", "/repos/" + repo + "/actions/secrets/" + CLAUDE_SECRET, githubToken, body);
      return put.status() == 201 || put.status() == 204 ? null : orUnreachable(reasonFor(put.status()));
    } catch (Exception e) {
      return REASON_GITHUB_UNREACHABLE;
    }
  }

  /**
   * libsodium sealed box(crypto_box_seal) — GitHub secrets API가 요구하는 암호화. 저장소 공개키로만 봉인되고 GitHub만 연다.
   * 직접 구현하지 않고 libsodium 공식 바인딩(lazysodium)을 쓴다.
   */
  static String sealedBox(String publicKeyBase64, String value) {
    byte[] pk = Base64.getDecoder().decode(publicKeyBase64);
    if (pk.length != Box.PUBLICKEYBYTES) throw new IllegalStateException("PUBLIC_KEY_INVALID");
    byte[] message = bytes(value);
    byte[] sealed = new byte[message.length + Box.SEALBYTES];
    if (!Sodium.BOX.cryptoBoxSeal(sealed, message, message.length, pk)) throw new IllegalStateException("SEAL_FAILED");
    return Base64.getEncoder().encodeToString(sealed);
  }

  /** 네이티브 libsodium은 처음 쓸 때 한 번만 올린다(부팅에는 영향 없음). */
  static final class Sodium {
    static final Box.Native BOX = new com.goterl.lazysodium.LazySodiumJava(new SodiumJava());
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
