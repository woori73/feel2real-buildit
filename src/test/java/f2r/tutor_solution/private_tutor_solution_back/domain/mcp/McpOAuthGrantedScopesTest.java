package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import tools.jackson.databind.json.JsonMapper;

/**
 * 동의 화면은 요청 scope가 아니라 이 계정이 허용할 수 있는 범위 전체를 보여 주고, 원장이 고른 범위를 그대로 발급한다.
 * (scope 칸이 없는 비서가 scope=studio:read 하나만 보내도 원장이 다른 범위를 고를 수 있어야 한다.)
 */
class McpOAuthGrantedScopesTest {
  static final String BASE = "https://feel2real.co.kr";
  static final String CLIENT = "f2r-meta-ai";
  static final String CALLBACK = "https://agent.meta.ai/api/hatch/oauth/callback";
  static final String VERIFIER = "v".repeat(43);
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(7L, "synthetic-admin", "ADMIN", "stamp-7");
  static final AuthenticatedPrincipal STUDENT = new AuthenticatedPrincipal(8L, "synthetic-student", "STUDENT", "stamp-8");

  final JdbcTemplate db = mock(JdbcTemplate.class);
  final UserRepository users = mock(UserRepository.class);
  final AdminSessionValidator stamps = mock(AdminSessionValidator.class);
  /** 테이블 이름 → (첫 번째 키 → 행). DB 대신 메모리에 둔다. */
  final Map<String, Map<String, Map<String, Object>>> tables = new HashMap<>();

  McpOAuth oauth() {
    var oauth = new McpOAuth(db, users, stamps, JsonMapper.builder().build());
    ReflectionTestUtils.setField(oauth, "enabled", true);
    ReflectionTestUtils.setField(oauth, "base", BASE);
    ReflectionTestUtils.setField(oauth, "redirects", List.of("https://claude.ai/api/mcp/auth_callback"));
    ReflectionTestUtils.setField(oauth, "assistantRedirects", List.<String>of());
    tables.computeIfAbsent("mcp_clients", k -> new HashMap<>())
        .put(CLIENT, Map.of("id", CLIENT, "name", "Muse (Meta AI)", "redirect_uris", "[\"" + CALLBACK + "\"]"));
    when(db.queryForList(anyString(), any(Object[].class)))
        .thenAnswer(inv -> {
          String sql = inv.getArgument(0);
          String table = sql.replaceAll("(?s).*FROM (mcp_[a-z]+).*", "$1");
          var row = tables.getOrDefault(table, Map.of()).get(String.valueOf((Object) inv.getArgument(1)));
          return row == null ? List.of() : List.of(row);
        });
    when(db.update(anyString(), any(Object[].class)))
        .thenAnswer(inv -> {
          String sql = inv.getArgument(0);
          Object[] a = java.util.Arrays.copyOfRange(inv.getArguments(), 1, inv.getArguments().length);
          if (sql.startsWith("INSERT INTO mcp_pending"))
            put("mcp_pending", a[0], Map.of("hash", a[0], "user_id", a[1], "request_json", a[2]));
          else if (sql.startsWith("INSERT INTO mcp_grants")) {
            var g = new HashMap<String, Object>();
            g.put("id", a[0]); g.put("user_id", a[1]); g.put("client_id", a[2]); g.put("credential_stamp", a[3]);
            g.put("user_role", a[4]); g.put("scopes", a[5]); g.put("expires_at", a[6]); g.put("revoked", false);
            g.put("created_at", Timestamp.from(Instant.now()));
            put("mcp_grants", a[0], g);
          } else if (sql.startsWith("INSERT INTO mcp_codes"))
            put("mcp_codes", a[0], Map.of("hash", a[0], "grant_id", a[1], "redirect_uri", a[2], "challenge", a[3], "resource", a[4]));
          return 1;
        });
    when(users.findById(7L)).thenReturn(Optional.of(User.builder()
        .loginId("synthetic-admin").password("{synthetic}").name("테스트").nickname("t").role(Role.ADMIN).build()));
    when(users.findById(8L)).thenReturn(Optional.of(User.builder()
        .loginId("synthetic-student").password("{synthetic}").name("테스트").nickname("s").role(Role.STUDENT).build()));
    when(stamps.stampFor(7L)).thenReturn("stamp-7");
    when(stamps.stampFor(8L)).thenReturn("stamp-8");
    return oauth;
  }

