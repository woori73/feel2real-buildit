package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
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
  private static final Duration FORGET = Duration.ofDays(1);

  /** PC가 가져갈 일. steps가 비면 화면만 본다. from은 시킨 비서(claude·chatgpt·gemini, 모르면 빈 글)이고 PC는 그 비서의 대화창만 건드리지 않는다. */
  public record Order(String id, Object steps, boolean picture, String from) {}

  /** PC가 돌려준 것. picture는 JPEG이고 없을 수 있다. */
  public record Seen(Map<String, Object> report, byte[] picture) {}

  /** 켜져 있는 PC 한 대. 한 사람이 집과 학원 PC를 함께 켜 둘 수 있어, 일은 PC마다 따로 쌓는다. */
  private static final class Pc {
    final int number;
    final LinkedBlockingQueue<Order> orders = new LinkedBlockingQueue<>();
    volatile long asked;
    volatile long since;

    Pc(int number) {
      this.number = number;
    }
  }

  private static final class Desk {
    final Map<String, Pc> pcs = new ConcurrentHashMap<>();
    volatile Pc chosen;
    volatile Pc waitingPc;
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

  /** PC: 다음 일을 기다려 가져간다. 없으면 null. key는 그 PC를 다른 PC와 구분하는 값이다. */
  Order next(long user, String key, Duration wait) throws InterruptedException {
    var desk = desks.computeIfAbsent(user, id -> new Desk());
    Pc pc;
    synchronized (desk) {
      long now = nanos.getAsLong();
      pc = desk.pcs.get(key);
      if (pc == null) {
        // 며칠 동안 꺼져 있던 PC의 자리는 비운다.
        desk.pcs.values().removeIf(old -> old != desk.waitingPc && now - old.asked > FORGET.toNanos());
        int number = 1 + desk.pcs.values().stream().mapToInt(other -> other.number).max().orElse(0);
        pc = new Pc(number);
        pc.asked = now;
        pc.since = now;
        desk.pcs.put(key, pc);
        desk.chosen = null;
      } else if (pc != desk.waitingPc && now - pc.asked > PRESENT.toNanos()) {
        // 꺼졌다가 다시 켰다. 방금 켠 PC가 지금 사람이 앉은 PC다.
        pc.since = now;
        desk.chosen = null;
      }
      pc.asked = now;
    }
    var order = pc.orders.poll(wait.toMillis(), TimeUnit.MILLISECONDS);
    pc.asked = nanos.getAsLong();
    return order;
  }

  /** PC: 한 일과 지금 화면. 기다리던 일이 아니면 버린다. */
  boolean answer(long user, String key, String id, Seen seen) {
    var desk = desks.get(user);
    var pc = desk == null ? null : desk.pcs.get(key);
    if (pc == null) return false;
    pc.asked = nanos.getAsLong();
    var waiting = desk.waiting;
    return waiting != null && id != null && id.equals(desk.waitingId) && waiting.complete(seen);
  }

  /**
   * AI: 동작을 시키고 결과를 기다린다. 앞서 시킨 일이 아직이면 새 일은 하지 않고 그 결과를 기다린다.
   *
   * <p>PC가 여러 대 켜져 있으면 number번 PC에, number가 0이면 앞서 고른 PC나 방금 켠 PC에 시키고 몇 번 PC였는지 함께 알린다.
   *
   * <p>앞선 일을 다른 비서가 시켰으면 그 결과를 넘겨받지 않고, 끝나기를 기다렸다가 자기 일을 한다.
   */
  public Seen ask(long user, int number, Object steps, boolean picture, String from, Duration wait) {
    var desk = desks.get(user);
    if (desk == null) return only("NOT_CONNECTED");
    if (!othersDone(desk, from, wait)) return only("WORKING");
    CompletableFuture<Seen> waiting;
    boolean earlier;
    Pc pc;
    int on;
    synchronized (desk) {
      long now = nanos.getAsLong();
      // 일을 맡은 PC는 그동안 새로 묻지 않는다. 끝내지 못하고 꺼졌으면 2분 뒤 자리를 비운다.
      if (desk.waiting != null && now - desk.waitingPc.asked > Duration.ofMinutes(2).toNanos()) {
        desk.waitingPc.orders.clear();
        desk.waiting = null;
      }
      earlier = desk.waiting != null;
      var present = desk.pcs.values().stream().filter(one -> now - one.asked <= PRESENT.toNanos()).toList();
      if (!earlier) {
        if (number > 0) desk.chosen = present.stream().filter(one -> one.number == number).findFirst().orElse(null);
        else if (!present.contains(desk.chosen)) desk.chosen = present.stream().max(Comparator.comparingLong(one -> one.since)).orElse(null);
        if (desk.chosen == null) return only("NOT_CONNECTED");
        desk.waitingPc = desk.chosen;
        desk.waitingId = UUID.randomUUID().toString();
        desk.waitingFrom = from;
        desk.waiting = new CompletableFuture<>();
        desk.waitingPc.orders.clear();
        desk.waitingPc.orders.add(new Order(desk.waitingId, steps, picture, from));
      }
      waiting = desk.waiting;
      pc = desk.waitingPc;
      on = present.contains(pc) ? present.size() : present.size() + 1;
    }
    try {
      var seen = waiting.get(wait.toMillis(), TimeUnit.MILLISECONDS);
      synchronized (desk) {
        if (desk.waiting == waiting) desk.waiting = null;
      }
      if (!earlier && on < 2) return seen;
      var report = new LinkedHashMap<>(seen.report());
      if (earlier) report.put("earlier", true);
      if (on > 1) {
        report.put("pc", pc.number);
        report.put("pcsOn", on);
      }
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
    if (nanos.getAsLong() - desk.waitingPc.asked > Duration.ofMinutes(2).toNanos()) return true;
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
