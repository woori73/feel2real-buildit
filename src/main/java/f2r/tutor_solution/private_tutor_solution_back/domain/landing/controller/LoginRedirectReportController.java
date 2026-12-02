package f2r.tutor_solution.private_tutor_solution_back.domain.landing.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.LoginRedirectCounts;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
class LoginRedirectReportController {
  private final LoginRedirectCounts counts;

  LoginRedirectReportController(LoginRedirectCounts counts) {
    this.counts = counts;
  }

  @GetMapping("/admin/home-access")
  String report(Model model) {
    model.addAttribute("routes", counts.counts().entrySet().stream()
        .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
        .toList());
    return "admin/home_access";
  }

  @ResponseBody
  @GetMapping("/api/admin/home-access/redirects")
  ResponseEntity<Map<String, Long>> redirects() {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(counts.counts());
  }
}
