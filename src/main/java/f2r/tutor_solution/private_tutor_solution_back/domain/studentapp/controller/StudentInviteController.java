package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppLoginThrottle;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.view.RedirectView;

@Controller
@RequiredArgsConstructor
public class StudentInviteController {
  private final StudentInvites invites;
  private final StudentAppLoginThrottle throttle;
  private final JwtTokenProvider tokens;
  private final JwtProperties properties;
  private final McpOAuth oauth;

  @Value("${app.kakao.share.javascript-key:}")
  private String kakaoKey;

  @GetMapping("/s/{code}")
  String open(@PathVariable String code, HttpServletResponse response, Model model) {
    privateHeaders(response);
    response.setHeader("Content-Security-Policy", "frame-ancestors 'none'; form-action 'self'");
    model.addAttribute("code", code);
    return "naesintest/invite_open";
  }

  @PostMapping("/s/{code}")
  RedirectView redeem(@PathVariable String code, HttpServletRequest request, HttpServletResponse response) {
    privateHeaders(response);
    if (!sameOrigin(request)) return redirect("/s/expired");
    var attempt = throttle.authenticate(request.getRemoteAddr(), System.currentTimeMillis(), () -> invites.redeem(code));
    if (attempt.limited()) return redirect("/s/wait");
    if (attempt.value().isEmpty()) return redirect("/s/expired");
    StudentAppController.startSession(attempt.value().orElseThrow(), tokens, properties, response);
    return redirect(StudentAppCodeService.CODI_PATH);
  }

  private boolean sameOrigin(HttpServletRequest request) {
    String site = request.getHeader("Sec-Fetch-Site");
    if (site != null) return "same-origin".equals(site);
    String origin = request.getHeader(HttpHeaders.ORIGIN);
    if (origin == null) return false;
    URI url = URI.create(request.getRequestURL().toString());
    return origin.equals(url.getScheme() + "://" + url.getAuthority()) || origin.equals(oauth.base());
  }

  @GetMapping({"/s/expired", "/s/wait"})
  String failure(HttpServletRequest request, HttpServletResponse response, Model model) {
    privateHeaders(response);
    if (request.getRequestURI().endsWith("/wait")) {
      response.setStatus(429);
      response.setHeader(HttpHeaders.RETRY_AFTER, "600");
      model.addAttribute("limited", true);
    }
    return "naesintest/invite_expired";
  }

  @GetMapping("/dashboard/student-invites/{batchId}")
  String card(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable String batchId,
      @RequestParam(defaultValue = "false") boolean notStarted, HttpServletResponse response, Model model) {
    privateHeaders(response);
    if (principal == null) {
      return "redirect:/?login=required&returnUrl=" + java.net.URLEncoder.encode(
          "/dashboard/student-invites/" + batchId, java.nio.charset.StandardCharsets.UTF_8);
    }
    model.addAttribute("card", invites.card(principal, batchId, notStarted));
    model.addAttribute("notStarted", notStarted);
    model.addAttribute("baseUrl", oauth.base());
    model.addAttribute("kakaoKey", kakaoKey.strip());
    return "naesintest/invite_card";
  }

  private static RedirectView redirect(String path) {
    var view = new RedirectView(path, true);
    view.setExposeModelAttributes(false);
    return view;
  }

  private static void privateHeaders(HttpServletResponse response) {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
    response.setHeader("X-Robots-Tag", "noindex, nofollow");
    response.setHeader("Referrer-Policy", "no-referrer");
  }
}
