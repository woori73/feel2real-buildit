package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
@RequiredArgsConstructor
class CodiAgentConsent {
  static final String CLIENT = "f2r-codi-agent";
  static final String CALLBACK = "/codi/agent/authorized";

  private record Login(long owner, long academy, String verifier, String state) {}

  private final CodiAppAccess access;
  private final McpOAuth oauth;
  private final JdbcTemplate db;

  @GetMapping("/codi/agent/connect")
  String connect(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpSession session) {
    long academy = access.requireAcademy(p);
    var flow = new Login(p.userId(), academy, McpOAuth.random(), McpOAuth.random());
    session.setAttribute(CLIENT, flow);
    return "redirect:"
        + UriComponentsBuilder.fromPath("/mcp/oauth/authorize")
            .queryParam("client_id", CLIENT)
            .queryParam("redirect_uri", oauth.base() + CALLBACK)
            .queryParam("response_type", "code")
            .queryParam("code_challenge_method", "S256")
            .queryParam("code_challenge", McpOAuth.challenge(flow.verifier()))
            .queryParam("resource", oauth.resource())
            .queryParam("state", flow.state())
            .queryParam("scope", String.join(" ", oauth.scopes(p)))
            .build()
            .encode()
            .toUriString();
  }

  @GetMapping(CALLBACK)
  String authorized(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestParam String state,
      @RequestParam(required = false) String code,
      HttpSession session) {
    long academy = access.requireAcademy(p);
    var flow = (Login) session.getAttribute(CLIENT);
    session.removeAttribute(CLIENT);
    if (flow == null
        || flow.owner() != p.userId()
        || flow.academy() != academy
        || !flow.state().equals(state)) throw McpOAuth.error(403, "invalid_state");
    if (code == null) return "redirect:/codi";
    var token =
        oauth.token(
            Map.of(
                "client_id",
                CLIENT,
                "grant_type",
                "authorization_code",
                "code",
                code,
                "redirect_uri",
                oauth.base() + CALLBACK,
                "resource",
                oauth.resource(),
                "code_verifier",
                flow.verifier()));
    var identity = oauth.authenticate("Bearer " + token.get("access_token"));
    if (!p.userId().equals(identity.principal().userId()))
      throw McpOAuth.error(403, "invalid_owner");
    db.update(
        "INSERT INTO codi_agent_rooms(id,owner_id,academy_id,grant_id) VALUES (?,?,?,?) "
            + "ON DUPLICATE KEY UPDATE grant_id=VALUES(grant_id)",
        java.util.UUID.randomUUID().toString(),
        p.userId(),
        academy,
        identity.grantId());
    return "redirect:/codi";
  }
}
