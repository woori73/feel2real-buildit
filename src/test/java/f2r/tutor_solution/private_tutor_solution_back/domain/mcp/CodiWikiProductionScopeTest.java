package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.io.InputStream;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.json.JsonMapper;

/** 운영(prd) 설정에서 코디가 내신 Wiki를 읽을 수 있는지: 허용 목록 · 코디 묶음 · 도구 목록 · 예전 연결의 재동의. */
class CodiWikiProductionScopeTest {
  final JsonMapper json = JsonMapper.builder().build();
  final AuthenticatedPrincipal admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");

  /** application-prd.yaml의 app.mcp.allowed-scopes 기본값(환경변수 APP_MCP_ALLOWED_SCOPES가 없을 때 쓰는 값). */
  @SuppressWarnings("unchecked")
  static String productionAllowedScopes() throws Exception {
    try (InputStream in = CodiWikiProductionScopeTest.class.getResourceAsStream("/config/application-prd.yaml")) {
      Map<String, Object> root = new Yaml().load(in);
      var mcp = (Map<String, Object>) ((Map<String, Object>) root.get("app")).get("mcp");
      var matcher = Pattern.compile("^\\$\\{APP_MCP_ALLOWED_SCOPES:(.*)}$").matcher((String) mcp.get("allowed-scopes"));
      assertThat(matcher.matches()).isTrue();
      return matcher.group(1);
    }
  }

  static McpOAuth production() throws Exception {
    var oauth = new McpOAuth(null, null, null, null);
    ReflectionTestUtils.setField(oauth, "allowedScopes", productionAllowedScopes());
    return oauth;
  }

  @Test
  void givenProductionConfig_whenListingScopes_thenWikiReadIsOfferedAndInCodiPreset() throws Exception {
    // given
    var oauth = production();
    // when
    var offered = oauth.scopes();
    var codi = McpOAuthController.codiScopes(oauth.scopes(admin));
    // then
    assertThat(offered).contains("wiki:read");
    assertThat(oauth.scopeAllowed("wiki:read")).isTrue();
    assertThat(codi).contains("wiki:read", McpOAuth.COORD_DRAFT);
  }

  @Test
  void givenProductionConfigAndAdminGrantWithWikiRead_whenCodiListsWikiTools_thenWikiReadToolsAreAttached() throws Exception {
    // given
    var oauth = production();
    var wiki = mock(CodiWikiScope.class);
    var listed = json.createObjectNode();
    var tools = listed.putArray("tools");
    for (String name : List.of("get_final_context", "get_jikbo_context", "get_material_pages", "list_exam_contexts"))
      tools.addObject().put("name", name);
    when(wiki.rpc(any(), eq("list"), eq(""), any())).thenReturn(listed);
    var codi = new CodiAgentMcp(oauth, mock(McpGateway.class), mock(CodiAppAccess.class), json, Clock.systemUTC());
    ReflectionTestUtils.setField(codi, "wiki", wiki);
    var granted = new McpOAuth.Identity("grant", admin, Set.of(McpOAuth.COORD_DRAFT, "wiki:read"));
    var oldGrant = new McpOAuth.Identity("old", admin, Set.of(McpOAuth.COORD_DRAFT));

    // when
    var attached = codi.wikiTools(granted);
    var withoutConsent = codi.wikiTools(oldGrant);

    // then
    assertThat(attached.valueStream().map(t -> t.path("name").asText()).toList())
        .contains("get_final_context", "get_jikbo_context", "get_material_pages");
    assertThat(withoutConsent.isEmpty()).isTrue();
  }

  @Test
  void givenCodiGrantIssuedBeforeWikiReadWasAllowed_whenOpeningTurn_thenScreenAsksForConsentAgain() throws Exception {
    // given
    var real = production();
    var oauth = mock(McpOAuth.class);
    var access = mock(CodiAppAccess.class);
    when(oauth.scopes(admin)).thenReturn(real.scopes(admin));
    when(access.requireAcademy(admin)).thenReturn(12L);
    var preset = Set.copyOf(McpOAuthController.codiScopes(real.scopes(admin)));
    var withoutWiki = new java.util.HashSet<>(preset);
    withoutWiki.remove("wiki:read");
    when(oauth.refreshTicketIdentity("old")).thenReturn(new McpOAuth.Identity("old", admin, Set.copyOf(withoutWiki)));
    when(oauth.refreshTicketIdentity("new")).thenReturn(new McpOAuth.Identity("new", admin, preset));
    var codi = new CodiAgentMcp(oauth, mock(McpGateway.class), access, json, Clock.systemUTC());

    // when
    try (var old = codi.open(admin, 12L, "old"); var renewed = codi.open(admin, 12L, "new")) {
      // then
      assertThat(old.hasCoordinatorAccess()).isTrue();
      assertThat(old.hasCodiPreset()).isFalse();
      assertThat(renewed.hasCodiPreset()).isTrue();
    }
  }
}
