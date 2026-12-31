package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * RDS-backed counters work across restarts and application replicas. No tokens/IPs stored in clear.
 */
@Component
@RequiredArgsConstructor
public class McpRateLimit {
  /**
   * 연결(grant)·기능 묶음별 분당 상한. 2026-12-14 원장 지시 「현재 모든 제한 전부 철거」로 기능별 12~30회를 끝없이 도는 호출만 막는
   * 남용 방지 수준으로 올렸다. 2027-01-01 제작소 등록이 막혀 원장 승인으로 120에서 600으로 올렸다. 외부 카페 게시(스팸 방지)·LG 기기 조작(실제 기기 보호)·입시 검색(다른 작업 브랜치 담당)은 따로 둔다.
   */
  public static final int PER_GRANT = 600;
  /** 사용자 한 명의 /mcp 요청 전체 분당 상한(전송 계층 상한과 같은 남용 방지 수준). */
  public static final int PER_USER = 1200;

  private final JdbcTemplate db;

  public void check(String key, int maximum) {
    String hash = McpOAuth.hash(key);
    long minute = System.currentTimeMillis() / 60000;
    db.update(
        "INSERT INTO mcp_rate_limits(bucket_key,window_start,calls) VALUES (?,?,1) ON DUPLICATE KEY"
            + " UPDATE"
            + " calls=IF(window_start=VALUES(window_start),calls+1,1),window_start=VALUES(window_start)",
        hash,
        minute);
    if (db.queryForObject(
            "SELECT calls FROM mcp_rate_limits WHERE bucket_key=?", Integer.class, hash)
        > maximum) throw McpOAuth.error(429, "rate_limit");
    if (Math.random() < 0.01)
      db.update("DELETE FROM mcp_rate_limits WHERE window_start<?", minute - 10);
  }
}
