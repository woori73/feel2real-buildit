package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

class McpOAuthAssistantRedirectTest {
  static final String ASSISTANT = "https://assistant.example/oauth/callback";

  McpOAuth oauth(List<String> known, List<String> assistants) {
    var oauth = new McpOAuth(null, null, null, null);
    ReflectionTestUtils.setField(oauth, "redirects", known);
    ReflectionTestUtils.setField(oauth, "assistantRedirects", assistants);
    return oauth;
  }

  @Test
  void givenConfiguredAssistantCallback_whenChecked_thenExactHttpsMatchIsAllowed() {
    // given
    var oauth = oauth(List.of(), List.of(ASSISTANT));

    // when / then
    assertThat(oauth.allowedRedirect(ASSISTANT)).isTrue();
    assertThat(oauth.allowedRedirect(ASSISTANT + "/x")).isFalse();
    assertThat(oauth.allowedRedirect("https://assistant.example/oauth/callback?next=evil")).isFalse();
  }

  @Test
  void givenUnconfiguredCallback_whenChecked_thenRejectedEvenIfOnlyHostMatches() {
    // given
    var oauth = oauth(List.of("https://claude.ai/api/mcp/auth_callback"), List.of());

    // when / then
    assertThat(oauth.allowedRedirect(ASSISTANT)).isFalse();
    assertThat(oauth.allowedRedirect("https://claude.ai/api/mcp/auth_callback")).isTrue();
  }

  @Test
  void givenUnsafeEntriesInAssistantList_whenChecked_thenHttpWildcardFragmentAndUserinfoAreRejected() {
    // given
    var unsafe = List.of("http://assistant.example/cb", "https://*.assistant.example/cb",
        "https://assistant.example/cb#x", "https://user@assistant.example/cb");
    var oauth = oauth(List.of(), unsafe);

    // when / then
    for (String value : unsafe) assertThat(oauth.allowedRedirect(value)).as(value).isFalse();
  }

  @Test
  void givenHardCodedShapeCheck_whenNewAssistantPutOnlyInOldList_thenStillRejected() {
    // given: 예전 목록(app.mcp.redirect-uris)은 Claude·ChatGPT 모양만 통과시킨다.
    var oauth = oauth(List.of(ASSISTANT), List.of());

    // when / then
    assertThat(oauth.allowedRedirect(ASSISTANT)).isFalse();
  }

  @Test
  void givenGoogleRelayCallbacks_whenChecked_thenOfficialRelayShapesAreAllowed() {
    // given: Google 공식 허용 목록(oauth-redirect[-sandbox|-test].googleusercontent.com/r/* · /a/*)
    var oauth = oauth(List.of(), List.of());
    var allowed = List.of(
        "https://oauth-redirect.googleusercontent.com/r/user_bound_custom-mcp-5de915a41405defa844be276",
        "https://oauth-redirect.googleusercontent.com/r/user_bound_custom-mcp-other",
        "https://oauth-redirect-sandbox.googleusercontent.com/a/abc_123",
        "https://oauth-redirect-test.googleusercontent.com/r/x");

    // when / then
    for (String value : allowed) assertThat(oauth.allowedRedirect(value)).as(value).isTrue();
  }

  @Test
  void givenSixGoogleRelayCallbacks_whenRegistering_thenAllAreRegistered() {
    // given
    var db = mock(JdbcTemplate.class);
    var oauth = new McpOAuth(db, null, null, JsonMapper.builder().build());
    ReflectionTestUtils.setField(oauth, "enabled", true);
    ReflectionTestUtils.setField(oauth, "redirects", List.of());
    when(db.queryForObject("SELECT COUNT(*) FROM mcp_clients", Long.class)).thenReturn(0L);
    var redirects = googleConnectorRedirects();

    // when
    var registered = oauth.register(Map.of("client_name", "Google", "redirect_uris", redirects));

    // then
    assertThat(registered.get("redirect_uris")).isEqualTo(redirects);
  }

