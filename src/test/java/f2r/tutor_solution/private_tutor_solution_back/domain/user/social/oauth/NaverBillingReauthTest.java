package f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialProvider;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.web.util.UriComponentsBuilder;

class NaverBillingReauthTest {
  private static final long OWNER = 714L;
  private static final String PROVIDER_ID = "synthetic-naver-owner";
  private static final String JWT_COOKIE = "access_token";
  private static final String REAUTH_COOKIE = "codi_billing_reauth";
  private static final Instant NOW = Instant.parse("2026-12-10T12:34:00Z");

  private final JwtProperties properties = new JwtProperties("dummy-secret-for-test-only-01234567890",
      1800, JWT_COOKIE, true, null);
  private final JwtTokenProvider tokens = new JwtTokenProvider(properties);
  private final SocialAccountRepository accounts = mock(SocialAccountRepository.class);
  private final Clock clock = mock(Clock.class);
  private final NaverBillingReauth reauth = new NaverBillingReauth(accounts, tokens, new CookieUtil(properties), properties, clock);
  private final Cookie login = new Cookie(JWT_COOKIE, tokens.issue(OWNER, "test-owner", "TUTOR"));
  private final InMemoryClientRegistrationRepository clients = new InMemoryClientRegistrationRepository(
      ClientRegistration.withRegistrationId("naver").clientId("test-client").clientSecret("test-secret")
          .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
          .redirectUri("https://feel2real.co.kr/login/oauth2/code/naver")
          .authorizationUri("https://nid.naver.com/oauth2.0/authorize").tokenUri("https://nid.naver.com/oauth2.0/token")
          .userInfoUri("https://openapi.naver.com/v1/nid/me").userNameAttributeName("response").build());

  @BeforeEach void linkedAccount() {
    when(clock.instant()).thenReturn(NOW);
    var account = new SocialAccount(OWNER, SocialProvider.NAVER, PROVIDER_ID, null);
    when(accounts.findFirstByUserIdAndProvider(OWNER, SocialProvider.NAVER)).thenReturn(Optional.of(account));
    when(accounts.findByProviderAndProviderUserId(SocialProvider.NAVER, PROVIDER_ID)).thenReturn(Optional.of(account));
  }

  @Test void givenLinkedOwner_whenNaverReauthCompletes_thenOnlyFreshProofForSameLoginIsAccepted() throws Exception {
    // given
    var authorization = authorizationRequest(true);
    var query = UriComponentsBuilder.fromUriString(authorization.getAuthorizationRequestUri()).build().getQueryParams();
    assertThat(query.getFirst("auth_type")).isEqualTo("reauthenticate");
    assertThat(query.getFirst("state")).isEqualTo(authorization.getState());
    // when
    var response = complete(authorization.getState(), login, PROVIDER_ID);
    // then
    assertThat(response.getRedirectedUrl()).isEqualTo("/codi/setup#billing-account");
    assertThat(response.getCookie(JWT_COOKIE)).isNull();
    var proof = response.getCookie(REAUTH_COOKIE);
    assertThat(proof.isHttpOnly()).isTrue();
    assertThat(proof.getSecure()).isTrue();
    assertThat(proof.getPath()).isEqualTo("/api/dashboard/codi-setup");
    assertThat(proof.getMaxAge()).isEqualTo(300);
    assertThat(reauth.recentlyVerified(requestWith(login, proof), OWNER)).isTrue();

    var otherSession = new Cookie(JWT_COOKIE, tokens.issue(OWNER, "test-owner", "TUTOR"));
    assertThat(reauth.recentlyVerified(requestWith(otherSession, proof), OWNER)).isFalse();
  }

  @Test void givenNaverReauthSixMinutesAgo_whenBrowserStillSendsProof_thenServerRejectsIt() throws Exception {
    // given
    var response = complete(authorizationRequest(true).getState(), login, PROVIDER_ID);
    var request = requestWith(login, response.getCookie(REAUTH_COOKIE));
    // when / then
    when(clock.instant()).thenReturn(NOW.plus(Duration.ofMinutes(5)).minusSeconds(1));
    assertThat(reauth.recentlyVerified(request, OWNER)).isTrue();
    when(clock.instant()).thenReturn(NOW.plus(Duration.ofMinutes(5)));
    assertThat(reauth.recentlyVerified(request, OWNER)).isFalse();
    when(clock.instant()).thenReturn(NOW.plus(Duration.ofMinutes(6)));
    assertThat(reauth.recentlyVerified(request, OWNER)).isFalse();
  }

  @Test void givenOrdinaryLoginOrDifferentNaverIdentity_whenCallbackFinishes_thenNoBillingProofIsIssued() throws Exception {
    // given / when
    var ordinary = authorizationRequest(false);
    var different = complete(authorizationRequest(true).getState(), login, "synthetic-different-naver-account");
    // then
    assertThat(ordinary.getAuthorizationRequestUri()).doesNotContain("auth_type=reauthenticate");
    var ordinaryCallback = new MockHttpServletRequest();
    ordinaryCallback.setParameter("state", ordinary.getState());
    assertThat(reauth.isCallback(ordinaryCallback)).isFalse();
    assertThat(different.getRedirectedUrl()).contains("billingReauth=failed");
    assertThat(different.getCookie(REAUTH_COOKIE).getMaxAge()).isZero();
  }

  private OAuth2AuthorizationRequest authorizationRequest(boolean billing) {
    var start = new MockHttpServletRequest("GET", "/oauth2/authorization/naver");
    start.setServletPath("/oauth2/authorization/naver");
    start.setCookies(login);
    if (billing) start.setParameter("billingAccountReauth", "true");
    return reauth.resolver(clients).resolve(start);
  }

  private MockHttpServletResponse complete(String state, Cookie activeLogin, String providerId) throws Exception {
    var request = requestWith(activeLogin);
    request.setParameter("state", state);
    var response = new MockHttpServletResponse();
    var authorities = List.of(new SimpleGrantedAuthority("ROLE_USER"));
    var provider = new DefaultOAuth2User(authorities, Map.of("id", providerId), "id");
    reauth.complete(request, response, new OAuth2AuthenticationToken(provider, authorities, "naver"));
    return response;
  }

  private static MockHttpServletRequest requestWith(Cookie... cookies) {
    var request = new MockHttpServletRequest();
    request.setCookies(cookies);
    return request;
  }
}
