package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class AskDispatchTableTest {

  @Test
  void givenBundledFile_whenLoading_thenEveryAvailableAppHasARouteAndUnknownFallsBackToTyping() {
    // given
    var table = new AskDispatchTable();
    var catalog = new AssistantCatalog();

    // when / then
    for (var entry : catalog.entries()) {
      if (entry.status() != AssistantCatalog.Status.AVAILABLE || entry.androidPackage() == null
          || entry.join() == AssistantCatalog.Join.RELAY) continue;
      assertThat(table.route(entry.id()).note()).as(entry.id()).isNotEqualTo("표에 없는 비서");
    }
    assertThat(table.route("없는비서").method()).isEqualTo(AskDispatchTable.Method.UI_TYPE);
    assertThat(table.route(" Claude ").id()).isEqualTo("claude");
  }

  @Test
  void givenBadMethodOrDuplicate_whenValidating_thenFailsAtStartup() {
    // given
    var badMethod = new AskDispatchTable.FileShape("", List.of(new AskDispatchTable.Raw("claude", "DEEP", null, null, null)));
    var duplicate = new AskDispatchTable.FileShape("", List.of(new AskDispatchTable.Raw("claude", "UI_TYPE", null, true, null),
        new AskDispatchTable.Raw("Claude", "SHARE_INTENT", null, false, null)));

    // when / then
    assertThatThrownBy(() -> new AskDispatchTable(badMethod)).hasMessageContaining("SHARE_INTENT·UI_TYPE");
    assertThatThrownBy(() -> new AskDispatchTable(duplicate)).hasMessageContaining("같은 id");
  }

  @Test
  void givenRawEntry_whenValidating_thenDefaultsAreFilled() {
    // given
    var file = new AskDispatchTable.FileShape("", List.of(new AskDispatchTable.Raw("gemini", "share_intent", null, null, null)));

    // when
    var route = new AskDispatchTable(file).route("gemini");

    // then
    assertThat(route.method()).isEqualTo(AskDispatchTable.Method.SHARE_INTENT);
    assertThat(route.sendHints()).isEmpty();
    assertThat(route.verified()).isFalse();
  }
}
