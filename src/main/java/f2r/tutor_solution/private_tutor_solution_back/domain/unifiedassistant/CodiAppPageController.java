package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
class CodiAppPageController {
  private final CodiAppAccess access;

  @org.springframework.beans.factory.annotation.Value("${buildit.lesson-summary.enabled:false}") boolean lessonEnabled;

  @org.springframework.web.bind.annotation.ModelAttribute("lessonRecordingEnabled")
  boolean lessonRecordingEnabled() { return lessonEnabled; }

  @GetMapping("/codi")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return access.enabledAcademy(principal) == null ? "codi_start" : "codi_chat";
  }
}
