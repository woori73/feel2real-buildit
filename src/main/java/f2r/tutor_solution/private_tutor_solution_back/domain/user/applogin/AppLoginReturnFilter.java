package f2r.tutor_solution.private_tutor_solution_back.domain.user.applogin;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

/** 앱 간편 로그인 중(표시 쿠키)에 로그인을 마치고 「/」로 오면 앱으로 돌려보내는 화면으로 보낸다. */
@Component
public class AppLoginReturnFilter extends OncePerRequestFilter {
  @Override
  protected boolean shouldNotFilter(HttpServletRequest req) {
    return !"GET".equals(req.getMethod()) || !"/".equals(req.getRequestURI());
  }

  @Override
  protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws ServletException, IOException {
    var mark = WebUtils.getCookie(req, AppLoginController.MARK_COOKIE);
    if (mark != null && "1".equals(mark.getValue())) {
      res.sendRedirect("/auth/app-login/finish");
      return;
    }
    chain.doFilter(req, res);
  }
}
