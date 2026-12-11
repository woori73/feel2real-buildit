package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 클라우드 작업자 열쇠(원장 결정 2026-12-11). GitHub Actions의 Claude 작업 세션이 사람 OAuth 없이 F2R MCP의
 * 제작 대기열 도구만 쓰도록 원장이 직접 만든다. 화면에서 한 번만 보여 주고 서버에는 SHA-256 해시만 남긴다.
 *
 * <ul>
 *   <li>관리자(제작 대기열 claim이 관리자 전용) 계정만 만든다. 계정 역할·비밀번호(credential stamp)가 바뀌면 무효.</li>
 *   <li>쓸 수 있는 도구는 {@link #TOOLS}뿐 — 출결·수납·학생·장부 등 다른 도구는 목록에도 없고 호출도 거절된다.</li>
 *   <li>원장이 언제든 폐기한다. 폐기한 열쇠는 즉시 401.</li>
 * </ul>
 * 내신 Wiki는 이 열쇠로 열지 않는다 — 작업자는 지금처럼 Wiki 전용 API 키 endpoint를 쓴다.
 */
@Service
public class McpWorkerCredentials {
  /** 열쇠 앞머리. OAuth access token·코디 turn 열쇠와 겹치지 않는다. */
  public static final String PREFIX = "f2rw_";
  /** Identity.grantId 앞머리(mcp_grants에 없는 값이라 갱신 안내·코디 연결 판정에 걸리지 않는다). */
  static final String GRANT_PREFIX = "worker-";
  static final int MAX_ACTIVE = 5;
  /** 오늘 클라우드 제작·검수·인강 렌더 세션이 쓰는 대기열 도구. */
  public static final Set<String> TOOLS = Set.of(
      "f2r_pc_task_list", "f2r_pc_task_claim", "f2r_pc_task_brief", "f2r_pc_task_stage",
      "f2r_pc_task_upload_begin", "f2r_pc_task_exam_submit", "f2r_pc_task_exam_read",
      "f2r_pc_task_review", "f2r_pc_task_finish", "f2r_pc_task_publish",
      "f2r_lecture_status", "f2r_lecture_conti_read", "f2r_lecture_claim", "f2r_lecture_progress",
      "f2r_lecture_upload_begin", "f2r_lecture_finish");

  private final JdbcTemplate db;
  private final UserRepository users;
  private final AdminSessionValidator stamps;

  public McpWorkerCredentials(JdbcTemplate db, UserRepository users, AdminSessionValidator stamps) {
    this.db = db;
    this.users = users;
    this.stamps = stamps;
  }

  public static boolean isWorker(McpOAuth.Identity identity) {
    return identity != null && identity.grantId() != null && identity.grantId().startsWith(GRANT_PREFIX);
  }

  /** 작업자 열쇠면 대기열 도구만, 그 밖의 연결은 기존 규칙 그대로(true). */
  public static boolean allows(McpOAuth.Identity identity, String tool) {
    return !isWorker(identity) || TOOLS.contains(tool);
  }

  static boolean looksLikeWorker(String header) {
    return header != null && header.startsWith("Bearer " + PREFIX);
  }

  /** 새 열쇠. 응답의 token은 이때 한 번만 보인다. */
  @Transactional
  public Map<String, Object> create(AuthenticatedPrincipal p, String label) {
    requireAdmin(p);
    String name = label == null || label.isBlank() ? "클라우드 작업자" : label.strip();
    if (name.length() > 60) throw McpOAuth.error(400, "label_too_long");
    Long active = db.queryForObject(
        "SELECT COUNT(*) FROM mcp_worker_credentials WHERE user_id=? AND revoked_at IS NULL", Long.class, p.userId());
    if (active != null && active >= MAX_ACTIVE) throw McpOAuth.error(409, "worker_credential_limit");
    String token = PREFIX + McpOAuth.random();
    db.update("INSERT INTO mcp_worker_credentials(user_id,token_hash,label,user_role,credential_stamp) VALUES (?,?,?,?,?)",
        p.userId(), McpOAuth.hash(token), name, p.role(), stamps.stampFor(p.userId()));
    Long id = db.queryForObject("SELECT id FROM mcp_worker_credentials WHERE token_hash=?", Long.class, McpOAuth.hash(token));
    var out = new LinkedHashMap<String, Object>();
    out.put("id", id);
    out.put("label", name);
    out.put("token", token);
    out.put("message", "이 열쇠는 지금 한 번만 보입니다. 작업자 저장소의 GitHub secret F2R_WORKER_TOKEN에 붙여 넣으세요.");
    return out;
  }

  public List<Map<String, Object>> list(AuthenticatedPrincipal p) {
    requireAdmin(p);
    return db.queryForList(
        "SELECT id,label,created_at,last_used_at,revoked_at FROM mcp_worker_credentials WHERE user_id=?"
            + " ORDER BY id DESC LIMIT 50", p.userId());
  }

  @Transactional
  public void revoke(AuthenticatedPrincipal p, long id) {
    requireAdmin(p);
    int changed = db.update(
        "UPDATE mcp_worker_credentials SET revoked_at=? WHERE id=? AND user_id=? AND revoked_at IS NULL",
        Timestamp.from(Instant.now()), id, p.userId());
    if (changed == 0) throw McpOAuth.error(404, "worker_credential_not_found");
  }

  /** Bearer f2rw_… → 작업자 Identity(scope coord:draft만). 폐기·역할 변경·비밀번호 변경이면 401. */
  McpOAuth.Identity authenticate(String header) {
    if (!looksLikeWorker(header) || header.length() > 200) throw McpOAuth.error(401, "invalid_token");
    var rows = db.queryForList(
        "SELECT id,user_id,user_role,credential_stamp FROM mcp_worker_credentials WHERE token_hash=? AND revoked_at IS NULL",
        McpOAuth.hash(header.substring(7)));
    if (rows.isEmpty()) throw McpOAuth.error(401, "invalid_token");
    var row = rows.getFirst();
    long uid = ((Number) row.get("user_id")).longValue();
    var user = users.findById(uid).orElseThrow(() -> McpOAuth.error(401, "invalid_token"));
    String role = user.getRole().name();
    if (!"ADMIN".equals(role) || !role.equals(row.get("user_role"))
        || !McpOAuth.constant(stamps.stampFor(uid), (String) row.get("credential_stamp")))
      throw McpOAuth.error(401, "invalid_token");
    long id = ((Number) row.get("id")).longValue();
    db.update("UPDATE mcp_worker_credentials SET last_used_at=? WHERE id=?", Timestamp.from(Instant.now()), id);
    return new McpOAuth.Identity(GRANT_PREFIX + id,
        new AuthenticatedPrincipal(uid, user.getLoginId(), role, (String) row.get("credential_stamp")),
        Set.of(McpOAuth.COORD_DRAFT));
  }

  private static void requireAdmin(AuthenticatedPrincipal p) {
    if (p == null) throw McpOAuth.error(401, "login_required");
    if (!"ADMIN".equals(p.role())) throw McpOAuth.error(403, "admin_required");
  }
}
