package f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PortalLink;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.util.Map;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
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
 * 코디 대화 화면(코디 앱 WebView)이 여는 {@code wss://…/ws/codi-browser}. 화면은 서버 명령을 받아 앱의 CodiBrowser 플러그인(앱 안 브라우저)에
 * 넘기고 답을 돌려준다. 사용자는 로그인 쿠키(JWT)로만 정하고, 다른 사이트가 쿠키로 붙지 못하게 같은 Origin만 받는다.
 */
@Configuration
@EnableWebSocket
class BrowserSocket implements WebSocketConfigurer {
  static final String PATH = "/ws/codi-browser";
  static final String USER = "codiBrowserUser";
  /** 화면 사진(base64 JPEG)이 한 글에 오므로 넉넉히. */
  static final int MAX_TEXT = 16 * 1024 * 1024;

  private final Handshake handshake;
  private final Handler handler;

  BrowserSocket(Handshake handshake, Handler handler) {
    this.handshake = handshake;
    this.handler = handler;
  }

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(handler, PATH).addInterceptors(handshake);
  }

  /** Origin 머리글의 호스트가 요청 호스트와 같은가. 브라우저는 WebSocket에 늘 Origin을 싣는다. */
  static boolean sameOrigin(String origin, String requestHost) {
    if (origin == null || origin.isBlank() || requestHost == null) return false;
    try {
      String host = URI.create(origin).getHost();
      return host != null && host.equalsIgnoreCase(requestHost);
    } catch (RuntimeException malformed) {
      return false;
    }
  }

  @Component
  static class Handshake implements HandshakeInterceptor {
    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
        Map<String, Object> attributes) {
      if (!sameOrigin(request.getHeaders().getOrigin(), request.getURI().getHost())) {
        response.setStatusCode(HttpStatus.FORBIDDEN);
        return false;
      }
      var auth = SecurityContextHolder.getContext().getAuthentication();
      if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedPrincipal principal) || principal.userId() == null) {
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
      }
      attributes.put(USER, principal.userId());
      return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
        Exception exception) {
      // no-op
    }
  }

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

  @Component
  static class Handler extends TextWebSocketHandler {
    private static final String LINK = "codiBrowserLink";
    private final BrowserLinks links;

    Handler(BrowserLinks links) {
      this.links = links;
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
      links.open(user, link);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
      if (session.getAttributes().get(USER) instanceof Long user && session.getAttributes().get(LINK) instanceof PortalLink link)
        links.message(user, link, message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
      if (session.getAttributes().get(USER) instanceof Long user && session.getAttributes().get(LINK) instanceof PortalLink link)
        links.closed(user, link);
    }
  }
}
