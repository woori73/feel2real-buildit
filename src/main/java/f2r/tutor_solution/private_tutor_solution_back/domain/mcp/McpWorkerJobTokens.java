package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * 작업 하나에만 쓰는 짧은 작업 열쇠(원장 결정 2026-12-11). 서버가 작업 호출(repository_dispatch) 때마다 만들어 client_payload로 보낸다.
 * 서버에는 SHA-256만 남긴다.
 *
 * <ul>
 *   <li>그 작업이 열려 있는 동안(대기·승인·처리 중)과 약 3시간 안에만 유효. 작업이 끝나거나(완료·실패·취소) 만료되면 무효.</li>
 *   <li>연결 주인(관리자) 계정으로 동작하고 범위는 그 계정의 일반 /mcp 연결과 같다(따로 좁히지 않음). 다만 작업 id를 받는 도구는
 *       그 작업과 같은 학원의 작업만 다룬다.</li>
 *   <li>내신 Wiki MCP(/problem-generator/wiki/api/mcp)에서도 같은 열쇠를 받는다 — 프록시가 확인한 뒤 연결 주인 신원으로 서명해 넘긴다.</li>
 * </ul>
 */
@Service
public class McpWorkerJobTokens {
  public static final String PREFIX = "f2rj_";
  static final String GRANT_PREFIX = "w-";
  public static final String TEST_KIND = "TEST";
  static final Duration TTL = Duration.ofHours(3);
  static final Duration TEST_TTL = Duration.ofMinutes(45);
  static final Set<String> OPEN = Set.of("queued", "approved", "running");
  private static final JsonMapper JSON = JsonMapper.builder().build();

  /** 확인된 작업 열쇠: MCP 감사용 연결 id, 작업, 학원, 연결 주인. */
  public record Grant(String grantKey, String jobId, String kind, long academyId, AuthenticatedPrincipal owner) {}

  private final JdbcTemplate db;
  private final UserRepository users;
  private final AdminSessionValidator stamps;
  private final Clock clock;

  @Autowired
  public McpWorkerJobTokens(JdbcTemplate db, UserRepository users, AdminSessionValidator stamps) {
    this(db, users, stamps, Clock.system(KstTime.ZONE));
  }

  McpWorkerJobTokens(JdbcTemplate db, UserRepository users, AdminSessionValidator stamps, Clock clock) {
    this.db = db;
    this.users = users;
    this.stamps = stamps;
    this.clock = clock;
  }

  public static boolean looksLike(String header) {
    return header != null && header.startsWith("Bearer " + PREFIX) && header.length() <= 200;
  }

  public static boolean isWorkerGrant(String grantId) {
    return grantId != null && grantId.startsWith(GRANT_PREFIX);
  }

  /** 새 작업 열쇠(원문은 이때 한 번만). */
  public String mint(long ownerUserId, String jobId, String kind, long academyId) {
    String token = PREFIX + McpOAuth.random();
    String hash = McpOAuth.hash(token);
    LocalDateTime now = LocalDateTime.now(clock);
    db.update("INSERT INTO codi_worker_job_tokens(token_hash,grant_key,job_id,kind,user_id,academy_id,expires_at,created_at)"
            + " VALUES (?,?,?,?,?,?,?,?)",
        hash, GRANT_PREFIX + hash.substring(0, 30), jobId, kind, ownerUserId, academyId,
        Timestamp.valueOf(now.plus(TEST_KIND.equals(kind) ? TEST_TTL : TTL)), Timestamp.valueOf(now));
    return token;
  }

  /** Bearer f2rj_… 확인. 만료·폐기·작업 종료·학원 불일치·주인 계정 변경이면 401. */
  public Grant verify(String header) {
    if (!looksLike(header)) throw McpOAuth.error(401, "invalid_token");
    var rows = db.queryForList("SELECT grant_key,job_id,kind,user_id,academy_id,expires_at,revoked_at"
        + " FROM codi_worker_job_tokens WHERE token_hash=?", McpOAuth.hash(header.substring(7)));
    if (rows.isEmpty()) throw McpOAuth.error(401, "invalid_token");
    var row = rows.getFirst();
    String grantKey = (String) row.get("grant_key");
    String jobId = (String) row.get("job_id");
    String kind = (String) row.get("kind");
    long academy = ((Number) row.get("academy_id")).longValue();
    if (row.get("revoked_at") != null
        || !LocalDateTime.now(clock).isBefore(((Timestamp) row.get("expires_at")).toLocalDateTime()))
      throw McpOAuth.error(401, "invalid_token");
    if (!TEST_KIND.equals(kind)) {
      Map<String, Object> job = job(jobId);
      if (job == null || !OPEN.contains(String.valueOf(job.get("status")))) {
        revoke(grantKey);
        throw McpOAuth.error(401, "invalid_token");
      }
      if (academy(job) != academy) throw McpOAuth.error(401, "invalid_token");
    }
    long uid = ((Number) row.get("user_id")).longValue();
    var user = users.findById(uid).orElseThrow(() -> McpOAuth.error(401, "invalid_token"));
    if (!"ADMIN".equals(user.getRole().name())) throw McpOAuth.error(401, "invalid_token");
    return new Grant(grantKey, jobId, kind, academy,
        new AuthenticatedPrincipal(uid, user.getLoginId(), user.getRole().name(), stamps.stampFor(uid)));
  }

  /** 작업 id를 받는 도구: 그 작업이 이 열쇠의 작업과 같은 학원인가. 시험 열쇠는 실제 작업을 다루지 않는다. */
  public boolean allowsJob(String grantKey, String jobId) {
    var rows = db.queryForList("SELECT kind,academy_id FROM codi_worker_job_tokens WHERE grant_key=?", grantKey);
    if (rows.isEmpty() || TEST_KIND.equals(rows.getFirst().get("kind"))) return false;
    Map<String, Object> job = job(jobId);
    return job != null && academy(job) == ((Number) rows.getFirst().get("academy_id")).longValue();
  }

  private Map<String, Object> job(String jobId) {
    var jobs = db.queryForList("SELECT status,plan_json FROM coord_jobs WHERE job_id=?", jobId);
    return jobs.isEmpty() ? null : jobs.getFirst();
  }

  private static long academy(Map<String, Object> job) {
    Object plan = job.get("plan_json");
    return plan == null ? 0 : JSON.readTree(plan.toString()).path("academyId").asLong(0);
  }

  /** 보내지 못한 작업 열쇠를 바로 폐기한다. */
  public void discard(String token) {
    db.update("UPDATE codi_worker_job_tokens SET revoked_at=? WHERE token_hash=? AND revoked_at IS NULL",
        Timestamp.valueOf(LocalDateTime.now(clock)), McpOAuth.hash(token));
  }

  /** 작업 세션이 끝났다(결과 알림) — 그 작업 열쇠를 폐기한다. */
  public void revoke(String grantKey) {
    db.update("UPDATE codi_worker_job_tokens SET revoked_at=? WHERE grant_key=? AND revoked_at IS NULL",
        Timestamp.valueOf(LocalDateTime.now(clock)), grantKey);
  }
}
