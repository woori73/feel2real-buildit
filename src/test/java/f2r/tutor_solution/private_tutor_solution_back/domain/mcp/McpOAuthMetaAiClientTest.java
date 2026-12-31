package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

/** Muse(Meta AI) 고정 공개 클라이언트 f2r-meta-ai(V1215)와 그 callback의 인가·토큰 교환. */
class McpOAuthMetaAiClientTest {
  static final String BASE = "https://feel2real.co.kr";
  static final String CLIENT = "f2r-meta-ai";
  static final String CALLBACK = "https://agent.meta.ai/api/hatch/oauth/callback";
  static final String VERIFIER = "v".repeat(43);

  final JdbcTemplate db = mock(JdbcTemplate.class);
  final UserRepository users = mock(UserRepository.class);
  final AdminSessionValidator stamps = mock(AdminSessionValidator.class);
  final Map<String, Map<String, Object>> clients = new HashMap<>();
  final Map<String, Map<String, Object>> codes = new HashMap<>();
  final Map<String, Map<String, Object>> grants = new HashMap<>();

  McpOAuth oauth(List<String> configuredAssistants) {
    var oauth = new McpOAuth(db, users, stamps, JsonMapper.builder().build());
    ReflectionTestUtils.setField(oauth, "enabled", true);
    ReflectionTestUtils.setField(oauth, "base", BASE);
    ReflectionTestUtils.setField(oauth, "redirects", List.of("https://claude.ai/api/mcp/auth_callback"));
    ReflectionTestUtils.setField(oauth, "assistantRedirects", configuredAssistants);
    when(db.queryForList(anyString(), any(Object[].class)))
        .thenAnswer(
            inv -> {
              String sql = inv.getArgument(0);
              Object key = inv.getArgument(1);
              Map<String, Map<String, Object>> table =
                  sql.contains("FROM mcp_clients") ? clients
                      : sql.contains("FROM mcp_codes") ? codes
                      : sql.contains("FROM mcp_grants") ? grants
                      : Map.of();
              var row = table.get(String.valueOf(key));
              return row == null ? List.of() : List.of(row);
            });
    return oauth;
  }

  void seedMetaAiClient() {
    // V1215와 같은 행
    clients.put(CLIENT, Map.of("id", CLIENT, "name", "Muse (Meta AI)", "redirect_uris", "[\"" + CALLBACK + "\"]"));
  }

  Map<String, String> authorizeQuery(String client, String redirect) {
    var q = new LinkedHashMap<String, String>();
    q.put("response_type", "code");
    q.put("client_id", client);
    q.put("redirect_uri", redirect);
    q.put("scope", "studio:read offline_access");
    q.put("resource", BASE + "/mcp");
    q.put("state", "st-1");
    q.put("code_challenge_method", "S256");
    q.put("code_challenge", McpOAuth.challenge(VERIFIER));
    return q;
  }

  /** 원장이 동의해 발급된 코드(서버가 만든 것과 같은 모양)를 넣어 둔다. */
  String issuedCode() {
    String code = "code-" + System.nanoTime();
    codes.put(McpOAuth.hash(code), Map.of(
        "hash", McpOAuth.hash(code), "grant_id", "g1",
        "challenge", McpOAuth.challenge(VERIFIER), "redirect_uri", CALLBACK, "resource", BASE + "/mcp"));
    var grant = new HashMap<String, Object>();
    grant.put("id", "g1");
    grant.put("client_id", CLIENT);
    grant.put("user_id", 7L);
    grant.put("user_role", "TUTOR");
    grant.put("credential_stamp", "stamp-7");
    grant.put("scopes", "studio:read offline_access");
    grant.put("revoked", false);
    grant.put("created_at", Timestamp.from(Instant.now()));
    grant.put("expires_at", Timestamp.from(Instant.now().plusSeconds(3600)));
    grants.put("g1", grant);
    when(users.findById(7L)).thenReturn(Optional.of(
        User.builder().loginId("synthetic-tutor").password("{synthetic}").name("테스트").nickname("t").role(Role.TUTOR).build()));
    when(stamps.stampFor(7L)).thenReturn("stamp-7");
    return code;
  }

