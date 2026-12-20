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
  void givenOwnerGeminiConnectorCallback_whenChecked_thenOnlyThatExactAddressIsAllowed() {
    // given
    var oauth = oauth(List.of(), List.of());
    String gemini = "https://oauth-redirect.googleusercontent.com/r/user_bound_custom-mcp-5de915a41405defa844be276";

    // when / then
    assertThat(oauth.allowedRedirect(gemini)).isTrue();
    assertThat(oauth.allowedRedirect("https://oauth-redirect.googleusercontent.com/r/user_bound_custom-mcp-other")).isFalse();
  }
}
