package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 「코디 금고」 화면(/codi/settings). 대화 기억은 /codi/memories 「코디 기억 설정」이 따로 맡는다. */
@Controller
class CodiSettingsPageController {
  private final CodiAppAccess access;

  CodiSettingsPageController(CodiAppAccess access) {
    this.access = access;
  }

  @GetMapping("/codi/settings")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response, org.springframework.ui.Model model) {
    response.setHeader("Cache-Control", "no-store");
    try {
      model.addAttribute("lgPilot", f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ.pilotAcademy(access.requireAcademy(principal)));
      // 「열쇠 한곳」의 서버 열쇠 줄은 관리자에게만 보인다(API도 관리자만).
      model.addAttribute("serviceKeysAdmin", "ADMIN".equals(principal.role()));
    } catch (AccessDeniedException e) {
      return "redirect:/codi";
    }
    return "codi_settings";
  }
}
