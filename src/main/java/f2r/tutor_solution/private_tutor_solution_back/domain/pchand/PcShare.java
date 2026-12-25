package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;
import org.springframework.stereotype.Service;

/**
 * 구독 중인 Claude·ChatGPT와 사용자 PC의 코디를 잇는 자리. AI가 시킨 동작을 PC가 가져가 하고, 한 뒤의 화면을 돌려준다.
 *
 * <p>PC가 먼저 걸어 오므로 PC에 문을 열지 않는다. 화면과 글은 메모리에서 한 번 건네고 남기지 않는다.
 */
@Service
public class PcShare {
  /** 이만큼 PC가 묻지 않으면 꺼진 것으로 본다. PC는 한 번에 25초까지 기다린다. */
  static final Duration PRESENT = Duration.ofSeconds(40);

  /** PC가 가져갈 일. steps가 비면 화면만 본다. from은 시킨 비서(claude·chatgpt·gemini, 모르면 빈 글)이고 PC는 그 비서의 대화창만 건드리지 않는다. */
  public record Order(String id, Object steps, boolean picture, String from) {}

  /** PC가 돌려준 것. picture는 JPEG이고 없을 수 있다. */
  public record Seen(Map<String, Object> report, byte[] picture) {}

  private static final class Desk {
    final LinkedBlockingQueue<Order> orders = new LinkedBlockingQueue<>();
    volatile long asked;
    volatile String waitingId;
    volatile String waitingFrom;
    volatile CompletableFuture<Seen> waiting;
  }

  private final Map<Long, Desk> desks = new ConcurrentHashMap<>();
  private final LongSupplier nanos;

  public PcShare() {
    this(System::nanoTime);
  }

  PcShare(LongSupplier nanos) {
    this.nanos = nanos;
  }

  /** PC: 다음 일을 기다려 가져간다. 없으면 null. */
  Order next(long user, Duration wait) throws InterruptedException {
    var desk = desks.computeIfAbsent(user, id -> new Desk());
    desk.asked = nanos.getAsLong();
    var order = desk.orders.poll(wait.toMillis(), TimeUnit.MILLISECONDS);
    desk.asked = nanos.getAsLong();
    return order;
  }

  /** PC: 한 일과 지금 화면. 기다리던 일이 아니면 버린다. */
  boolean answer(long user, String id, Seen seen) {
    var desk = desks.get(user);
    if (desk == null) return false;
    desk.asked = nanos.getAsLong();
    var waiting = desk.waiting;
    return waiting != null && id != null && id.equals(desk.waitingId) && waiting.complete(seen);
  }

  /**
   * AI: 동작을 시키고 결과를 기다린다. 앞서 시킨 일이 아직이면 새 일은 하지 않고 그 결과를 기다린다.
   *
   * <p>앞선 일을 다른 비서가 시켰으면 그 결과를 넘겨받지 않고, 끝나기를 기다렸다가 자기 일을 한다.
   */
  public Seen ask(long user, Object steps, boolean picture, String from, Duration wait) {
    var desk = desks.get(user);
    if (desk == null) return only("NOT_CONNECTED");
    if (!othersDone(desk, from, wait)) return only("WORKING");
    CompletableFuture<Seen> waiting;
    boolean earlier;
    synchronized (desk) {
      earlier = desk.waiting != null;
      // 일을 맡은 PC는 그동안 새로 묻지 않는다. 끝내지 못하고 꺼졌으면 2분 뒤 자리를 비운다.
      long quiet = nanos.getAsLong() - desk.asked;
      if (quiet > (earlier ? Duration.ofMinutes(2) : PRESENT).toNanos()) {
        desk.orders.clear();
        desk.waiting = null;
        return only("NOT_CONNECTED");
      }
      if (!earlier) {
        desk.waitingId = UUID.randomUUID().toString();
        desk.waitingFrom = from;
        desk.waiting = new CompletableFuture<>();
        desk.orders.add(new Order(desk.waitingId, steps, picture, from));
      }
      waiting = desk.waiting;
    }
    try {
      var seen = waiting.get(wait.toMillis(), TimeUnit.MILLISECONDS);
      synchronized (desk) {
        if (desk.waiting == waiting) desk.waiting = null;
      }
      if (!earlier) return seen;
      var report = new java.util.LinkedHashMap<>(seen.report());
      report.put("earlier", true);
      return new Seen(report, seen.picture());
    } catch (TimeoutException e) {
      return only("WORKING");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return only("WORKING");
    } catch (ExecutionException e) {
      throw new IllegalStateException(e);
    }
  }

  /** 다른 비서가 시킨 일이 있으면 끝날 때까지 기다리고 자리를 비운다. 시킨 비서가 아직 기다리면 그 비서는 결과를 그대로 받는다. */
  private boolean othersDone(Desk desk, String from, Duration wait) {
    var others = desk.waiting;
    if (others == null || java.util.Objects.equals(from, desk.waitingFrom)) return true;
    // PC가 끝내지 못하고 꺼졌으면 기다리지 않고 아래에서 자리를 비운다.
    if (nanos.getAsLong() - desk.asked > Duration.ofMinutes(2).toNanos()) return true;
    try {
      others.get(wait.toMillis(), TimeUnit.MILLISECONDS);
      synchronized (desk) {
        if (desk.waiting == others) desk.waiting = null;
      }
      return true;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    } catch (TimeoutException | ExecutionException e) {
      return false;
    }
  }

  private static Seen only(String status) {
    return new Seen(Map.of("status", status), null);
  }
}