  Map<String, String> tokenParams(String code) {
    var p = new LinkedHashMap<String, String>();
    p.put("grant_type", "authorization_code");
    p.put("code", code);
    p.put("code_verifier", VERIFIER);
    p.put("redirect_uri", CALLBACK);
    p.put("resource", BASE + "/mcp");
    p.put("client_id", CLIENT);
    return p;
  }

  static String basic(String id, String secret) {
    return "Basic " + Base64.getEncoder().encodeToString((id + ":" + secret).getBytes(StandardCharsets.UTF_8));
  }

  @Test
  void givenMetaAiClientAndEmptyEnv_whenAuthorizeWithMuseCallback_thenValidationPasses() {
    // given: 운영 env APP_MCP_ASSISTANT_REDIRECT_URIS가 비어 있어도
    var oauth = oauth(List.of());
    seedMetaAiClient();

    // when
    var result = oauth.validateAuthorization(authorizeQuery(CLIENT, CALLBACK));

    // then
    assertThat(result).containsEntry("client_id", CLIENT).containsEntry("redirect_uri", CALLBACK)
        .containsEntry("client_name", "Muse (Meta AI)").containsEntry("scope", "studio:read offline_access");
  }

  @Test
  void givenEnvListsOnlyAnotherAssistant_whenMuseCallbackChecked_thenBuiltInCallbackStillAllowed() {
    // given
    var oauth = oauth(List.of("https://assistant.example/oauth/callback"));

    // when / then
    assertThat(oauth.allowedRedirect(CALLBACK)).isTrue();
    assertThat(oauth.allowedRedirect("https://assistant.example/oauth/callback")).isTrue();
  }

  @Test
  void givenLoginIdTypedAsClientId_whenAuthorize_thenStillInvalidRedirectUri() {
    // given: 원장이 Client ID 칸에 관리자 로그인 ID를 넣은 경우(등록되지 않은 client)
    var oauth = oauth(List.of());
    seedMetaAiClient();

    // when / then
    assertThatThrownBy(() -> oauth.validateAuthorization(authorizeQuery("admin-f2r", CALLBACK)))
        .hasMessageContaining("invalid_redirect_uri");
  }

  @Test
  void givenOtherMetaAiPathsOrHttp_whenChecked_thenRejected() {
    // given
    var oauth = oauth(List.of());
    seedMetaAiClient();

    // when / then
    for (String other : List.of(
        "https://agent.meta.ai/api/hatch/oauth/callback2",
        "https://agent.meta.ai/api/other/callback",
        "https://agent.meta.ai/api/hatch/oauth/callback?x=1",
        "http://agent.meta.ai/api/hatch/oauth/callback",
        "https://meta.ai/api/hatch/oauth/callback")) {
      assertThat(oauth.allowedRedirect(other)).as(other).isFalse();
      assertThatThrownBy(() -> oauth.validateAuthorization(authorizeQuery(CLIENT, other)))
          .as(other).hasMessageContaining("invalid_redirect_uri");
    }
  }

  @Test
  void givenMuseCallback_whenPkceMissingOrResourceWrong_thenInvalidRequest() {
    // given
    var oauth = oauth(List.of());
    seedMetaAiClient();
    var plain = authorizeQuery(CLIENT, CALLBACK);
    plain.put("code_challenge_method", "plain");
    var wrongResource = authorizeQuery(CLIENT, CALLBACK);
    wrongResource.put("resource", "https://agent.meta.ai/mcp");

    // when / then
    assertThatThrownBy(() -> oauth.validateAuthorization(plain)).hasMessageContaining("invalid_request");
    assertThatThrownBy(() -> oauth.validateAuthorization(wrongResource)).hasMessageContaining("invalid_request");
  }

  @Test
  void givenPublicClientWithoutSecret_whenTokenExchanged_thenTokensIssued() {
    // given
    var oauth = oauth(List.of());
    String code = issuedCode();

    // when
    var out = oauth.token(McpOAuth.publicClientParams(tokenParams(code), null));

    // then
    assertThat(out).containsKeys("access_token", "refresh_token").containsEntry("token_type", "Bearer");
  }

  @Test
  void givenClientSecretPost_whenTokenExchanged_thenSecretIgnoredAndTokensIssued() {
    // given
    var oauth = oauth(List.of());
    var params = tokenParams(issuedCode());
    params.put("client_secret", "anything-muse-sends");

    // when
    var cleaned = McpOAuth.publicClientParams(params, null);
    var out = oauth.token(cleaned);

    // then
    assertThat(cleaned).doesNotContainKey("client_secret");
    assertThat(out).containsKey("access_token");
  }

