package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class McpCodiScopesTest {

  @Test
  void givenAllowedScopes_whenPickingCodiScopes_thenKeepOnlyPresetInPresetOrder() {
    // given
    var allowed = List.of("offline_access", "originals:read", "coord:draft", "studio:propose", "catalog:read", "cafe:write");
    // when
    var picked = McpOAuthController.codiScopes(allowed);
    // then
    assertThat(picked).containsExactly("catalog:read", "coord:draft", "offline_access");
  }

  @Test
  void givenSensitiveExtras_whenReadingPreset_thenPresetLeavesThemOut() {
    // given
    var excluded = List.of("originals:read", "studio:propose", "cafe:write", "academy-move:write", "student-roster:read", "easy:read", "members:read", "academy:read");
    // when
    var preset = McpOAuthController.CODI_PRESET;
    // then
    assertThat(preset).doesNotContainAnyElementsOf(excluded).contains("offline_access");
  }
}
