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

  record Consent(boolean accepted, Boolean deviceControl) {
    Consent(boolean accepted) { this(accepted,false); }
  }

  @PostMapping(value = "/codi/agent/connect", consumes = "application/json")
  @ResponseBody
  @org.springframework.transaction.annotation.Transactional
  Map<String, Boolean> consent(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody Consent consent, @RequestHeader(value = "Origin", defaultValue = "") String origin) {
    if (!oauth.base().equals(origin)) throw McpOAuth.error(403, "same_origin_required");
    long academy = access.requireAcademy(p);
    if (!consent.accepted()) throw McpOAuth.error(400, "consent_required");
    var allowed = oauth.scopes(p);
    var scopes = new java.util.LinkedHashSet<String>();
    if (Boolean.TRUE.equals(consent.deviceControl())) {
      if (!f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ.pilotAcademy(academy)
          || !allowed.contains(McpOAuth.DEVICE_CONTROL)) throw McpOAuth.error(403,"device_control_unavailable");
      scopes.add(McpOAuth.DEVICE_CONTROL);
    } else {
      scopes.addAll(McpOAuthController.codiScopes(allowed));
      if (!scopes.contains(McpOAuth.COORD_DRAFT)) throw McpOAuth.error(403, "coord_scope_unavailable");
    }
    // Serialize double taps and concurrent tabs on this owner's room. Expired grants can be renewed.
    db.update("INSERT INTO codi_agent_rooms(id,owner_id,academy_id) VALUES (?,?,?) "
            + "ON DUPLICATE KEY UPDATE id=id", java.util.UUID.randomUUID().toString(), p.userId(), academy);
    String existing = db.queryForObject("SELECT grant_id FROM codi_agent_rooms WHERE owner_id=? AND academy_id=? FOR UPDATE",
        String.class, p.userId(), academy);
    if (existing != null) {
      try {
        var identity = oauth.refreshTicketIdentity(existing);
        if (!p.userId().equals(identity.principal().userId())) throw McpOAuth.error(403, "invalid_owner");
        if (identity.scopes().containsAll(scopes)) return Map.of("connected", true);
        // Extend only this active room grant. A device-only consent never grants unrelated permissions.
        identity.scopes().stream().filter(allowed::contains).forEach(scopes::add);
      } catch (org.springframework.web.server.ResponseStatusException failure) {
        if (failure.getStatusCode().value() != 401) throw failure;
      }
    }
    issue(p, academy, scopes);
    return Map.of("connected", true);
  }

  /**
   * 카페 감사회원의 앱 대화에 도구를 이어 준다: 지피지기 읽기 하나(앱 안 브라우저는 대화 턴이 스스로 붙인다).
   * 회원에게는 연결 카드가 없어, 이것이 없으면 「금감원 민원 같이 내기」에서 코디가 화면을 열 수 없다(원장 휴대폰 2026-12-25).
   * 끝난 연결은 새로 잇는다. 돌려주는 값은 이 대화의 연결 번호.
   */
  @org.springframework.transaction.annotation.Transactional
  public String memberGrant(AuthenticatedPrincipal p) {
    String existing = db.queryForObject("SELECT grant_id FROM codi_agent_rooms WHERE owner_id=? AND academy_id=? FOR UPDATE",
        String.class, p.userId(), CodiAppAccess.PERSONAL);
    if (existing != null) {
      try {
        oauth.refreshTicketIdentity(existing);
        return existing;
      } catch (org.springframework.web.server.ResponseStatusException failure) {
        if (failure.getStatusCode().value() != 401) throw failure;
      }
    }
    return issue(p, CodiAppAccess.PERSONAL, java.util.Set.of("newstart:read"));
  }

  private String issue(AuthenticatedPrincipal p, long academy, java.util.Set<String> scopes) {
    var flow = new Login(p.userId(), academy, McpOAuth.random(), McpOAuth.random());
    var query = Map.of("client_id", CLIENT, "redirect_uri", oauth.base() + CALLBACK,
        "response_type", "code", "code_challenge_method", "S256", "code_challenge", McpOAuth.challenge(flow.verifier()),
        "resource", oauth.resource(), "state", flow.state(), "scope", String.join(" ", scopes));
    var redirect = oauth.authorize(p, oauth.pending(p, query), java.util.Set.copyOf(scopes), true);
    var code = UriComponentsBuilder.fromUriString(redirect).build().getQueryParams().getFirst("code");
    return bind(p, academy, flow, code);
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
    bind(p, academy, flow, code);
    return "redirect:/codi";
  }

  private String bind(AuthenticatedPrincipal p, long academy, Login flow, String code) {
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
    return identity.grantId();
  }
}
