package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import org.springframework.stereotype.Service;

/**
 * 코디 손을 넣을 수 없는 휴대폰(아이폰)의 「화면 공유」. 보기만 하고 누르지 못한다.
 *
 * <p>아이폰은 화면을 나눌 수 없어 물을 때는 이미 AI 앱 화면이다. 그래서 직전에 보던 화면 몇 장을 메모리에만 두고, 멈추거나 10분이 지나면 버린다.
 */
@Service
public class PhoneView {
  static final int KEEP = 6;
  static final Duration LIFE = Duration.ofMinutes(10);

  private record Frame(long at, byte[] picture) {}

  /** pictures는 오래된 것부터, secondsAgo는 같은 차례로 몇 초 전 화면인지. */
  public record Seen(List<byte[]> pictures, List<Long> secondsAgo) {}

  private final Map<Long, ArrayDeque<Frame>> frames = new ConcurrentHashMap<>();
  private final LongSupplier nanos;

  public PhoneView() {
    this(System::nanoTime);
  }

  PhoneView(LongSupplier nanos) {
    this.nanos = nanos;
  }

  /** same=true면 같은 화면이 조금 바뀐 것이라 마지막 장을 새것으로 바꾼다. */
  void add(long user, byte[] picture, boolean same) {
    frames.compute(user, (id, kept) -> {
      var next = fresh(kept);
      if (same) next.pollLast();
      next.addLast(new Frame(nanos.getAsLong(), picture));
      if (next.size() > KEEP) next.pollFirst();
      return next;
    });
  }

  void stop(long user) {
    frames.remove(user);
  }

  /** 공유한 화면. 없으면 null. */
  public Seen seen(long user) {
    var kept = frames.computeIfPresent(user, (id, old) -> {
      var next = fresh(old);
      return next.isEmpty() ? null : next;
    });
    if (kept == null) return null;
    long now = nanos.getAsLong();
    var list = List.copyOf(kept);
    return new Seen(list.stream().map(Frame::picture).toList(),
        list.stream().map(f -> Duration.ofNanos(now - f.at()).toSeconds()).toList());
  }

  @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60_000)
  void forget() {
    frames.keySet().forEach(this::seen);
  }

  private ArrayDeque<Frame> fresh(ArrayDeque<Frame> kept) {
    var next = new ArrayDeque<Frame>();
    if (kept != null) for (var f : kept) if (nanos.getAsLong() - f.at() < LIFE.toNanos()) next.add(f);
    return next;
  }
}
