package f2r.tutor_solution.private_tutor_solution_back.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

final class LoginRedirectCountFilter extends OncePerRequestFilter {
  private final LoginRedirectCounts counts;

  LoginRedirectCountFilter(LoginRedirectCounts counts) {
    this.counts = counts;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    boolean anonymous = authentication == null
        || authentication instanceof org.springframework.security.authentication.AnonymousAuthenticationToken;
    chain.doFilter(request, response);
    int status = response.getStatus();
    String location = response.getHeader(HttpHeaders.LOCATION);
    if (anonymous && status >= 300 && status < 400 && location != null && isLogin(location)) {
      counts.record(request.getRequestURI().substring(request.getContextPath().length()));
    }
  }

  private boolean isLogin(String location) {
    // Redirects are made by the application, sometimes as an absolute same-origin URL.
    java.net.URI uri;
    try {
      uri = java.net.URI.create(location);
    } catch (IllegalArgumentException invalidLocation) {
      return false;
    }
    String path = uri.getRawPath();
    String query = uri.getRawQuery();
    if ("/newstart/login".equals(path) || "/wemade/login".equals(path)) return true;
    return query != null && (query.equals("login=required") || query.startsWith("login=required&"))
        && ("/".equals(path) || "/testprep".equals(path) || "/naesintest".equals(path)
            || "/naesintest/pre-high".equals(path));
  }
}