  @Test
  void givenClientSecretBasic_whenTokenExchanged_thenClientIdReadFromHeaderAndTokensIssued() {
    // given: client_id는 본문에 없고 Authorization: Basic에만 있다
    var oauth = oauth(List.of());
    var params = tokenParams(issuedCode());
    params.remove("client_id");

    // when
    var out = oauth.token(McpOAuth.publicClientParams(params, basic(CLIENT, "")));

    // then
    assertThat(out).containsKey("access_token");
  }

  @Test
  void givenSecretButWrongVerifier_whenTokenExchanged_thenPkceStillRejects() {
    // given
    var oauth = oauth(List.of());
    var params = tokenParams(issuedCode());
    params.put("code_verifier", "w".repeat(43));
    params.put("client_secret", "s");

    // when / then
    assertThatThrownBy(() -> oauth.token(McpOAuth.publicClientParams(params, basic(CLIENT, "s"))))
        .hasMessageContaining("invalid_grant");
  }

  @Test
  void givenBasicClientDiffersFromBodyClient_whenCleaned_thenInvalidClient() {
    // given
    var params = tokenParams("c");

    // when / then
    assertThatThrownBy(() -> McpOAuth.publicClientParams(params, basic("admin-f2r", "x")))
        .hasMessageContaining("invalid_client");
    assertThatThrownBy(() -> McpOAuth.publicClientParams(params, "Basic !!!not-base64"))
        .hasMessageContaining("invalid_client");
  }

  @Test
  void givenCodeIssuedToMuse_whenAnotherClientExchanges_thenInvalidClient() {
    // given
    var oauth = oauth(List.of());
    var params = tokenParams(issuedCode());
    params.put("client_id", "admin-f2r");

    // when / then
    assertThatThrownBy(() -> oauth.token(McpOAuth.publicClientParams(params, null)))
        .hasMessageContaining("invalid_client");
  }

  @Test
  void givenBearerHeader_whenCleaned_thenParamsUnchangedExceptSecret() {
    // given
    var params = tokenParams("c");

    // when
    var cleaned = McpOAuth.publicClientParams(params, "Bearer abc");

    // then
    assertThat(cleaned).isEqualTo(params);
  }

  @Test
  void acceptsLongStateFromGoogleRelay() {
    // given: 구글 중계처럼 1,000자가 넘는 state와 지피지기 주소
    var oauth = oauth(List.of());
    seedMetaAiClient();
    var q = authorizeQuery(CLIENT, CALLBACK);
    q.put("resource", BASE + "/mcp/jipijigi");
    q.put("state", "s".repeat(3000));

    // when
    var details = oauth.validateAuthorization(q);

    // then: state를 그대로 돌려준다
    assertThat(details.get("state")).hasSize(3000);
    assertThat(details.get("resource")).isEqualTo(BASE + "/mcp/jipijigi");
  }

  @Test
  void rejectsEachMalformedAuthorizationField() {
    // given
    var oauth = oauth(List.of());
    seedMetaAiClient();
    var wrong = Map.of(
        "response_type", "token",
        "code_challenge_method", "plain",
        "code_challenge", "short",
        "state", "s".repeat(McpOAuth.MAX_STATE + 1),
        "resource", "https://example.com/mcp");

    wrong.forEach((field, value) -> {
      // when
      var q = authorizeQuery(CLIENT, CALLBACK);
      q.put(field, value);

      // then
      assertThatThrownBy(() -> oauth.validateAuthorization(q)).as(field).hasMessageContaining("invalid_request");
    });
  }

  @Test
  void logsResourceWithoutQueryOrControlCharacters() {
    // given / when / then
    assertThat(McpOAuth.loggable(null)).isEqualTo("(none)");
    assertThat(McpOAuth.loggable(BASE + "/mcp?token=abc")).isEqualTo(BASE + "/mcp");
    assertThat(McpOAuth.loggable("a\nb")).isEqualTo("a_b");
    assertThat(McpOAuth.loggable("a".repeat(300))).hasSize(200);
  }
}