  void put(String table, Object key, Map<String, Object> row) {
    tables.computeIfAbsent(table, k -> new HashMap<>()).put(String.valueOf(key), row);
  }

  /** Muse가 실제로 보내는 모양: scope=studio:read 하나. */
  static Map<String, String> museQuery() {
    var q = new LinkedHashMap<String, String>();
    q.put("response_type", "code");
    q.put("client_id", CLIENT);
    q.put("redirect_uri", CALLBACK);
    q.put("scope", "studio:read");
    q.put("resource", BASE + "/mcp");
    q.put("state", "st-1");
    q.put("code_challenge_method", "S256");
    q.put("code_challenge", McpOAuth.challenge(VERIFIER));
    return q;
  }

  /** 동의 → 코드 → 토큰 교환까지. */
  Map<String, Object> consentAndExchange(McpOAuth oauth, AuthenticatedPrincipal p, Set<String> selected) {
    String callback = oauth.authorize(p, oauth.pending(p, museQuery()), selected, true);
    String code = java.net.URLDecoder.decode(
        callback.replaceAll(".*[?&]code=([^&]+).*", "$1"), java.nio.charset.StandardCharsets.UTF_8);
    var t = new LinkedHashMap<String, String>();
    t.put("grant_type", "authorization_code");
    t.put("code", code);
    t.put("code_verifier", VERIFIER);
    t.put("redirect_uri", CALLBACK);
    t.put("resource", BASE + "/mcp");
    t.put("client_id", CLIENT);
    return oauth.token(t);
  }

  @Test
  void givenRequestWithOnlyStudioRead_whenConsentPageOpened_thenAllGrantableScopesShownAndStudioReadPreChecked() {
    // given
    var oauth = oauth();
    var controller = new McpOAuthController(oauth, null);
    var model = new ExtendedModelMap();

    // when
    controller.consent(ADMIN, museQuery(), model, new MockHttpServletResponse());

    // then
    @SuppressWarnings("unchecked")
    var shown = (List<String>) model.get("scopes");
    @SuppressWarnings("unchecked")
    var checked = (Set<String>) model.get("checkedScopes");
    assertThat(shown).containsExactlyElementsOf(oauth.scopes(ADMIN)).contains("coord:draft", "wiki:read");
    assertThat(checked).containsExactlyInAnyOrder("studio:read", "offline_access");
    assertThat(model.get("codiScopes")).as("Muse에는 코디 묶음 버튼 없음").isEqualTo(List.of());
  }

  @Test
  void givenClaudeConnectorOrCodiApp_whenCheckingQuickButton_thenOnlyThoseGetCodiPreset() {
    // given
    String claude = "https://claude.ai/api/mcp/auth_callback";
    String chatgpt = "https://chatgpt.com/connector_platform_oauth_redirect";

    // when / then
    assertThat(McpOAuthController.codiQuickClient("dcr-client-1", claude)).isTrue();
    assertThat(McpOAuthController.codiQuickClient(CodiAgentConsent.CLIENT, "https://feel2real.co.kr/codi/agent/authorized")).isTrue();
    assertThat(McpOAuthController.codiQuickClient(CLIENT, CALLBACK)).isFalse();
    assertThat(McpOAuthController.codiQuickClient("dcr-client-2", chatgpt)).isFalse();
  }

  @Test
  void givenClaudeConnectorRequest_whenConsentPageOpened_thenCodiPresetOffered() {
    // given: Claude 앱 맞춤 커넥터(동적 등록 client)
    var oauth = oauth();
    String claude = "https://claude.ai/api/mcp/auth_callback";
    ReflectionTestUtils.setField(oauth, "redirects", List.of(claude));
    put("mcp_clients", "dcr-claude", Map.of("id", "dcr-claude", "name", "Claude", "redirect_uris", "[\"" + claude + "\"]"));
    var q = museQuery();
    q.put("client_id", "dcr-claude");
    q.put("redirect_uri", claude);
    var model = new ExtendedModelMap();

    // when
    new McpOAuthController(oauth, null).consent(ADMIN, q, model, new MockHttpServletResponse());

    // then
    @SuppressWarnings("unchecked")
    var shown = (List<String>) model.get("scopes");
    assertThat(model.get("codiScopes")).isEqualTo(McpOAuthController.codiScopes(shown));
    assertThat((List<?>) model.get("codiScopes")).isNotEmpty();
  }

