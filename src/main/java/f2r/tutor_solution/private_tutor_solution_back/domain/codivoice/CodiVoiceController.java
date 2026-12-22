package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 코디 앱 목소리(TTS), 받아쓰기 다듬기와 전화 비서 통화 요약 카드. */
@RestController
@RequestMapping("/api/codi")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR') or @codiMemberGate.allows(principal)")
@RequiredArgsConstructor
public class CodiVoiceController {
  private final CodiVoiceTts tts;
  private final CodiCallSummaryRepository calls;
  private final CodiAppAccess access;
  private final CodiDictation dictation;

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  public record SpeakRequest(String text, String voice) {}

  @PostMapping(value = "/tts", consumes = MediaType.APPLICATION_JSON_VALUE, produces = {"audio/mpeg", "audio/wav"})
  public ResponseEntity<byte[]> speak(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody SpeakRequest body, HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    access.requireWorkspace(principal);
    byte[] audio = body == null ? tts.speak(null, null) : tts.speak(body.text(), body.voice());
    return ResponseEntity.ok().contentType(MediaType.parseMediaType(audioType(audio))).body(audio);
  }

  /** 말 한 번의 녹음(브라우저 녹음 webm·mp4·ogg 또는 WAV, 25MB까지)을 받아쓴다. 녹음은 메모리에서만 쓰고 저장하지 않는다. */
  @PostMapping(value = "/dictation", consumes = "audio/*", produces = MediaType.APPLICATION_JSON_VALUE)
  public Map<String, String> dictation(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletRequest request, HttpServletResponse response) throws IOException {
    long started = System.nanoTime();
    String type = CodiDictation.traceType(request.getContentType());
    int bytes = -1;
    try {
      requireOrigin(request, response);
      access.requireWorkspace(principal);
      if (request.getContentLengthLong() > CodiDictation.MAX_BYTES) throw tooLarge();
      byte[] audio = request.getInputStream().readNBytes(CodiDictation.MAX_BYTES + 1);
      bytes = audio.length;
      if (audio.length > CodiDictation.MAX_BYTES) throw tooLarge();
      String text = dictation.transcribe(audio, request.getContentType());
      LOG.info("Codi dictation type={} bytes={} outcome={} chars={} ms={}", type, bytes, text.isEmpty() ? "empty" : "ok",
          text.length(), (System.nanoTime() - started) / 1_000_000);
      return Map.of("text", text);
    } catch (RuntimeException failure) {
      // 받아쓰기 실패 원인 한 줄(녹음 내용·글은 남기지 않는다): 형식·크기·상태 코드만.
      String outcome = failure instanceof ResponseStatusException status ? "http_" + status.getStatusCode().value()
          : failure.getClass().getSimpleName();
      LOG.warn("Codi dictation type={} bytes={} outcome={} ms={}", type, bytes, outcome,
          (System.nanoTime() - started) / 1_000_000);
      throw failure;
    }
  }

  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiVoiceController.class);

  private static ResponseStatusException tooLarge() {
    return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "녹음은 25MB까지 받아쓸 수 있습니다.");
  }

  /** 무료 목소리(Supertonic)는 wav, ElevenLabs(시연 모드)는 mp3다. 파일 머리(RIFF)로 구분한다. */
  static String audioType(byte[] audio) {
    boolean wav = audio != null && audio.length >= 4
        && audio[0] == 'R' && audio[1] == 'I' && audio[2] == 'F' && audio[3] == 'F';
    return wav ? "audio/wav" : "audio/mpeg";
  }

  @GetMapping("/calls")
  public List<CodiCallSummary.Card> calls(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    long academy = access.requireAcademy(principal);
    return calls.findTop20ByAcademyIdOrderByReceivedAtDesc(academy).stream().map(CodiCallSummary::card).toList();
  }

  private void requireOrigin(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    String origin = request.getHeader("Origin");
    if (!origins.contains(origin == null ? "" : origin)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    }
  }
}