  @Test
  void givenMoreThanSixOfficialRelays_whenRegistering_thenAllVerifiedAddressesAreRegistered() {
    // given
    var redirects = new ArrayList<>(googleConnectorRedirects());
    redirects.add("https://oauth-redirect.googleusercontent.com/r/extra");
    var oauth = registeringOAuth();

    // when / then
    assertThat(oauth.register(Map.of("redirect_uris", redirects)).get("redirect_uris"))
        .isEqualTo(redirects);
  }

  @Test
  void givenTooManyRelaysOrUnverifiedCallback_whenRegistering_thenRejected() {
    // given
    var oauth = registeringOAuth();
    var tooMany = java.util.stream.IntStream.range(0, McpOAuth.MAX_REGISTER_REDIRECTS + 1)
        .mapToObj(i -> "https://oauth-redirect.googleusercontent.com/r/example_" + i).toList();
    var mixed = new ArrayList<>(googleConnectorRedirects());
    mixed.set(5, "https://unverified.example/oauth/callback");

    // when / then
    for (var redirects : List.of(tooMany, mixed)) {
      assertThatThrownBy(() -> oauth.register(Map.of("redirect_uris", redirects)))
          .hasMessageContaining("invalid_redirect_uri");
    }
  }

  @Test
  void givenGrokWebAndNativeRegistrationHints_whenRegistering_thenOnlyHttpsCallbacksAreReturned() {
    // given: provider metadata includes native loopback URLs; older Grok Bot also sent cursor://.
    var oauth = registeringOAuth();
    var web = List.of("https://grok.com/connectors-oauth-exchange-code/",
        "https://console.x.ai/connectors-oauth-exchange-code/",
        "https://www.cursor.com/agents/mcp/oauth/callback",
        "https://www.cursor.com/bot/mcp/oauth/callback");
    var advertised = new ArrayList<>(web);
    advertised.addAll(List.of("http://localhost:8787/callback", "http://127.0.0.1:8787/callback",
        "cursor://anysphere.cursor-mcp/oauth/callback"));

    // when
    var registered = oauth.register(Map.of("client_name", "Grok", "redirect_uris", advertised));

    // then: actual redirect checks are still HTTPS and exact-match only.
    assertThat(registered.get("redirect_uris")).isEqualTo(web);
    for (String uri : web) assertThat(oauth.allowedRedirect(uri)).isTrue();
    for (String uri : McpOAuth.GROK_NATIVE_REGISTRATION_HINTS)
      assertThat(oauth.allowedRedirect(uri)).isFalse();
    assertThat(oauth.allowedRedirect("https://grok.com/connectors-oauth-exchange-code/?next=evil")).isFalse();
    assertThat(oauth.allowedRedirect("https://grok.com.evil.example/connectors-oauth-exchange-code/")).isFalse();
  }

  @Test
  void givenNativeHintsWithoutGrokWebOrUnknownLocalUrl_whenRegistering_thenRejected() {
    // given
    var oauth = registeringOAuth();
    var nativeOnly = List.of("http://localhost:8787/callback");
    var mixedProvider = List.of("https://oauth-redirect.googleusercontent.com/r/abc",
        "http://localhost:8787/callback");
    var unverified = List.of("https://grok.com/connectors-oauth-exchange-code/",
        "http://localhost:9999/callback");

    // when / then
    for (var redirects : List.of(nativeOnly, mixedProvider, unverified))
      assertThatThrownBy(() -> oauth.register(Map.of("redirect_uris", redirects)))
          .hasMessageContaining("invalid_redirect_uri");
  }

  @Test
  void givenPerplexityOfficialEightCallbacks_whenRegistering_thenAllAreRegistered() {
    // given: official client metadata, exact hosts/paths only.
    var oauth = registeringOAuth();
    var redirects = List.of("https://www.perplexity.ai/rest/connections/oauth_callback",
        "https://www.perplexity.com/rest/connections/oauth_callback",
        "https://enterprise.perplexity.ai/rest/connections/oauth_callback",
        "https://enterprise.perplexity.com/rest/connections/oauth_callback",
        "https://staging.perplexity.ai/rest/connections/oauth_callback",
        "https://staging.perplexity.com/rest/connections/oauth_callback",
        "https://testing.perplexity.ai/rest/connections/oauth_callback",
        "https://testing.perplexity.com/rest/connections/oauth_callback");

    // when / then
    assertThat(oauth.register(Map.of("redirect_uris", redirects)).get("redirect_uris"))
        .isEqualTo(redirects);
    assertThat(oauth.allowedRedirect("https://evil.perplexity.ai/rest/connections/oauth_callback")).isFalse();
  }

