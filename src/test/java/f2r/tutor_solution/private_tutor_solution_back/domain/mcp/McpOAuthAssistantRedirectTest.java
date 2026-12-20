package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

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
