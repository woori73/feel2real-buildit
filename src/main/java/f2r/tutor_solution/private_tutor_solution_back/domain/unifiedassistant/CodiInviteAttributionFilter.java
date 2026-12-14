package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 가입 귀속: 초대 쿠키가 있는 채로 로그인된 첫 요청에서 한 번 판단하고 쿠키를 지운다.
 * 가입 경로(구글·네이버·아이디 가입 등)를 하나하나 고치지 않고, 가입이 끝나 로그인된 순간을 잡는다.
 * Spring Security 체인 뒤(기본 순서)에서 돌아 로그인 정보가 채워져 있다.
 */
@Component
class CodiInviteAttributionFilter extends OncePerRequestFilter {
  private static final Logger log = LoggerFactory.getLogger(CodiInviteAttributionFilter.class);
  // 웹 계층만 띄우는 테스트(@WebMvcTest)는 필터는 올리지만 서비스는 올리지 않는다. 그때는 아무것도 하지 않는다.
  private final ObjectProvider<CodiInviteService> invites;
  private final ObjectProvider<CodiInviteCookie> cookies;

  CodiInviteAttributionFilter(ObjectProvider<CodiInviteService> invites, ObjectProvider<CodiInviteCookie> cookies) {
    this.invites = invites;
    this.cookies = cookies;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return cookie(request) == null;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    CodiInviteService service = invites.getIfAvailable();
    CodiInviteCookie signer = cookies.getIfAvailable();
    if (service != null && signer != null && auth != null && auth.getPrincipal() instanceof AuthenticatedPrincipal p
        && p.userId() != null) {
      // 서명이 맞지 않는 쿠키(누른 시각·코드를 바꾼 것, 예전 서명 없는 형식)는 귀속하지 않고 지운다.
      var clicked = signer.read(cookie(request));
      try {
        if (clicked.isEmpty()) {
          log.info("codi invite attribution result=INVALID_COOKIE");
        } else {
          CodiInviteService.Result result = service.attribute(p.userId(), clicked.get().code(), clicked.get().at());
          log.info("codi invite attribution result={}", result); // 코드·계정 id·번호는 남기지 않는다
        }
      } catch (RuntimeException e) {
        log.warn("codi invite attribution skipped: {}", e.getClass().getSimpleName());
      }
      CodiInviteController.clear(request, response);
    }
    chain.doFilter(request, response);
  }

  private static String cookie(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) return null;
    for (Cookie c : cookies) if (CodiInviteController.COOKIE.equals(c.getName()) && c.getValue().contains(".")) return c.getValue();
    return null;
  }
}
