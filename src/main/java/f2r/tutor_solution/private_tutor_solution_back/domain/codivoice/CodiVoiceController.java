package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 코디 앱 목소리(TTS)와 전화 비서 통화 요약 카드. */
@RestController
@RequestMapping("/api/codi")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class CodiVoiceController {
  private final CodiVoiceTts tts;
  private final CodiCallSummaryRepository calls;
  private final CodiAppAccess access;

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

  /** 무료 목소리(Supertonic)는 wav, ElevenLabs(시연 모드)는 mp3다. 파일 머리(RIFF)로 구분한다. */
  static String audioType(byte[] audio) {
    boolean wav = audio != null && audio.length >= 4
        && audio[0] == 'R' && audio[1] == 'I' && audio[2] == 'F' && audio[3] == 'F';
    return wav ? "audio/wav" : "audio/mpeg";
  }

  @GetMapping("/calls")
  @PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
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
