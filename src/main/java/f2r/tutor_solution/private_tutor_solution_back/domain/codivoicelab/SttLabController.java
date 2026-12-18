package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivoice.CodiDictation;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * 「받아쓰기 비교」 시험 화면(/codi/voice-lab/stt)과 API. 음성 대화 시험과 같은 사람(학원 원장·관리자)만 쓴다.
 * 녹음은 메모리에서만 엔진들에 보내고 저장하지 않는다. 「이게 제일 정확해요」는 엔진·초·글자 수만 서버 로그 한 줄로 남긴다.
 */
@Controller
class SttLabController {
  static final String API = DuplexVoiceLabController.API + "/stt";
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(SttLabController.class);

  private final CodiAppAccess access;
  private final SttCompare compare;

  SttLabController(CodiAppAccess access, SttCompare compare) {
    this.access = access;
    this.compare = compare;
  }

  /** 「이게 제일 정확해요」: 고른 엔진 id·걸린 초·글자 수. 글은 받지 않는다. */
  record Vote(String engine, Double seconds, Integer chars, Integer candidates) {}

  @GetMapping("/codi/voice-lab/stt")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response, Model model) {
    response.setHeader("Cache-Control", "no-store");
    if (!DuplexVoiceLabController.allowed(access, principal)) return "redirect:/codi";
    model.addAttribute("engineCount", compare.availableCount());
    return "codi_stt_lab";
  }

  /** 녹음 한 번(audio/*, 8MB까지)을 모든 엔진으로 동시에 받아쓴다. */
  @PostMapping(value = API, consumes = "audio/*", produces = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  ResponseEntity<List<SttCompare.Result>> transcribe(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletRequest request) throws IOException {
    requireAllowed(principal);
    CodiDictation.fileName(request.getContentType()); // 받는 형식이 아니면 415
    if (request.getContentLengthLong() > SttCompare.MAX_BYTES) throw tooLarge();
    byte[] audio = request.getInputStream().readNBytes(SttCompare.MAX_BYTES + 1);
    if (audio.length > SttCompare.MAX_BYTES) throw tooLarge();
    if (audio.length == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "녹음이 비어 있습니다.");
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(compare.compare(audio, request.getContentType()));
  }

  @PostMapping(value = API + "/votes", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void vote(@AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestBody Vote vote) {
    requireAllowed(principal);
    if (vote == null || !compare.engineIds().contains(vote.engine())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    LOG.info(line(vote));
  }

  /** 로그 한 줄: 엔진 id(알려진 것만)·초(0~600)·글자 수(0~100000)·후보 수(0~10). */
  static String line(Vote v) {
    double seconds = v.seconds() == null ? 0 : Math.max(0, Math.min(600, v.seconds()));
    return "Codi stt vote engine=" + v.engine() + " seconds=" + Math.round(seconds * 100) / 100.0
        + " chars=" + clamp(v.chars(), 100_000) + " candidates=" + clamp(v.candidates(), 10);
  }

  private static int clamp(Integer value, int max) {
    return value == null ? 0 : Math.max(0, Math.min(max, value));
  }

  private static ResponseStatusException tooLarge() {
    return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "녹음은 1분(8MB)까지 비교할 수 있습니다.");
  }

  private void requireAllowed(AuthenticatedPrincipal principal) {
    if (!DuplexVoiceLabController.allowed(access, principal)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
  }
}
