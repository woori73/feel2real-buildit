package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.util.Set;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class McpTransportSecurity {
  static final int BODY_LIMIT = 65536;
  static final int PROPOSE_BODY_LIMIT = 12 * 1024 * 1024;

  /** 연결을 확인한 AI의 요청은 도구 상한과 같게, 연결 전 주소(등록·토큰)는 예전 그대로. */
  static int perMinute(String uri, boolean connected) {
    return uri.endsWith("register") ? 5 : connected ? McpRateLimit.PER_GRANT : 120;
  }

  @Bean
  @Order(0)
  SecurityFilterChain mcpTransport(
      HttpSecurity http,
      McpOAuth oauth,
      org.springframework.beans.factory.ObjectProvider<CodiAgentMcp> codi,
      McpRateLimit rate,
      @org.springframework.beans.factory.annotation.Value("${server.forward-headers-strategy:none}")
          String forwarding,
      @org.springframework.beans.factory.annotation.Value(
              "${app.admissions.rate-limit.trusted-proxies:}")
          String trustedProxies,
      f2r.tutor_solution.private_tutor_solution_back.domain.admissions.controller
              .AdmissionsRateLimiter
          addresses)
      throws Exception {
    http.securityMatcher(
            "/mcp",
            "/mcp/wiki",
            McpOAuth.JIPIJIGI_PATH,
            McpOAuth.PC_PATH,
            "/.well-known/oauth-protected-resource",
            "/.well-known/oauth-protected-resource/mcp",
            "/.well-known/oauth-protected-resource" + McpOAuth.JIPIJIGI_PATH,
            "/.well-known/oauth-protected-resource" + McpOAuth.PC_PATH,
            "/.well-known/oauth-authorization-server",
            "/mcp/oauth/register",
            "/mcp/oauth/token",
            "/mcp/oauth/revoke")
        .csrf(c -> c.disable())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a -> a.anyRequest().permitAll())
        .addFilterBefore(
            new OncePerRequestFilter() {
              @Override
              protected void doFilterInternal(
                  HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                  throws ServletException, IOException {
                res.setHeader("Cache-Control", "no-store");
                res.setHeader("X-Content-Type-Options", "nosniff");
                try {
                  oauth.enabled();
                  requireProxyConfiguration(
                      forwarding, trustedProxies, addresses.invalidTrustedProxyEntries());
                  String origin = req.getHeader("Origin");
                  if (origin != null
                      && !Set.of(
                              oauth.base(),
                              "https://chatgpt.com",
                              "https://chat.openai.com",
                              "https://claude.ai")
                          .contains(origin)) throw McpOAuth.error(403, "invalid_origin");
                  if (origin != null) {
                    res.setHeader("Access-Control-Allow-Origin", origin);
                    res.setHeader("Vary", "Origin");
                    res.setHeader("Access-Control-Allow-Methods", "GET,POST,OPTIONS");
                    res.setHeader(
                        "Access-Control-Allow-Headers",
                        "Authorization,Content-Type,Accept,MCP-Protocol-Version");
                    res.setHeader("Access-Control-Expose-Headers", "WWW-Authenticate");
                  }
                  if ("OPTIONS".equals(req.getMethod())) {
                    res.setStatus(204);
                    return;
                  }
                  String auth = req.getHeader("Authorization");
                  String clientAddress = McpClientAddress.resolve(req, addresses);
                  // 기본 64 KiB. studio:propose 동의 토큰만 개선 파일(base64 8 MiB) 등록용으로 상한을 올린다.
                  final int limit;
                  McpOAuth.Identity caller = null;
                  if (Set.of("/mcp", "/mcp/wiki", McpOAuth.JIPIJIGI_PATH, McpOAuth.PC_PATH).contains(req.getRequestURI()) && auth != null) {
                    try {
                      var identity = McpRequestIdentity.resolve(oauth, codi.getIfAvailable(), auth, "filter").identity();
                      caller = identity;
                      rate.check("transport-user:" + identity.principal().userId(), McpRateLimit.PER_USER);
                      boolean wiki = "/mcp/wiki".equals(req.getRequestURI()) && identity.scopes().contains("wiki:read");
                      limit =
                          wiki || identity.scopes().contains(McpOAuth.STUDIO_PROPOSE)
                              ? PROPOSE_BODY_LIMIT
                              : BODY_LIMIT;
                    } catch (org.springframework.web.server.ResponseStatusException e) {
                      rate.check("transport:" + clientAddress, 300);
                      throw e;
                    }
                  } else {
                    rate.check("transport:" + clientAddress, 300);
                    limit = BODY_LIMIT;
                  }
                  if (req.getContentLengthLong() > limit) {
                    // 도구 실행 전에 막히면 감사 기록이 없어 원인을 못 찾았다(ChatGPT 대용량 업로드). 크기 초과도 남긴다.
                    if (caller != null) oauth.audit(caller, "transport_body_too_large", null, "DENY", 0);
                    throw McpOAuth.error(413, "body_too_large");
                  }
                  rate.check(
                      req.getRequestURI()
                          + ":"
                          + (auth == null || req.getRequestURI().endsWith("register")
                              ? clientAddress
                              : McpOAuth.hash(auth)),
                      perMinute(req.getRequestURI(), caller != null));
                  // Limit chunked bodies too, before JSON/form deserialization.
                  var wrapped =
                      new HttpServletRequestWrapper(req) {
                        @Override
                        public ServletInputStream getInputStream() throws IOException {
                          var in = super.getInputStream();
                          return new ServletInputStream() {
                            int total;

                            public int read() throws IOException {
                              int b = in.read();
                              if (b != -1 && ++total > limit)
                                throw new IOException("MCP body limit");
                              return b;
                            }

                            public int read(byte[] b, int off, int len) throws IOException {
                              int n = in.read(b, off, Math.min(len, limit + 1 - total));
                              if (n > 0 && (total += n) > limit)
                                throw new IOException("MCP body limit");
                              return n;
                            }

                            public boolean isFinished() {
                              return in.isFinished();
                            }

                            public boolean isReady() {
                              return in.isReady();
                            }

                            public void setReadListener(ReadListener listener) {
                              in.setReadListener(listener);
                            }
                          };
                        }
                      };
                  chain.doFilter(wrapped, res);
                } catch (org.springframework.web.server.ResponseStatusException e) {
                  res.setStatus(e.getStatusCode().value());
                  if (e.getStatusCode().value() == 401)
                    res.setHeader(
                        "WWW-Authenticate",
                        "Bearer resource_metadata=\""
                            + oauth.resourceMetadata(req.getRequestURI())
                            + "\"");
                  res.setContentType("application/json");
                  if (e.getStatusCode().value() == 429) res.setHeader("Retry-After", "60");
                  res.getWriter().write("{\"error\":\"" + e.getReason() + "\"}");
                }
              }
            },
            UsernamePasswordAuthenticationFilter.class);
    return http.build();
  }

  static void requireProxyConfiguration(
      String forwarding, String trustedProxies, java.util.List<String> invalid) {
    if ("framework".equalsIgnoreCase(forwarding)
        && (trustedProxies.isBlank() || !invalid.isEmpty()))
      throw McpOAuth.error(503, "MCP_TRUSTED_PROXIES_REQUIRED");
  }
}
