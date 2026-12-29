package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.chat;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.Draining;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.lead.EachServer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

/**
 * NewStart 회원 채팅 세션 registry + broadcast. 공용방 1개이므로 세션 목록 전체에
 * 같은 이벤트를 보내는 가장 단순한 구조다.
 *
 * <p>전송 실패 세션은 조용히 registry에서 제거한다(죽은 세션이 브로드캐스트를 막지 않게).
 * 반대 방향으로, broadcast 실패가 메시지 저장을 되돌리지 않는다 — 저장은 service가 먼저 끝낸다.
 */
@Slf4j
@Component
public class NewStartChatBroadcaster {

  private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
  /** 살아 있는지 묻고 아직 답을 못 받은 연결. */
  private final Set<String> waiting = ConcurrentHashMap.newKeySet();
  private final ObjectMapper objectMapper = new ObjectMapper();

  public void register(WebSocketSession session) {
    sessions.put(session.getId(), session);
  }

  public void unregister(WebSocketSession session) {
    WebSocketSession removed = sessions.remove(session.getId());
    waiting.remove(session.getId());
    if (removed != null && removed.isOpen()) {
      try {
        removed.close();
      } catch (IOException ignored) {
        // 이미 닫힌 세션 정리 실패는 무시한다.
      }
    }
  }

  /** 특정 세션(주로 전송자 본인)에 단건 이벤트를 보낸다 — 오류 응답 등. */
  public void sendJson(WebSocketSession session, Object payload) {
    String json = toJson(payload);
    if (json == null) {
      return;
    }
    send(session, new TextMessage(json));
  }

  /** 방 전체에 이벤트를 JSON으로 보낸다. 직렬화 실패는 조용히 버린다(로그만). */
  public void broadcast(Object payload) {
    String json = toJson(payload);
    if (json == null) {
      return;
    }
    sessions.values().forEach(session -> send(session, new TextMessage(json)));
  }

  /** 지금 들어와 있는 회원 수를 방 전체에 알린다(원장 지시 2026-12-27 「숫자만 만들기」). 누구인지는 보내지 않는다. */
  public void announceOnline() {
    broadcast(Map.of("type", "online", "count", onlineCount()));
  }

  /** 한 회원이 휴대폰과 PC로 함께 들어와도 한 명으로 센다. */
  int onlineCount() {
    return (int) sessions.values().stream().filter(WebSocketSession::isOpen)
        .map(s -> s.getAttributes().get(NewStartChatHandshakeInterceptor.CHAT_PRINCIPAL_ATTR))
        .filter(JwtTokenProvider.AuthenticatedPrincipal.class::isInstance)
        .map(p -> ((JwtTokenProvider.AuthenticatedPrincipal) p).userId()).distinct().count();
  }

  /** 살아 있다는 답(pong)을 받았다. */
  void alive(WebSocketSession session) {
    waiting.remove(session.getId());
  }

  /**
   * 25초마다 살아 있는지 묻고, 지난번 물음에 답이 없던 연결은 뺀다. 휴대폰이 꺼지거나 통신이 끊기면 닫힘 신호가 오지 않아
   * 나간 사람이 계속 세어지기 때문이다. 새 숫자도 함께 알린다.
   */
  @EachServer
  @Scheduled(fixedDelay = 25_000)
  void checkAlive() {
    if (sessions.isEmpty()) return;
    for (WebSocketSession session : sessions.values()) {
      if (!waiting.add(session.getId())) {
        unregister(session);
        continue;
      }
      send(session, new PingMessage());
    }
    announceOnline();
  }

  /** 새 서버로 옮기는 중이면 연결을 닫아 화면이 새 서버에 다시 붙게 한다. */
  @EventListener(Draining.Started.class)
  void moveAway() {
    sessions.values().forEach(this::unregister);
  }

  public int sessionCount() {
    return sessions.size();
  }

  private void send(WebSocketSession session, WebSocketMessage<?> message) {
    if (!session.isOpen()) {
      sessions.remove(session.getId());
      waiting.remove(session.getId());
      return;
    }
    try {
      // sendMessage는 동시 호출 시 스레드 안전하지 않다 — 세션 단위로 직렬화한다.
      synchronized (session) {
        session.sendMessage(message);
      }
    } catch (IOException | IllegalStateException e) {
      log.debug("newstart chat broadcast skip session {}", session.getId());
      unregister(session);
    }
  }

  private String toJson(Object payload) {
    try {
      return objectMapper.writeValueAsString(payload);
    } catch (JsonProcessingException e) {
      log.warn("newstart chat event 직렬화 실패", e);
      return null;
    }
  }
}
