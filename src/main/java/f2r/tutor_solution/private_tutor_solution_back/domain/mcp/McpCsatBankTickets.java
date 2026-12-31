package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 셸이 있는 AI 세션이 수능영어 Wiki 문제은행에 문항 묶음·mp3 여러 개를 MCP 인자 없이 넣기 위한 업로드 표.
 *
 * <p>{@code begin_csat_bank_upload} 도구가 연결(grant)에 묶어 발급한다. 한 번에 문항 묶음 수십 번·mp3 수백 개를 보내야
 * 하므로 1회용이 아니라 30분 동안 여러 번 쓸 수 있다. 쓸 수 있는 곳은 /mcp/csat-bank 경로뿐이고(지우기는 자료실·내신 Wiki 학습자료 하나씩, 관리자만), 서버에는
 * 표 원문이 아니라 SHA-256만 남는다. 단일 인스턴스 메모리 보관이라 재시작하면 사라진다(다시 발급하면 된다).
 */
@Component
public class McpCsatBankTickets {
  static final Duration TTL = Duration.ofMinutes(30);
  /** 연결마다 동시에 살아 있는 표 수. */
  static final int MAX_PER_GRANT = 2;

  public record Pass(McpOAuth.Identity identity, Instant expiresAt) {}

  private final Map<String, Pass> passes = new ConcurrentHashMap<>();
  private final SecureRandom random = new SecureRandom();
  private final Clock clock;

  @Autowired
  public McpCsatBankTickets() {
    this(Clock.systemUTC());
  }

  McpCsatBankTickets(Clock clock) {
    this.clock = clock;
  }

  /** 새 표 원문을 돌려준다. 원문은 이 응답에만 있다. */
  public String issue(McpOAuth.Identity identity) {
    purgeExpired();
    long mine = passes.values().stream().filter(p -> p.identity().grantId().equals(identity.grantId())).count();
    if (mine >= MAX_PER_GRANT) throw McpOAuth.error(429, "too_many_csat_bank_tickets");
    byte[] raw = new byte[32];
    random.nextBytes(raw);
    String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    passes.put(McpStudioUploadTickets.hash(ticket), new Pass(identity, clock.instant().plus(TTL)));
    return ticket;
  }

  /** 표를 확인한다(지우지 않음). 없거나 만료됐으면 null. */
  public Pass check(String ticket) {
    if (ticket == null || ticket.isBlank() || ticket.length() > 100) return null;
    String key = McpStudioUploadTickets.hash(ticket.trim());
    Pass p = passes.get(key);
    if (p == null) return null;
    if (!clock.instant().isBefore(p.expiresAt())) {
      passes.remove(key);
      return null;
    }
    return p;
  }

  int size() {
    return passes.size();
  }

  private void purgeExpired() {
    Instant now = clock.instant();
    passes.values().removeIf(p -> !now.isBefore(p.expiresAt()));
  }
}
