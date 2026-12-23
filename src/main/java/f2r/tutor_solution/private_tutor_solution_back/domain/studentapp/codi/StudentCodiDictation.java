package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 학생이 말한 소리를 글로 바꾼다. 아이폰·아이패드 홈 화면 앱은 브라우저 음성 인식이 막혀 있어 녹음을 보낸다. 녹음은 저장하지 않는다. */
@RestController
@RequestMapping("/api/naesintest/app/codi")
public class StudentCodiDictation {
  /** 화면이 1분에서 멈추므로 넉넉한 크기. */
  static final int MAX_BYTES = 10 * 1024 * 1024;
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(StudentCodiDictation.class);

  private final StudentCodiService codi;
  private final CodiDictation dictation;

  public StudentCodiDictation(StudentCodiService codi, CodiDictation dictation) {
    this.codi = codi;
    this.dictation = dictation;
  }

  @PostMapping(value = "/dictation", consumes = "audio/*", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<Map<String, String>> dictation(@AuthenticationPrincipal AuthenticatedPrincipal p,
      HttpServletRequest request) throws IOException {
    codi.checkLimits(codi.consentedMe(p));
    byte[] audio = request.getInputStream().readNBytes(MAX_BYTES + 1);
    if (audio.length > MAX_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "말이 너무 길어. 조금 짧게 말해 줘.");
    try {
      String text = dictation.transcribe(audio, request.getContentType());
      LOG.info("Student dictation bytes={} outcome={}", audio.length, text.isEmpty() ? "empty" : "ok");
      return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(Map.of("text", text));
    } catch (RuntimeException failure) {
      // 말한 내용은 남기지 않고 크기와 실패 종류만.
      LOG.warn("Student dictation bytes={} outcome={}", audio.length, failure instanceof ResponseStatusException s
          ? "http_" + s.getStatusCode().value() : failure.getClass().getSimpleName());
      throw failure;
    }
  }
}
