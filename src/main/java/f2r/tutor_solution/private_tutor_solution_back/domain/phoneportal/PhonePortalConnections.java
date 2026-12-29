package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.Draining;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.EachServer;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 사용자별 살아 있는 휴대폰 연결. 사용자 한 명에 연결 하나(새 연결이 오면 예전 연결을 닫는다), 서버 전체 상한은 설정값.
 *
 * <p>연결마다 스레드를 붙잡지 않는다. 명령은 id를 붙여 보내고 답은 같은 id의 CompletableFuture로 받는다.
 * 다른 사용자의 연결은 사용자 id로만 찾으므로 섞이지 않는다.
 */
@Slf4j
@Component
public class PhonePortalConnections {
  /** 휴대폰이 꺼졌거나 연결되지 않았다. */
  public static final class Offline extends RuntimeException {
    Offline() {
      super("phone_offline");
    }
  }

  /** 휴대폰이 명령을 거절했다(접근성 꺼짐·화면 캡처 막힘 등). */
  public static final class Refused extends RuntimeException {
    Refused(String message) {
      super(message);
    }
  }

  private org.springframework.context.ApplicationEventPublisher events;

  /** 비서 알림을 넘길 곳(없으면 알림은 버린다). */
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  void setEvents(org.springframework.context.ApplicationEventPublisher events) {
    this.events = events;
  }

  static final int CLOSE_REPLACED = 4000;
  static final int CLOSE_REVOKED = 4001;
  static final int CLOSE_FULL = 1013;

  private final class Link {
    final long userId;
    final PortalLink portal;
    final Map<String, CompletableFuture<JsonNode>> pending = new ConcurrentHashMap<>();
    volatile Instant touched;
    volatile Instant written;

    Link(long userId, PortalLink portal, Instant now) {
      this.userId = userId;
      this.portal = portal;
      this.touched = now;
      this.written = now;
    }

    void fail(RuntimeException reason) {
      pending.values().forEach(f -> f.completeExceptionally(reason));
      pending.clear();
    }
  }

  private final Map<Long, Link> links = new ConcurrentHashMap<>();
  private final PhonePortalStore store;
  private final InstantSource clock;
  private final int maxConnections;
  private final Duration commandTimeout;
  /** 읽기 명령을 보내는 도중 도우미가 다시 붙어(새 연결이 예전 연결을 바꿈) 끊겼을 때, 새 연결을 이만큼 기다려 한 번 더 보낸다. */
  private final Duration reconnectRetry;

  PhonePortalConnections(PhonePortalStore store, InstantSource clock, int maxConnections, long commandTimeoutSeconds) {
    this(store, clock, maxConnections, commandTimeoutSeconds, 10);
  }

  @org.springframework.beans.factory.annotation.Autowired
  PhonePortalConnections(PhonePortalStore store, InstantSource clock,
      @Value("${codi.phone-portal.max-connections:2000}") int maxConnections,
      @Value("${codi.phone-portal.command-timeout-seconds:20}") long commandTimeoutSeconds,
      @Value("${codi.phone-portal.reconnect-retry-seconds:10}") long reconnectRetrySeconds) {
    this.store = store;
    this.clock = clock;
    this.maxConnections = maxConnections;
    this.commandTimeout = Duration.ofSeconds(commandTimeoutSeconds);
    this.reconnectRetry = Duration.ofSeconds(Math.max(0, reconnectRetrySeconds));
  }

  /** 새 연결을 받을 자리가 있는가. 같은 사용자의 다시 연결은 자리를 하나 바꿀 뿐이라 늘 받는다. */
  public boolean hasRoom(long userId) {
    return links.containsKey(userId) || links.size() < maxConnections;
  }

  /** 연결을 등록한다. 자리가 없으면 false. 같은 사용자의 예전 연결은 닫는다. */
  public boolean open(long userId, PortalLink portal) {
    if (!hasRoom(userId)) return false;
    var now = clock.instant();
    var previous = links.put(userId, new Link(userId, portal, now));
    if (previous != null && previous.portal != portal) {
      previous.fail(new Offline());
      previous.portal.close(CLOSE_REPLACED, "replaced");
    }
    touch(userId, now);
    return true;
  }

  public void closed(long userId, PortalLink portal) {
    var link = links.get(userId);
    if (link != null && link.portal == portal && links.remove(userId, link)) {
      link.fail(new Offline());
      touch(userId, clock.instant());
    }
  }

  /** 휴대폰에서 온 글. 기다리던 답이면 그 명령을 끝낸다. 알림(events/device)과 모르는 답은 버린다(저장하지 않음). */
  public void message(long userId, PortalLink portal, String text) {
    var link = links.get(userId);
    if (link == null || link.portal != portal) return;
    link.touched = clock.instant();
    var notice = PortalProtocol.notice(text);
    if (notice.isPresent()) {
      if (events != null) events.publishEvent(new PhoneNotice(userId, notice.get()));
      return;
    }
    PortalProtocol.decode(text).ifPresent(reply -> {
      var future = link.pending.remove(reply.id());
      if (future == null) return;
      if (reply.ok()) future.complete(reply.result());
      else future.completeExceptionally(new Refused(reply.error()));
    });
  }

