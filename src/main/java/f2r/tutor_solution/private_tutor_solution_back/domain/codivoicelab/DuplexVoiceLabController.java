package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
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
 * 「듀플렉스 음성 대화」 시험 화면(/codi/voice-lab)과 API. 학원 원장(코디 학원 업무가 열린 계정)과 관리자만 쓴다.
 * 시험 기록은 숫자만 서버 로그 한 줄로 남긴다(음성·자막은 서버로 오지 않는다).
 */
@Controller
class DuplexVoiceLabController {
  static final String API = "/api/dashboard/codi-agent/voice-lab";
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(DuplexVoiceLabController.class);

  private final CodiAppAccess access;
  private final DuplexVoiceSessions sessions;

  DuplexVoiceLabController(CodiAppAccess access, DuplexVoiceSessions sessions) {
    this.access = access;
    this.sessions = sessions;
  }

  record Start(DuplexVoiceSessions.Backchannel backchannel) {}

  /** 대화 한 번이 끝날 때 화면이 보내는 숫자 요약. 글·음성은 받지 않는다. */
  record Report(Integer seconds, Integer userTurns, Integer modelTurns, Integer userOverModel,
      Integer modelOverUser, Integer billedSeconds, Boolean camera, String error) {}

  @GetMapping("/codi/voice-lab")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response, Model model) {
    response.setHeader("Cache-Control", "no-store");
    if (!allowed(principal)) return "redirect:/codi";
    model.addAttribute("available", sessions.available());
    return "codi_voice_lab";
  }

  @PostMapping(value = API + "/sessions", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  ResponseEntity<DuplexVoiceSessions.Session> start(
      @AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestBody(required = false) Start start) {
    requireAllowed(principal);
    DuplexVoiceSessions.Session session = sessions.open(start == null ? null : start.backchannel());
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(session);
  }

  @PostMapping(value = API + "/reports", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void report(@AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestBody Report report) {
    requireAllowed(principal);
    LOG.info(line(report));
  }

  /** 로그 한 줄: 숫자는 0~86400으로 자르고, 오류는 고정 분류만(문장은 other). */
  static String line(Report r) {
    return "Codi duplex voice session seconds=" + num(r.seconds()) + " user_turns=" + num(r.userTurns())
        + " model_turns=" + num(r.modelTurns()) + " user_over_model=" + num(r.userOverModel())
        + " model_over_user=" + num(r.modelOverUser()) + " billed_seconds=" + num(r.billedSeconds())
        + " camera=" + Boolean.TRUE.equals(r.camera()) + " error=" + DuplexVoiceSessions.safe(r.error());
  }

  private static int num(Integer value) {
    return value == null ? 0 : Math.max(0, Math.min(86_400, value));
  }

  boolean allowed(AuthenticatedPrincipal principal) {
    return allowed(access, principal);
  }

  /** 음성 시험(대화·받아쓰기 비교)을 쓸 수 있는 사람: 관리자, 또는 코디 학원 업무가 열린 원장. */
  static boolean allowed(CodiAppAccess access, AuthenticatedPrincipal principal) {
    if (principal == null) return false;
    if ("ADMIN".equals(principal.role())) return true;
    try {
      access.requireAcademy(principal);
      return true;
    } catch (AccessDeniedException e) {
      return false;
    }
  }

  private void requireAllowed(AuthenticatedPrincipal principal) {
    if (!allowed(principal)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
  }
}