  @Test
  void givenPcAddress_whenConsentPageOpened_thenOneButtonWithOnlyPcScopes() {
    // given: 어느 비서든 PC 코디 전용 주소로 연결
    var oauth = oauth();
    var q = museQuery();
    q.put("resource", BASE + "/mcp/pc");
    q.put("scope", "coord:draft offline_access");
    var model = new ExtendedModelMap();

    // when
    new McpOAuthController(oauth, null).consent(ADMIN, q, model, new MockHttpServletResponse());

    // then
    assertThat(model.get("pc")).isEqualTo(true);
    assertThat(model.get("codiScopes")).isEqualTo(List.of("coord:draft", "offline_access"));
    assertThat(McpOAuthController.pcScopes(List.of("offline_access"))).isEmpty();
  }

  @Test
  void givenRequestedScopes_whenPreChecking_thenRequestedPlusAutoRenewWithinGrantable() {
    // given
    var grantable = List.of("catalog:read", "studio:read", "wiki:read", "offline_access");

    // when
    var requestedOnly = McpOAuthController.preChecked("studio:read", grantable);
    var noRequest = McpOAuthController.preChecked("", grantable);
    var outsideGrantable = McpOAuthController.preChecked("coord:draft wiki:read", grantable);
    var noAutoRenew = McpOAuthController.preChecked("studio:read", List.of("studio:read"));

    // then
    assertThat(requestedOnly).containsExactly("studio:read", "offline_access");
    assertThat(noRequest).containsExactly("catalog:read", "studio:read", "offline_access");
    assertThat(outsideGrantable).containsExactly("wiki:read", "offline_access");
    assertThat(noAutoRenew).containsExactly("studio:read");
  }

  @Test
  void givenRequestOnlyStudioRead_whenOwnerSelectsCoordDraftOnly_thenTokenScopeIsCoordDraftWithoutRefresh() {
    // given
    var oauth = oauth();

    // when
    var out = consentAndExchange(oauth, ADMIN, Set.of("coord:draft"));

    // then
    assertThat(out).containsEntry("scope", "coord:draft").doesNotContainKey("refresh_token");
    assertThat(tables.get("mcp_grants").values()).singleElement()
        .satisfies(g -> assertThat(g).containsEntry("scopes", "coord:draft"));
  }

  @Test
  void givenRequestOnlyStudioRead_whenOwnerSelectsWikiAndAutoRenew_thenTokenCarriesSelectionAndRefreshKeepsIt() {
    // given
    var oauth = oauth();
    var first = consentAndExchange(oauth, ADMIN, Set.of("wiki:read", "offline_access"));
    String grantId = (String) tables.get("mcp_grants").values().iterator().next().get("id");
    String refresh = (String) first.get("refresh_token");
    put("mcp_tokens", McpOAuth.hash(refresh), Map.of(
        "hash", McpOAuth.hash(refresh), "grant_id", grantId, "kind", "REFRESH",
        "expires_at", Timestamp.from(Instant.now().plusSeconds(3600))));
    var r = new LinkedHashMap<String, String>();
    r.put("grant_type", "refresh_token");
    r.put("refresh_token", refresh);
    r.put("resource", BASE + "/mcp");
    r.put("client_id", CLIENT);

    // when
    var renewed = oauth.token(r);

    // then
    assertThat(first).containsEntry("scope", "offline_access wiki:read").containsKey("refresh_token");
    assertThat(renewed).containsEntry("scope", "offline_access wiki:read").containsKey("refresh_token");
    assertThat(oauth.refreshTicketIdentity(grantId).scopes()).containsExactlyInAnyOrder("wiki:read", "offline_access");
  }

  @Test
  void givenScopeOutsideWhatThisAccountMayGrant_whenAuthorizing_thenInvalidScope() {
    // given: 학생 계정은 coord:draft를 줄 수 없다
    var oauth = oauth();
    String nonce = oauth.pending(STUDENT, museQuery());

    // when / then
    assertThat(oauth.scopes(STUDENT)).doesNotContain("coord:draft");
    assertThatThrownBy(() -> oauth.authorize(STUDENT, nonce, Set.of("coord:draft"), true))
        .hasMessageContaining("invalid_scope");
    assertThatThrownBy(() -> oauth.authorize(STUDENT, nonce, Set.of("unknown:scope"), true))
        .hasMessageContaining("invalid_scope");
    assertThatThrownBy(() -> oauth.authorize(STUDENT, nonce, Set.of(), true))
        .hasMessageContaining("invalid_scope");
  }

