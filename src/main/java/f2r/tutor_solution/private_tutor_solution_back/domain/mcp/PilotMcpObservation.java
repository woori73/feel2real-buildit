package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Measurement build only. No headers, query, body, tool arguments or identity are logged. */
@Component
@Profile("codi-staging")
@Order(Ordered.HIGHEST_PRECEDENCE)
class PilotMcpObservation extends OncePerRequestFilter {
  static final Logger LOG = LoggerFactory.getLogger(PilotMcpObservation.class);
  private static final Set<String> HTTP_METHODS =
      Set.of("POST", "GET", "DELETE", "HEAD", "OPTIONS", "PUT", "PATCH", "TRACE", "CONNECT");

  @Override protected boolean shouldNotFilter(HttpServletRequest req) {
    return !"/mcp".equals(req.getRequestURI());
  }

  @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res,
      FilterChain chain) throws ServletException, IOException {
    String method = HTTP_METHODS.contains(req.getMethod()) ? req.getMethod() : "OTHER";
    try { chain.doFilter(req, res); }
    finally { LOG.info("PILOT_MCP_HTTP {} {}", method, res.getStatus()); }
  }
}
