package f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.Draining;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.EachServer;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PortalLink;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PortalProtocol;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 사용자별 「코디 앱 안 브라우저」 연결(코디 대화 화면이 연 {@code /ws/codi-browser}). 사용자 한 명에 연결 하나(새 연결이 예전 것을 바꾼다).
 * 명령은 PortalProtocol 모양 {@code {id,method,params}}으로 보내고 같은 id의 답을 기다린다({@code PhonePortalConnections}와 같은 방식).
 */
@Component
public class BrowserLinks {
  /** 코디 앱의 브라우저가 연결되지 않았다(옛 앱·대화 화면 닫힘). */
  public static final class NotConnected extends RuntimeException {
    NotConnected() {
      super("browser_not_connected");
    }
  }

  /** 앱이 명령을 거절했거나 답하지 않았다. 이유는 메시지(browser_closed·unknown_ref·no_answer 등). */
  public static final class Refused extends RuntimeException {
    Refused(String message) {
      super(message);
    }
  }

  static final int CLOSE_REPLACED = 4000;

  private record Link(PortalLink link, Map<String, CompletableFuture<JsonNode>> pending) {
    void fail(RuntimeException reason) {
      pending.values().forEach(f -> f.completeExceptionally(reason));
      pending.clear();
    }
  }

  private final Map<Long, Link> links = new ConcurrentHashMap<>();

  public void open(long userId, PortalLink link) {
    var previous = links.put(userId, new Link(link, new ConcurrentHashMap<>()));
    if (previous != null && previous.link() != link) {
      previous.fail(new NotConnected());
      previous.link().close(CLOSE_REPLACED, "replaced");
    }
  }

  public void closed(long userId, PortalLink link) {
    var current = links.get(userId);
    if (current != null && current.link() == link && links.remove(userId, current)) current.fail(new NotConnected());
  }

  public boolean online(long userId) {
    return links.containsKey(userId);
  }

  /** 앱에서 온 답. 기다리던 명령이면 끝낸다. 모르는 글은 버린다. */
  public void message(long userId, PortalLink link, String text) {
    var current = links.get(userId);
    if (current == null || current.link() != link) return;
    PortalProtocol.decode(text).ifPresent(reply -> {
      var future = current.pending().remove(reply.id());
      if (future == null) return;
      if (reply.ok()) future.complete(reply.result());
      else future.completeExceptionally(new Refused(reply.error()));
    });
  }

  /** 이 사용자의 앱 브라우저에 명령 하나를 보내고 답을 기다린다. */
  public JsonNode call(long userId, String method, Map<String, Object> params, Duration timeout) {
    var current = links.get(userId);
    if (current == null) throw new NotConnected();
    String id = UUID.randomUUID().toString();
    var future = new CompletableFuture<JsonNode>();
    current.pending().put(id, future);
    try {
      current.link().send(PortalProtocol.encode(id, new PortalProtocol.Command(method, params)));
      return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
    } catch (IOException failed) {
      throw new NotConnected();
    } catch (TimeoutException failed) {
      throw new Refused("no_answer");
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new Refused("interrupted");
    } catch (ExecutionException failed) {
      if (failed.getCause() instanceof RuntimeException runtime) throw runtime;
      throw new Refused("browser_error");
    } finally {
      current.pending().remove(id);
    }
  }

  /** 새 서버로 옮기는 중이면 연결을 닫아 화면이 새 서버에 다시 붙게 한다. */
  @EventListener(Draining.Started.class)
  void moveAway() {
    links.values().forEach(current -> current.link().close(1001, "server moving"));
  }

  /** 30초마다 ping: 끊긴 연결을 일찍 알아챈다. */
  @EachServer
  @Scheduled(fixedDelayString = "${codi.browser.ping-ms:30000}")
  void ping() {
    links.forEach((user, current) -> {
      try {
        current.link().ping();
      } catch (IOException | RuntimeException failed) {
        closed(user, current.link());
      }
    });
  }
}