  private McpOAuth registeringOAuth() {
    var db = mock(JdbcTemplate.class);
    var oauth = new McpOAuth(db, null, null, JsonMapper.builder().build());
    ReflectionTestUtils.setField(oauth, "enabled", true);
    ReflectionTestUtils.setField(oauth, "redirects", List.of());
    when(db.queryForObject("SELECT COUNT(*) FROM mcp_clients", Long.class)).thenReturn(0L);
    return oauth;
  }

  private static List<String> googleConnectorRedirects() {
    return List.of(
        "https://oauth-redirect.googleusercontent.com/r/example",
        "https://oauth-redirect-sandbox.googleusercontent.com/r/example",
        "https://oauth-redirect-test.googleusercontent.com/r/example",
        "https://oauth-redirect.googleusercontent.com/a/example",
        "https://oauth-redirect-sandbox.googleusercontent.com/a/example",
        "https://oauth-redirect-test.googleusercontent.com/a/example");
  }

  @Test
  void givenLookalikeGoogleAddresses_whenChecked_thenRejected() {
    // given
    var oauth = oauth(List.of(), List.of());
    var rejected = List.of(
        "http://oauth-redirect.googleusercontent.com/r/x",
        "https://oauth-redirect.googleusercontent.com.evil.example/r/x",
        "https://evil-oauth-redirect.googleusercontent.com/r/x",
        "https://oauth-redirect.googleusercontent.com/r/x/y",
        "https://oauth-redirect.googleusercontent.com/r/x?next=evil",
        "https://oauth-redirect.googleusercontent.com/z/x",
        "https://user@oauth-redirect.googleusercontent.com/r/x");

    // when / then
    for (String value : rejected) assertThat(oauth.allowedRedirect(value)).as(value).isFalse();
  }

  @Test
  void givenSecretAuthMethodRequests_whenChecked_thenAcceptedAsPublicButUnknownRejected() {
    // given / when / then: 비밀값 방식 요청도 받아 공개 클라이언트로 등록한다.
    assertThat(McpOAuth.PUBLIC_AUTH_REQUESTS).contains("none", "client_secret_post", "client_secret_basic");
    assertThat(McpOAuth.PUBLIC_AUTH_REQUESTS).doesNotContain("private_key_jwt", "tls_client_auth");
  }

  @Test
  void givenGoogleRelayCallback_whenConsentCspBuilt_thenSecondGoogleHopIsAllowed() {
    // given
    String relay = "https://oauth-redirect.googleusercontent.com/r/user_bound_custom-mcp-x";

    // when
    String google = McpOAuthController.formActionTargets(relay);
    String claude = McpOAuthController.formActionTargets("https://claude.ai/api/mcp/auth_callback");

    // then
    assertThat(google).contains("https://oauth-redirect.googleusercontent.com", "https://*.google.com");
    assertThat(claude).isEqualTo("https://claude.ai");
  }

  @Test
  void givenSecretMethodRequest_whenRegistrationBuilt_thenSecretAndMethodReturned() {
    // given
    var uris = List.of("https://oauth-redirect.googleusercontent.com/r/user_bound_custom-mcp-abc");

    // when
    var secret = McpOAuth.registration("id1", "Gemini", uris, "client_secret_post", "s3cret");
    var open = McpOAuth.registration("id2", "Claude", uris, "none", "unused");

    // then
    assertThat(secret).containsEntry("token_endpoint_auth_method", "client_secret_post")
        .containsEntry("client_secret", "s3cret").containsEntry("client_secret_expires_at", 0);
    assertThat(open).containsEntry("token_endpoint_auth_method", "none").doesNotContainKey("client_secret");
  }
}
