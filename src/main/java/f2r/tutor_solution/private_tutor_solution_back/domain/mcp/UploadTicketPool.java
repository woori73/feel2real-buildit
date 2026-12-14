package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.time.*;
import java.util.*;

/** Isolated namespaces for single-use, digest-only file tickets. */
final class UploadTicketPool<T> {
  record Entry<T>(String owner, Instant expiry, T value) {}

  private final Map<String, Entry<T>> tickets = new HashMap<>();
  private final Clock clock;

  UploadTicketPool(Clock clock) {
    this.clock = clock;
  }

  synchronized List<String> issue(String owner, List<T> values) {
    Instant now = clock.instant();
    tickets.values().removeIf(e -> !now.isBefore(e.expiry()));
    long count = tickets.values().stream().filter(e -> e.owner().equals(owner)).count();
    if (count + values.size() > FactoryUploadTickets.MAX_PENDING_PER_JOB)
      throw McpOAuth.error(429, "too_many_pending_upload_tickets");
    List<String> result = new ArrayList<>();
    for (T value : values) {
      String token = McpOAuth.random();
      tickets.put(
          McpOAuth.hash(token), new Entry<>(owner, now.plus(FactoryUploadTickets.TTL), value));
      result.add(token);
    }
    return result;
  }

  synchronized T redeem(String token) {
    if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) return null;
    var e = tickets.remove(McpOAuth.hash(token));
    return e != null && clock.instant().isBefore(e.expiry()) ? e.value() : null;
  }
}
