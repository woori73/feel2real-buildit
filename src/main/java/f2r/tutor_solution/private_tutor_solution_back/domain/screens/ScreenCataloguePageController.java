package f2r.tutor_solution.private_tutor_solution_back.domain.screens;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 「전체 기능」 화면. 화면 목록(ScreenCatalogue)에서 로그인한 역할이 열 수 있는 화면만 묶음별로 보여 준다. */
@Controller
public class ScreenCataloguePageController {
  static final String PATH = "/dashboard/features";
  private final ScreenCatalogue catalogue;

  public ScreenCataloguePageController(ScreenCatalogue catalogue) {
    this.catalogue = catalogue;
  }

  @GetMapping(PATH)
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam(name = "q", required = false) String query, Model model) {
    String role = principal == null ? null : principal.role();
    model.addAttribute("sections", catalogue.sections(role));
    model.addAttribute("query", query == null ? "" : query.strip());
    return "dashboard_features";
  }
}
