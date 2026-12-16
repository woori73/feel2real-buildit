package f2r.tutor_solution.private_tutor_solution_back.domain.user.applogin;

import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 앱 간편 로그인(원장 2026-12-16: 보안보다 편의, 웹에서 되는 건 앱에서도 한 번에).
 * ① 앱이 크롬으로 /start 를 연다 → 구글·카카오·네이버 로그인을 바로 시작(표시 쿠키) → ② 로그인 뒤 「/」로 오면
 * {@link AppLoginReturnFilter}가 /finish 로 보낸다 → 한 번 쓰는 코드로 codi://login 을 연다 → ③ 앱이 /exchange 로 1년 로그인.
 */
@Controller
@RequiredArgsConstructor
public class AppLoginController {
  public static final String MARK_COOKIE = "f2r_app_login";
  static final long REMEMBER_SECONDS = f2r.tutor_solution.private_tutor_solution_back.domain.user.kakao.SocialLoginTtl.SECONDS;
  static final Set<String> PROVIDERS = Set.of("google", "kakao", "naver");
  static final String APP_PACKAGE = "kr.co.feel2real.codi";

  private final AppLoginCodes codes;
  private final UserRepository users;
  private final JwtTokenProvider tokens;
  private final CookieUtil cookies;
  private final AdminSessionValidator admins;

  @GetMapping("/auth/app-login/start")
  public String start(@RequestParam(defaultValue = "google") String via, Model model, HttpServletResponse res) {
    String provider = PROVIDERS.contains(via) ? via : "google";
    // 크롬에 이미 다른 계정(예: 운영자)이 로그인돼 있으면 구글 간편 로그인이 「이 계정에 구글 연결」로 돌아
    // 다른 회원에 연결된 구글이면 409로 막혔다(원장 실사용 2026-12-16). 앱 간편 로그인은 고른 계정으로 들어가는 것이므로
    // 크롬 쪽 로그인을 먼저 지운다(코디 앱의 로그인은 그대로, 끝나면 앱이 새 계정으로 바뀐다).
    cookies.clearAccessToken(res);
    res.addHeader("Set-Cookie", mark(600).toString());
    model.addAttribute("via", provider);
    return "auth/app-login-start";
  }

  @GetMapping("/auth/app-login/finish")
  public String finish(@AuthenticationPrincipal AuthenticatedPrincipal p, Model model, HttpServletResponse res) {
    res.addHeader("Set-Cookie", mark(0).toString());
    if (p == null) return "redirect:/";
    String code = codes.issue(p.userId());
    model.addAttribute("appUrl", appUrl(code));
    model.addAttribute("intentUrl", intentUrl(code));
    return "auth/app-login-finish";
  }

  @GetMapping("/auth/app-login/exchange")
  public String exchange(@RequestParam(required = false) String code, HttpServletResponse res) {
    var user = codes.consume(code).flatMap(users::findById).orElse(null);
    if (user == null) return "redirect:/codi";
    String stamp = user.getRole() == Role.ADMIN ? admins.stampFor(user.getUserId()) : null;
    long ttl = user.isPasswordChangeRequired() ? tokens.expirationSeconds() : REMEMBER_SECONDS;
    cookies.writeAccessToken(res, tokens.issue(user.getUserId(), user.getLoginId(), user.getRole().name(), stamp,
        user.isPasswordChangeRequired(), ttl), ttl);
    return "redirect:/codi";
  }

  static String appUrl(String code) {
    return "codi://login?code=" + code;
  }

  /** 크롬이 바로 앱을 여는 안드로이드 intent 주소(앱이 없으면 아무 일 없음 — 화면 단추로 다시 시도). */
  static String intentUrl(String code) {
    return "intent://login?code=" + code + "#Intent;scheme=codi;package=" + APP_PACKAGE + ";end";
  }

  static ResponseCookie mark(long maxAge) {
    return ResponseCookie.from(MARK_COOKIE, maxAge > 0 ? "1" : "").path("/").httpOnly(true).secure(true)
        .sameSite("Lax").maxAge(maxAge).build();
  }
}
