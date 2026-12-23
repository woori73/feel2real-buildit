package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.config.security.StudentAppTokenFilter;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppLoginThrottle;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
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
    // 카카오톡 안 화면·크롬·삼성 인터넷·아이폰 홈 화면 앱은 로그인이 서로 따로라, 아이콘이 이 링크로 열리도록 주소 조각으로만 넘긴다(서버 로그에 남지 않음).
    return redirect(StudentAppCodeService.CODI_PATH + (separateLogin(request.getHeader(HttpHeaders.USER_AGENT)) ? "#i=" + code : ""));
  }

  /** 아이콘을 만들어 쓰는 휴대폰·태블릿인가(여럿이 쓰는 컴퓨터에는 링크를 남기지 않는다). */
  static boolean separateLogin(String userAgent) {
    return userAgent != null && (userAgent.contains("KAKAOTALK") || userAgent.contains("Android") || userAgent.contains("iPhone") || userAgent.contains("iPad")
        || (userAgent.contains("Macintosh") && userAgent.contains("Safari")));
  }

  /** 바탕화면 아이콘이 학생 링크로 열리게 하는 설치 정보. 링크가 맞는지는 알려 주지 않는다. */
  @GetMapping(value = "/s/{code:[A-Za-z0-9_-]{43}}.webmanifest", produces = "application/manifest+json")
  @ResponseBody
  Map<String, Object> manifest(@PathVariable String code, HttpServletResponse response) {
    privateHeaders(response);
    return Map.of("name", "F2R 학원 전용 코디", "short_name", "학원 코디", "start_url", "/s/" + code, "scope", "/",
        "display", "standalone", "background_color", "#F6F7F9", "theme_color", "#2D6590", "lang", "ko",
        "icons", List.of(Map.of("src", "/img/pwa/exam-192.png", "sizes", "192x192", "type", "image/png"),
            Map.of("src", "/img/pwa/exam-512.png", "sizes", "512x512", "type", "image/png")));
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
  String failure(@CookieValue(name = StudentAppTokenFilter.COOKIE, required = false) String session, HttpServletRequest request, HttpServletResponse response, Model model) {
    privateHeaders(response);
    if (request.getRequestURI().endsWith("/wait")) {
      response.setStatus(429);
      response.setHeader(HttpHeaders.RETRY_AFTER, "600");
      model.addAttribute("limited", true);
    } else if (signedIn(session)) {
      return "redirect:" + StudentAppCodeService.CODI_PATH;
    }
    return "naesintest/invite_expired";
  }

  private boolean signedIn(String session) {
    if (session == null || session.isBlank()) return false;
    try {
      return invites.signedIn(tokens.parse(session));
    } catch (RuntimeException e) {
      return false;
    }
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
