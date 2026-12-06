package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
class CodiAppPageController {
  private final CodiAppAccess access;
  private final CodiFirstSetup setup;

  @GetMapping("/codi")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response,
      @CookieValue(name="codi_setup_later", defaultValue="") String later, Model model) {
    response.setHeader("Cache-Control", "no-store");
    Long academy = access.enabledAcademy(principal);
    if (academy == null) return "codi_start";
    var progress = setup.progress(principal.forCodiAcademy(academy));
    model.addAttribute("setupCount", progress.count());
    return progress.ready() || later.equals(principal.userId() + "-" + academy) ? "codi_chat" : "codi_setup";
  }

  @GetMapping("/codi/setup")
  String setup(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    access.requireAcademy(principal);
    return "codi_setup";
  }
}
