package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.BinaryWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * {@code /ws/codi-meetings?m=만남ID&t=참여자토큰} — 참여자 브라우저가 자기 마이크 소리(PCM 16kHz mono s16le)를 보낸다.
 * 서버가 AWS Transcribe(ko-KR)로 받아써서 확정 문장만 DB에 저장하고, 같은 문장을 그 브라우저에 돌려준다(화면 표시용).
 * 두 사람 모두 동의한 만남(RECORDING)이 아니면 연결을 받지 않는다.
 */
@Slf4j
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class CodiMeetingAudioSocket extends BinaryWebSocketHandler implements WebSocketConfigurer {
  private final CodiMeetingService meetings;
  private final MeetingTranscriber transcriber;
  private final Map<String, MeetingTranscriber.Session> streams = new ConcurrentHashMap<>();

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    registry.addHandler(this, "/ws/codi-meetings");
  }

  @Override
  public void afterConnectionEstablished(WebSocketSession ws) throws Exception {
    var q = query(ws.getUri());
    CodiMeetingService.Access access;
    try {
      access = meetings.byToken(q.get("m"), q.get("t"));
    } catch (RuntimeException e) {
      ws.close(CloseStatus.POLICY_VIOLATION.withReason("not found"));
      return;
    }
    if (!access.meeting().recordingAllowed() || !transcriber.available()) {
      ws.close(CloseStatus.POLICY_VIOLATION.withReason("not recording"));
      return;
    }
    String meetingId = access.meeting().getId();
    var role = access.role();
    streams.put(ws.getId(), transcriber.open(text -> {
      meetings.append(meetingId, role, text);
      send(ws, text);
    }, error -> {
      log.warn("Transcribe stream ended with error for meeting {}: {}", meetingId, error.getMessage());
      closeQuietly(ws);
    }));
  }

  @Override
  protected void handleBinaryMessage(WebSocketSession ws, BinaryMessage message) {
    var stream = streams.get(ws.getId());
    if (stream == null) return;
    var buffer = message.getPayload();
    byte[] pcm = new byte[buffer.remaining()];
    buffer.get(pcm);
    stream.send(pcm);
  }

  @Override
  public void afterConnectionClosed(WebSocketSession ws, CloseStatus status) {
    var stream = streams.remove(ws.getId());
    if (stream != null) stream.close();
  }

  private static void send(WebSocketSession ws, String text) {
    try {
      synchronized (ws) {
        if (ws.isOpen()) ws.sendMessage(new TextMessage(text));
      }
    } catch (Exception ignored) {
      // 화면 표시용이라 실패해도 저장에는 영향 없음
    }
  }

  private static void closeQuietly(WebSocketSession ws) {
    try {
      ws.close(CloseStatus.SERVER_ERROR);
    } catch (Exception ignored) {
      // already closed
    }
  }

  static Map<String, String> query(URI uri) {
    if (uri == null) return Map.of();
    return UriComponentsBuilder.fromUri(uri).build().getQueryParams().toSingleValueMap();
  }
}
