package f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth;

import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialProvider;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class NaverBillingReauth {
  private static final Duration FRESHNESS = Duration.ofMinutes(5);
  private static final String STATE_PREFIX = "codi-billing.";
  private static final String STATE = "codi-billing-state";
  private static final String PROOF = "codi-billing-proof";
  private static final String COOKIE = "codi_billing_reauth";
  private static final String SETTINGS = "/codi/setup";
  private static final String NAVER = "naver";

  private final SocialAccountRepository accounts;
  private final JwtTokenProvider tokens;
  private final CookieUtil cookies;
  private final SecretKey key;
  private final boolean secureCookie;
  private final Clock clock;

  @Autowired
  public NaverBillingReauth(SocialAccountRepository accounts, JwtTokenProvider tokens,
      CookieUtil cookies, JwtProperties properties) {
    this(accounts, tokens, cookies, properties, Clock.systemUTC());
  }

  NaverBillingReauth(SocialAccountRepository accounts, JwtTokenProvider tokens,
      CookieUtil cookies, JwtProperties properties, Clock clock) {
    this.accounts = accounts;
    this.tokens = tokens;
    this.cookies = cookies;
    this.key = Keys.hmacShaKeyFor(digest("codi-billing-reauth:" + properties.secret()));
    this.secureCookie = properties.secureCookie();
    this.clock = clock;
  }

  public boolean isNaverAccount(Long userId) {
    return accounts.findFirstByUserIdAndProvider(userId, SocialProvider.NAVER).isPresent();
  }

  public OAuth2AuthorizationRequestResolver resolver(ClientRegistrationRepository clients) {
    var delegate = new DefaultOAuth2AuthorizationRequestResolver(clients, "/oauth2/authorization");
    return new OAuth2AuthorizationRequestResolver() {
      @Override
      public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return reauthRequest(request, delegate.resolve(request));
      }

      @Override
      public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String registrationId) {
        return reauthRequest(request, delegate.resolve(request, registrationId));
      }
    };
  }

  private OAuth2AuthorizationRequest reauthRequest(HttpServletRequest request, OAuth2AuthorizationRequest original) {
    if (original == null || !"true".equals(request.getParameter("billingAccountReauth"))) return original;
    if (!NAVER.equals(original.getAttribute(OAuth2ParameterNames.REGISTRATION_ID))) {
      throw new OAuth2AuthenticationException("billing_reauthentication_required");
    }
    var session = ownerSession(request).filter(s -> isNaverAccount(s.userId()))
        .orElseThrow(() -> new OAuth2AuthenticationException("billing_reauthentication_required"));
    String state = STATE_PREFIX + assertion(session, STATE, original.getState());
    String uri = UriComponentsBuilder.fromUriString(original.getAuthorizationRequestUri())
        .replaceQueryParam("state", state)
        .replaceQueryParam("auth_type", "reauthenticate")
        .build(true).toUriString();
    return OAuth2AuthorizationRequest.from(original)
        .state(state)
        .additionalParameters(parameters -> parameters.put("auth_type", "reauthenticate"))
        .authorizationRequestUri(uri)
        .build();
  }

  public boolean isCallback(HttpServletRequest request) {
    String state = request.getParameter(OAuth2ParameterNames.STATE);
    return state != null && state.startsWith(STATE_PREFIX);
  }

  public void complete(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
      throws IOException {
    var session = ownerSession(request);
    String state = request.getParameter(OAuth2ParameterNames.STATE);
    boolean verified = session.filter(s -> state != null && state.startsWith(STATE_PREFIX)
        && valid(state.substring(STATE_PREFIX.length()), STATE, s)
        && belongsTo(s, authentication)).isPresent();
    if (!verified) {
      fail(response);
      return;
    }
    writeProof(response, assertion(session.orElseThrow(), PROOF, null), FRESHNESS);
    response.sendRedirect(SETTINGS + "#billing-account");
  }

  public void fail(HttpServletResponse response) throws IOException {
    writeProof(response, "", Duration.ZERO);
    response.sendRedirect(SETTINGS + "?billingReauth=failed#billing-account");
  }

  public boolean recentlyVerified(HttpServletRequest request, Long userId) {
    var session = ownerSession(request).filter(s -> s.userId().equals(userId));
    if (session.isEmpty() || request.getCookies() == null) return false;
    for (var cookie : request.getCookies()) {
      if (COOKIE.equals(cookie.getName()) && valid(cookie.getValue(), PROOF, session.orElseThrow())) return true;
    }
    return false;
  }

  private boolean belongsTo(Session session, Authentication authentication) {
    if (!(authentication instanceof OAuth2AuthenticationToken oauth)
        || !NAVER.equals(oauth.getAuthorizedClientRegistrationId())) return false;
    Object providerId = oauth.getPrincipal().getAttribute(NaverProfileParser.ID_KEY);
    return providerId instanceof String id && !id.isBlank()
        && accounts.findByProviderAndProviderUserId(SocialProvider.NAVER, id)
            .filter(account -> account.getUserId().equals(session.userId())).isPresent();
  }

  private Optional<Session> ownerSession(HttpServletRequest request) {
    return cookies.readAccessToken(request).flatMap(token -> {
      try {
        var owner = tokens.parse(token);
        if (!("TUTOR".equals(owner.role()) || "ADMIN".equals(owner.role()))
            || tokens.passwordChangeRequired(token) || tokens.readOnlyTarget(token) != null) return Optional.empty();
        return Optional.of(new Session(owner.userId(), HexFormat.of().formatHex(digest(token))));
      } catch (JwtException | IllegalArgumentException e) {
        return Optional.empty();
      }
    });
  }

  private String assertion(Session session, String purpose, String id) {
    Instant now = clock.instant();
    return Jwts.builder().subject(session.userId().toString()).audience().add(purpose).and()
        .claim("session", session.fingerprint()).id(id).issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(FRESHNESS))).signWith(key, Jwts.SIG.HS256).compact();
  }

  private boolean valid(String value, String purpose, Session session) {
    try {
      var claims = Jwts.parser().verifyWith(key).requireAudience(purpose)
          .requireSubject(session.userId().toString()).require("session", session.fingerprint())
          .clock(() -> Date.from(clock.instant())).build().parseSignedClaims(value).getPayload();
      return clock.instant().isBefore(claims.getExpiration().toInstant());
    } catch (JwtException | IllegalArgumentException e) {
      return false;
    }
  }

  private void writeProof(HttpServletResponse response, String value, Duration maxAge) {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, value)
        .httpOnly(true).secure(secureCookie).sameSite("Lax")
        .path("/api/dashboard/codi-setup").maxAge(maxAge).build().toString());
  }

  private static byte[] digest(String value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private record Session(Long userId, String fingerprint) {}
}
