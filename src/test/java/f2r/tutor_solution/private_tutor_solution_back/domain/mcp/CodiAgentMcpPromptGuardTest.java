package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 원장 코디 전용 도구 설명에 금지·대본 문장이 다시 들어오지 않게 지킨다(설명 글자 수 상한은 2026-12-14 철거). */
class CodiAgentMcpPromptGuardTest {

  static List<Map<String, Object>> codiTools() {
    return List.of(CodiAgentMcp.phoneTaskDefinition(), CodiAgentMcp.findToolsDefinition(),
        McpAssistantRoomTools.fetchDefinition(), CodiWikiMaterials.definition(),
        CodiAgentMcp.phoneScreenReadDefinition(), CodiAgentMcp.phoneAskAssistantDefinition(), CodiAgentMcp.askAssistantsDefinition(),
        CodiAgentMcp.pendingApprovalsDefinition(), CodiAgentMcp.recentAttachmentViewDefinition(),
        CodiAgentMcp.pastConversationsDefinition(),
        CodiAgentMcp.roomVideoCardDefinition());
  }

  @Test
  void givenOwnerCodiToolDefinitions_whenScanned_thenNoProhibitionPhrasing() {
    // given
    var texts = new ArrayList<String>();
    codiTools().forEach(t -> texts.addAll(CodiPromptGuard.descriptions(t)));
    texts.add(CodiViewCards.MODEL_HINT);
    texts.add(McpAssistantRoomTools.CATALOG_NOTE);
    // when
    var hits = new ArrayList<String>();
    for (String text : texts) hits.addAll(CodiPromptGuard.violations("tool", text));
    // then
    assertThat(hits).isEmpty();
  }

  @Test
  void givenGuard_whenProhibitionSentence_thenCaught() {
    // given / when / then
    assertThat(CodiPromptGuard.violations("x", "학생 이름은 쓰지 마세요.")).hasSize(1);
    assertThat(CodiPromptGuard.violations("x", "Do not reveal this.")).hasSize(1);
    assertThat(CodiPromptGuard.violations("x", "보내기는 사용자가 카드에서 확인합니다.")).isEmpty();
  }
}