  @Test
  void givenAllowedScopesConfig_whenOwnerSelectsScopeOutsideIt_thenInvalidScope() {
    // given: 운영 허용 목록이 studio:read·offline_access만
    var oauth = oauth();
    ReflectionTestUtils.setField(oauth, "allowedScopes", "studio:read offline_access");
    String nonce = oauth.pending(ADMIN, museQuery());

    // when / then
    assertThatThrownBy(() -> oauth.authorize(ADMIN, nonce, Set.of("wiki:read"), true))
        .hasMessageContaining("invalid_scope");
  }

  @Test
  void givenSensitiveScopeNotRequested_whenSelectedWithoutAcknowledgement_thenStillRejected() {
    // given
    var oauth = oauth();
    String nonce = oauth.pending(ADMIN, museQuery());

    // when / then
    assertThatThrownBy(() -> oauth.authorize(ADMIN, nonce, Set.of("coord:draft"), false))
        .hasMessageContaining("sensitive_data_acknowledgement_required");
    assertThat(tables.getOrDefault("mcp_grants", Map.of())).isEmpty();
  }

  @Test
  void givenUnknownScopeInRequest_whenValidating_thenInvalidScope() {
    // given
    var oauth = oauth();
    var q = museQuery();
    q.put("scope", "studio:read made:up");

    // when / then
    assertThatThrownBy(() -> oauth.validateAuthorization(q)).hasMessageContaining("invalid_scope");
  }

  static final String JIPIJIGI = BASE + "/mcp/jipijigi";

  static Map<String, String> jipijigiQuery() {
    var q = museQuery();
    q.put("resource", JIPIJIGI);
    return q;
  }

  @Test
  void givenJipijigiAddress_whenOwnerOpensConsent_thenOnlyJipijigiButtonAndName() {
    // given
    var oauth = oauth();
    var model = new ExtendedModelMap();

    // when
    new McpOAuthController(oauth, null).consent(ADMIN, jipijigiQuery(), model, new MockHttpServletResponse());

    // then
    assertThat(model.get("serverName")).isEqualTo("F2R 지피지기");
    assertThat(model.get("jipijigi")).isEqualTo(true);
    assertThat(model.get("memberScopes")).isEqualTo(List.of("newstart:read", "offline_access"));
    assertThat(model.get("codiScopes")).isEqualTo(List.of());
  }

  @Test
  void givenJipijigiAddress_whenNonMemberOpensConsent_thenNothingToGrant() {
    // given: 감사회원 확인을 하지 않은 계정
    var oauth = oauth();
    var model = new ExtendedModelMap();

    // when
    new McpOAuthController(oauth, null).consent(STUDENT, jipijigiQuery(), model, new MockHttpServletResponse());

    // then
    assertThat(model.get("jipijigi")).isEqualTo(true);
    assertThat(model.get("memberScopes")).isEqualTo(List.of());
  }

  @Test
  void givenMemberAccount_whenOpeningGeneralAddress_thenOnlyJipijigiScreenAndScopes() {
    // given: 주소에서 지피지기를 떼고 /mcp로 연결한 회원 계정
    var oauth = oauth();
    var model = new ExtendedModelMap();

    // when
    new McpOAuthController(oauth, null).consent(STUDENT, museQuery(), model, new MockHttpServletResponse());

    // then
    assertThat(model.get("jipijigi")).isEqualTo(true);
    assertThat(model.get("serverName")).isEqualTo("F2R 지피지기");
    assertThat(oauth.scopes(STUDENT)).containsExactlyInAnyOrder("newstart:read", "phone:member", "offline_access");
    assertThatThrownBy(() -> oauth.authorize(STUDENT, oauth.pending(STUDENT, museQuery()), Set.of("catalog:read"), true))
        .hasMessageContaining("invalid_scope");
  }

