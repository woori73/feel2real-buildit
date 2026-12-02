package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryFiles.Upload;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Claim-bound, single-use upload tickets. Only the token digest is retained. */
@Component
public class FactoryUploadTickets {
  static final Duration TTL = Duration.ofMinutes(10);
  static final int MAX_PENDING_PER_JOB = 8;

  record Pending(McpOAuth.Identity identity, Upload upload, Instant expiresAt) {}

  private final Clock clock;
  private final Map<String, Pending> pending = new HashMap<>();

  public FactoryUploadTickets() {
    this(Clock.systemUTC());
  }

  FactoryUploadTickets(Clock clock) {
    this.clock = clock;
  }

  synchronized String issue(McpOAuth.Identity identity, Upload upload) {
    Instant now = clock.instant();
    pending.values().removeIf(p -> !now.isBefore(p.expiresAt()));
    long jobPending = pending.values().stream().filter(p -> p.upload().jobId().equals(upload.jobId())).count();
    if (jobPending >= MAX_PENDING_PER_JOB) throw McpOAuth.error(429, "too_many_pending_upload_tickets");
    String token = McpOAuth.random();
    pending.put(McpOAuth.hash(token), new Pending(identity, upload, now.plus(TTL)));
    return token;
  }

  synchronized Pending redeem(String token) {
    if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) return null;
    Pending value = pending.remove(McpOAuth.hash(token));
    return value != null && clock.instant().isBefore(value.expiresAt()) ? value : null;
  }
}
