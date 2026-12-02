package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** One shared failure budget per IP for app codes and invitation links. */
@Component
public class StudentAppLoginThrottle {

  static final int MAX_TRIES = 10;
  static final long WINDOW_MS = 10 * 60 * 1000L;
  private static final int BUCKETS = 64;
  private static final int MAX_IPS_PER_BUCKET = 160;
  private final List<Map<String, Deque<Long>>> failures =
      IntStream.range(0, BUCKETS).<Map<String, Deque<Long>>>mapToObj(i -> new LinkedHashMap<>()).toList();

  public record Attempt<T>(Optional<T> value, boolean limited) {}

  public <T> Attempt<T> authenticate(String remoteAddress, long nowMs, Supplier<Optional<T>> validation) {
    String ip = remoteAddress == null ? "?" : remoteAddress;
    var bucket = failures.get(Math.floorMod(ip.hashCode(), BUCKETS));
    synchronized (bucket) {
      Deque<Long> recent = bucket.get(ip);
      if (recent != null) {
        while (!recent.isEmpty() && nowMs - recent.peekFirst() >= WINDOW_MS) recent.removeFirst();
        if (recent.size() >= MAX_TRIES) return new Attempt<>(Optional.empty(), true);
      }
      Optional<T> result = validation.get();
      if (result.isEmpty()) {
        if (recent == null) {
          if (bucket.size() >= MAX_IPS_PER_BUCKET) bucket.remove(bucket.keySet().iterator().next());
          recent = new ArrayDeque<>();
          bucket.put(ip, recent);
        }
        recent.addLast(nowMs);
      } else if (recent != null && recent.isEmpty()) {
        bucket.remove(ip);
      }
      return new Attempt<>(result, false);
    }
  }
}
