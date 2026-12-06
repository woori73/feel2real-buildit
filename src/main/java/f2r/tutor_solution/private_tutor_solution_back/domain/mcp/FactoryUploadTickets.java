package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryFiles.Upload;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;

/** Claim-bound, single-use upload tickets. Only the token digest is retained. */
@Component
public class FactoryUploadTickets {
  static final Duration TTL = Duration.ofMinutes(10);
  static final int MAX_PENDING_PER_JOB = 8;

  record Pending(McpOAuth.Identity identity, Upload upload, Instant expiresAt) {}

  private final Clock clock;
  private final UploadTicketPool<Pending> pool;

  public FactoryUploadTickets() {
    this(Clock.systemUTC());
  }

  FactoryUploadTickets(Clock clock) {
    this.clock = clock;
    pool = new UploadTicketPool<>(clock);
  }

  synchronized String issue(McpOAuth.Identity identity, Upload upload) {
    return pool.issue(
            upload.jobId(), List.of(new Pending(identity, upload, clock.instant().plus(TTL))))
        .getFirst();
  }

  Pending redeem(String token) {
    return pool.redeem(token);
  }
}
