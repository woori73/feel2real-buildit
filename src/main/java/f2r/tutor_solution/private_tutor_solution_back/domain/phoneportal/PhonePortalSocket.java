package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.PongMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/**
 * 휴대폰(Mobilerun Portal 「Reverse Connection」)이 걸어 오는 {@code wss://…/ws/phone-portal}.
 *
 * <p>로그인 쿠키가 아니라 Portal이 보내는 {@code Authorization: Bearer f2rp_…}(내 폰 연결 열쇠)로 사용자를 정한다.
 * 브라우저는 WebSocket에 Authorization 머리글을 실을 수 없으므로 웹 페이지가 남의 열쇠로 붙을 길이 없다.
 */
@Configuration
@EnableWebSocket
class PhonePortalSocket implements WebSocketConfigurer {
  static final String PATH = "/ws/phone-portal";
  static final String USER = "phonePortalUser";
  /** 화면 사진(base64 PNG)이 한 글에 오므로 글 크기 상한을 넉넉히 둔다. */
  static final int MAX_TEXT = 16 * 1024 * 1024;

  private final Handshake handshake;
  private final Handler handler;

  PhonePortalSocket(Handshake handshake, Handler handler) {
    this.handshake = handshake;
    this.handler = handler;
  }

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(handler, PATH).addInterceptors(handshake);
  }

  @Slf4j
  @Component
  static class Handshake implements HandshakeInterceptor {
    private final PhonePortalAccess access;
    private final PhonePortalConnections connections;

    Handshake(PhonePortalAccess access, PhonePortalConnections connections) {
      this.access = access;
      this.connections = connections;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
        Map<String, Object> attributes) {
      var user = access.authenticate(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
      if (user.isEmpty()) {
        // 열쇠 글은 남기지 않는다. 운영 진단(diagnose-f2r-app)이 이 줄로 「새 열쇠 때문에 끊긴 도우미」를 찾는다.
        log.warn("phone portal handshake rejected status=401 reason=unknown_revoked_or_switched_off_key");
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
      }
      if (!connections.hasRoom(user.get())) {
        response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        return false;
      }
      attributes.put(USER, user.get());
      return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
        Exception exception) {
      // no-op
    }
  }

  /** Spring WebSocket 세션을 PortalLink로 감싼다. 보내기는 여러 스레드에서 와도 안전하게 줄 세운다. */
  static final class SessionLink implements PortalLink {
    private final WebSocketSession session;

    SessionLink(WebSocketSession session) {
      this.session = new ConcurrentWebSocketSessionDecorator(session, 10_000, 4 * 1024 * 1024);
    }

    @Override
    public void send(String text) throws IOException {
      session.sendMessage(new TextMessage(text));
    }

    @Override
    public void ping() throws IOException {
      session.sendMessage(new PingMessage(ByteBuffer.allocate(0)));
    }

    @Override
    public void close(int code, String reason) {
      try {
        session.close(new CloseStatus(code, reason));
      } catch (IOException | RuntimeException ignored) {
        // 이미 닫힌 연결
      }
    }
  }

  @Slf4j
  @Component
  static class Handler extends TextWebSocketHandler {
    private static final String LINK = "phonePortalLink";
    private final PhonePortalConnections connections;

    Handler(PhonePortalConnections connections) {
      this.connections = connections;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws IOException {
      if (!(session.getAttributes().get(USER) instanceof Long user)) {
        session.close(CloseStatus.POLICY_VIOLATION);
        return;
      }
      session.setTextMessageSizeLimit(MAX_TEXT);
      var link = new SessionLink(session);
      session.getAttributes().put(LINK, link);
      if (!connections.open(user, link)) link.close(PhonePortalConnections.CLOSE_FULL, "busy");
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
      if (session.getAttributes().get(USER) instanceof Long user && session.getAttributes().get(LINK) instanceof PortalLink link)
        connections.message(user, link, message.getPayload());
    }

    @Override
    protected void handlePongMessage(WebSocketSession session, PongMessage message) {
      // 살아 있다는 표시만. 접속 시각은 ping 주기에 기록한다.
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
      if (session.getAttributes().get(USER) instanceof Long user && session.getAttributes().get(LINK) instanceof PortalLink link)
        connections.closed(user, link);
    }
  }
}
