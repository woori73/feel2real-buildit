package f2r.tutor_solution.private_tutor_solution_back.domain.user.applogin;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

/**
 * 앱 간편 로그인 중(표시 쿠키)에 로그인을 마치고 화면으로 오면 앱으로 돌려보내는 화면으로 보낸다.
 * 로그인 뒤 가는 곳이 「/」만이 아니다(네이버는 보던 화면, 구글은 가입 화면 등, 원장 실사용 2026-12-16에 앱으로 안 돌아옴).
 * 로그인 쿠키가 생긴 뒤의 첫 화면이면 어디든 돌려보내고, 로그인 중간 화면(/auth·/oauth2·/login)과 API·정적 파일은 건드리지 않는다.
 */
@Component
public class AppLoginReturnFilter extends OncePerRequestFilter {
  private static final List<String> PASS = List.of("/auth/", "/oauth2/", "/login/", "/api/", "/js/", "/css/", "/img/",
      "/images/", "/fonts/", "/favicon", "/error");
  private final String loginCookie;

  @Autowired
  public AppLoginReturnFilter(JwtProperties jwt) {
    this(jwt.cookieName());
  }

  AppLoginReturnFilter(String loginCookie) {
    this.loginCookie = loginCookie;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest req) {
    if (!"GET".equals(req.getMethod())) return true;
    String uri = req.getRequestURI();
    return PASS.stream().anyMatch(uri::startsWith);
  }

  @Override
  protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws ServletException, IOException {
    var mark = WebUtils.getCookie(req, AppLoginController.MARK_COOKIE);
    if (mark != null && ("1".equals(mark.getValue()) || AppLoginController.MEMBER.equals(mark.getValue())) && loggedIn(req)) {
      res.sendRedirect("/auth/app-login/finish");
      return;
    }
    chain.doFilter(req, res);
  }

  private boolean loggedIn(HttpServletRequest req) {
    var token = loginCookie == null ? null : WebUtils.getCookie(req, loginCookie);
    return token != null && token.getValue() != null && !token.getValue().isBlank();
  }
}