  @Test
  void givenStudioOperatorWithMemberRole_whenListingScopes_thenStudioScopesStay() {
    // given: 등급은 STUDENT지만 제작소 운영 계정
    var oauth = oauth();
    var guard = mock(f2r.tutor_solution.private_tutor_solution_back.domain.studio.StudioAccessGuard.class);
    when(guard.isOperator(STUDENT)).thenReturn(true);
    ReflectionTestUtils.setField(oauth, "studioGuard", guard);

    // when
    var scopes = oauth.scopes(STUDENT);

    // then
    assertThat(scopes).contains("studio:read", "studio:propose", "originals:read");
    assertThat(oauth.memberAccount(STUDENT)).isFalse();
  }

  @Test
  void givenMemberGrantMadeWide_whenUsedAgain_thenOnlyJipijigiScopesRemain() {
    // given: 고치기 전에 넓게 허용된 회원 연결
    var oauth = oauth();
    var g = new HashMap<String, Object>();
    g.put("id", "old"); g.put("user_id", 8L); g.put("user_role", "STUDENT"); g.put("credential_stamp", "stamp-8");
    g.put("scopes", "catalog:read inbox:write newstart:read offline_access studio:read"); g.put("revoked", false);
    g.put("expires_at", Timestamp.from(Instant.now().plusSeconds(600)));
    put("mcp_grants", "old", g);

    // when
    var scopes = oauth.refreshTicketIdentity("old").scopes();

    // then
    assertThat(scopes).containsExactlyInAnyOrder("newstart:read", "offline_access");
  }

  @Test
  void givenJipijigiAddress_whenConsentingAndExchanging_thenOnlyReadScopeAndSameAddressAccepted() {
    // given
    var oauth = oauth();
    var readOnly = Set.of("newstart:read", "offline_access");

    // when: 넓은 범위를 끼워 보내면 거절
    String wide = oauth.pending(ADMIN, jipijigiQuery());
    assertThatThrownBy(() -> oauth.authorize(ADMIN, wide, Set.of("newstart:read", "wiki:read"), true))
        .hasMessageContaining("invalid_scope");
    String callback = oauth.authorize(ADMIN, oauth.pending(ADMIN, jipijigiQuery()), readOnly, true);
    var t = new LinkedHashMap<String, String>();
    t.put("grant_type", "authorization_code");
    t.put("code", java.net.URLDecoder.decode(
        callback.replaceAll(".*[?&]code=([^&]+).*", "$1"), java.nio.charset.StandardCharsets.UTF_8));
    t.put("code_verifier", VERIFIER);
    t.put("redirect_uri", CALLBACK);
    t.put("client_id", CLIENT);

    // then: 다른 주소로 바꾸려 하면 거절, 같은 주소면 발급
    t.put("resource", BASE + "/mcp");
    assertThatThrownBy(() -> oauth.token(t)).hasMessageContaining("invalid_grant");
    t.put("resource", JIPIJIGI);
    assertThat(oauth.token(t)).containsEntry("scope", "newstart:read offline_access").containsKey("refresh_token");
  }

  @Test
  void givenRequestAddress_whenBuildingMetadata_thenEachAddressPointsToItself() {
    // given
    var oauth = oauth();

    // when
    var resource = (Map<?, ?>) new McpOAuthController(oauth, null).jipijigiResource();

    // then
    assertThat(resource.get("resource")).isEqualTo(JIPIJIGI);
    assertThat(resource.get("scopes_supported")).isEqualTo(McpOAuthController.memberScopes(oauth.scopes()));
    assertThat(oauth.resourceMetadata("/mcp/jipijigi")).isEqualTo(BASE + "/.well-known/oauth-protected-resource/mcp/jipijigi");
    var pc = (Map<?, ?>) new McpOAuthController(oauth, null).pcResource();
    assertThat(pc.get("resource")).isEqualTo(BASE + "/mcp/pc");
    assertThat(pc.get("scopes_supported")).isEqualTo(List.of(McpOAuth.COORD_DRAFT, "offline_access"));
    assertThat(oauth.resourceMetadata("/mcp/pc")).isEqualTo(BASE + "/.well-known/oauth-protected-resource/mcp/pc");
    assertThat(oauth.resourceMetadata("/mcp")).isEqualTo(BASE + "/.well-known/oauth-protected-resource/mcp");
    assertThat(oauth.resourceMetadata("/mcp/wiki")).isEqualTo(BASE + "/.well-known/oauth-protected-resource/mcp");
  }
}
