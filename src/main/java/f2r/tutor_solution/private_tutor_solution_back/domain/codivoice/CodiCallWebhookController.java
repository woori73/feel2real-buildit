package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** ElevenLabs 전화 비서 통화 종료(post-call) webhook 수신. 로그인 없이 열고 서명으로 검증한다. */
@RestController
@RequiredArgsConstructor
class CodiCallWebhookController {
  private final CodiCallWebhook webhook;

  @PostMapping("/internal/elevenlabs/post-call")
  Map<String, String> receive(@RequestHeader(value = "ElevenLabs-Signature", required = false) String signature,
      HttpServletRequest request) throws IOException {
    if (request.getContentLengthLong() > CodiCallWebhook.MAX_BODY) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
    byte[] body = request.getInputStream().readNBytes(CodiCallWebhook.MAX_BODY + 1);
    return Map.of("result", webhook.receive(signature, body).name());
  }
}
