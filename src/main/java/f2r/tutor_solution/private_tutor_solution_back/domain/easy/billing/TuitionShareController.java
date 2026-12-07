package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
@RequiredArgsConstructor
public class TuitionShareController {
  private final TuitionSharePage page;
  private final McpOAuth oauth;

  private final CodiDemoTuition demo;

  @Value("${app.kakao.share.javascript-key:}")
  private String kakaoKey;

  @GetMapping("/easy/billing/demo/{id}")
  public String demo(@PathVariable long id, @AuthenticationPrincipal AuthenticatedPrincipal principal,
      Model model, HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
    response.setHeader("Referrer-Policy", "no-referrer");
    model.addAttribute("rows", java.util.List.of(demo.share(principal, id)));
    model.addAttribute("demo", true);
    model.addAttribute("baseUrl", oauth.base());
    model.addAttribute("kakaoKey", kakaoKey.strip());
    return "easy/billing_send";
  }

  @GetMapping("/easy/billing/send/{batchId}")
  public String send(
      @PathVariable String batchId,
      @AuthenticationPrincipal AuthenticatedPrincipal principal,
      Model model,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
    response.setHeader("Referrer-Policy", "no-referrer");
    model.addAttribute("rows", page.rows(principal, batchId));
    model.addAttribute("baseUrl", oauth.base());
    model.addAttribute("kakaoKey", kakaoKey.strip());
    return "easy/billing_send";
  }
}
