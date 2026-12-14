package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("운영(prd) 허용 범위 — 읽기 범위 전체와 지피지기·입시상담 (2026-12-14 원장 결정)")
class McpProductionReadScopesTest {
  final AuthenticatedPrincipal admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");

  @Test
  @DisplayName("given prd 기본 허용 목록 when 읽기 then 기존 쓰기 범위를 그대로 두고 읽기 범위 전체가 들어 있다")
  void productionDefaultHasEveryReadScope() throws Exception {
    // given
    var allowed = List.of(CodiWikiProductionScopeTest.productionAllowedScopes().split(" "));

    // when
    var oauth = CodiWikiProductionScopeTest.production();

    // then
    assertThat(allowed).containsAll(McpOAuth.SCOPES).contains("newstart:read", "admissions:read")
        .containsSubsequence("studio:read", "studio:propose", "originals:read", "offline_access", "academy-move:write",
            "student-roster:read", "easy-collect:write", "cafe:write", "parent-notice:draft", "inbox:write",
            "device:control", "coord:draft", "academy:manage", "assistant-room:write", "wiki:read");
    assertThat(oauth.scopes()).contains("newstart:read", "admissions:read");
  }

  @Test
  @DisplayName("given prd 설정 when 코디 묶음(커넥터 한 번 연결) then 지피지기와 입시상담이 함께 들어 있다")
  void codiPresetHasNewstartAndAdmissions() throws Exception {
    // given
    var oauth = CodiWikiProductionScopeTest.production();

    // when
    var preset = McpOAuthController.codiScopes(oauth.scopes(admin));

    // then
    assertThat(preset).contains("newstart:read", "admissions:read", "wiki:read", McpOAuth.COORD_DRAFT);
  }

  @Test
  @DisplayName("given prd 설정과 newstart:read 동의 관리자 when 도구 목록 then 지피지기 도구가 보인다")
  void newstartToolsListedInProduction() throws Exception {
    // given
    var gateway = new McpGateway(null, CodiWikiProductionScopeTest.production(), null, null, null, null, null);
    var identity = new McpOAuth.Identity("g", admin, java.util.Set.of("newstart:read"));

    // when
    var names = gateway.tools(identity).stream().map(t -> (String) t.get("name")).toList();

    // then
    assertThat(names).contains(McpNewstartTools.SEARCH, McpNewstartTools.READ, McpGateway.ADMISSIONS_SEARCH);
  }
}
