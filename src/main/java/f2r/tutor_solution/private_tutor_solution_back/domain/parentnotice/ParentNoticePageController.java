package f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
class ParentNoticePageController {
  private final ParentNoticeService notices;

  private final ParentNoticeLinks links;

  @GetMapping("/parent-notices/read/{token}")
  String read(@org.springframework.web.bind.annotation.PathVariable String token,
      org.springframework.ui.Model model, HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
    response.setHeader("X-Robots-Tag", "noindex, nofollow, noarchive");
    response.setHeader("Referrer-Policy", "no-referrer");
    model.addAttribute("notice", links.read(token));
    return "parent_notice_read";
  }

  @GetMapping("/dashboard/parent-notices")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam(required = false) String draft, HttpServletResponse response) {
    if (draft != null) notices.requireOwnDraft(principal, draft);
    response.setHeader("Cache-Control", "private, no-store");
    return "dashboard_parent_notices";
  }
}
