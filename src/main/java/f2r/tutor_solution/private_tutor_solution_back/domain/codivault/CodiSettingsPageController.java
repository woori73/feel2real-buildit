package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 「코디 기억 설정」 화면. 지금은 금고 칸만 있고, 기억 항목은 같은 화면에 이어 붙인다. */
@Controller
class CodiSettingsPageController {
  private final CodiAppAccess access;

  CodiSettingsPageController(CodiAppAccess access) {
    this.access = access;
  }

  @GetMapping("/codi/settings")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    try {
      access.requireAcademy(principal);
    } catch (AccessDeniedException e) {
      return "redirect:/codi";
    }
    return "codi_settings";
  }
}