  public boolean online(long userId) {
    return links.containsKey(userId);
  }

  /**
   * 연결이 잠깐 끊긴 휴대폰(서버 재시작·배포 직후 등)이 다시 붙기를 wait까지 기다린다. 그 안에 붙으면 true.
   * 「코디 도우미」는 끊기면 스스로 다시 붙으므로, 바로 연결 카드를 띄우지 않고 이만큼 먼저 기다린다.
   */
  public boolean awaitOnline(long userId, Duration wait) {
    if (online(userId)) return true;
    long until = System.nanoTime() + Math.max(0, wait.toNanos());
    while (System.nanoTime() < until) {
      try {
        Thread.sleep(Math.min(250, Math.max(1, (until - System.nanoTime()) / 1_000_000)));
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        return online(userId);
      }
      if (online(userId)) return true;
    }
    return online(userId);
  }

  public int size() {
    return links.size();
  }

  /** 명령을 보내고 답을 기다린다(이 사용자 휴대폰에만). */
  public JsonNode call(long userId, PortalProtocol.Command command) {
    return call(userId, command, commandTimeout);
  }

  /**
   * 짧게만 기다리는 명령(상태 확인처럼 화면이 기다리는 것). 보내는 도중 연결이 바뀌거나 닫혀 끊긴 읽기 명령(state·screenshot·
   * codi/a11y·packages)은 도우미가 다시 붙기를 reconnectRetry만큼 기다려 새 연결로 한 번 더 보낸다(2026-12-13 실사용: 연결됨인데
   * 「연결 카드를 눌러 주세요」). 누르기·입력 같은 동작은 다시 보내지 않는다(이미 했을 수 있다). 처음부터 연결이 없으면 바로 Offline.
   */
  public JsonNode call(long userId, PortalProtocol.Command command, Duration timeout) {
    var link = links.get(userId);
    if (link == null) throw new Offline();
    try {
      return send(link, command, timeout);
    } catch (Offline dropped) {
      if (!PortalProtocol.readOnly(command) || reconnectRetry.isZero() || !awaitOnline(userId, reconnectRetry)) throw dropped;
      var again = links.get(userId);
      if (again == null || again == link) throw dropped;
      log.info("phone portal call retried after reconnect user={} method={}", userId, command.method());
      return send(again, command, timeout);
    }
  }

  private JsonNode send(Link link, PortalProtocol.Command command, Duration timeout) {
    String id = UUID.randomUUID().toString();
    var future = new CompletableFuture<JsonNode>();
    link.pending.put(id, future);
    try {
      link.portal.send(PortalProtocol.encode(id, command));
      return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
    } catch (IOException failed) {
      // 보내는 사이 새 연결로 바뀐 예전 연결: 끊김으로 알린다(읽기 명령이면 새 연결로 다시 보낸다).
      if (links.get(link.userId) != link) throw new Offline();
      throw new Refused("phone_no_answer");
    } catch (TimeoutException failed) {
      throw new Refused("phone_no_answer");
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new Refused("interrupted");
    } catch (ExecutionException failed) {
      if (failed.getCause() instanceof RuntimeException runtime) throw runtime;
      throw new Refused("phone_error");
    } finally {
      link.pending.remove(id);
    }
  }

  /** 열쇠를 끊거나 스위치를 끈 사용자의 연결을 바로 닫는다. */
  public void disconnect(long userId) {
    var link = links.remove(userId);
    if (link == null) return;
    link.fail(new Offline());
    link.portal.close(CLOSE_REVOKED, "revoked");
  }

  public void disconnectAll() {
    links.keySet().forEach(this::disconnect);
  }

  /** 30초마다 ping: 끊긴 연결을 일찍 알아채고 중간 장비의 무활동 끊김을 막는다. 마지막 접속 시각은 연결마다 5분에 한 번만 쓴다. */
  @EachServer
  @Scheduled(fixedDelayString = "${codi.phone-portal.ping-ms:30000}")
  void ping() {
    var now = clock.instant();
    links.values().forEach(link -> {
      try {
        link.portal.ping();
      } catch (IOException | RuntimeException failed) {
        closed(link.userId, link.portal);
        return;
      }
      if (!link.written.isAfter(now.minusSeconds(300))) {
        link.written = now;
        touch(link.userId, now);
      }
    });
  }

  /** 새 서버로 옮기는 중이면 연결을 닫아 휴대폰이 새 서버에 다시 붙게 한다(서버가 다시 켜질 때와 같은 닫힘). */
  @EventListener(Draining.Started.class)
  void moveAway() {
    links.values().forEach(link -> link.portal.close(1001, "server moving"));
  }

  private void touch(long userId, Instant now) {
    try {
      store.touch(userId, now);
    } catch (RuntimeException failed) {
      log.debug("phone portal last-seen update failed type={}", failed.getClass().getSimpleName());
    }
  }
}
