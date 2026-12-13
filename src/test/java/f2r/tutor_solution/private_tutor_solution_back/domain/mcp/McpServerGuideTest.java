package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;

import java.nio.file.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class McpServerGuideTest {

  @Test
  void givenWikiServerSource_whenReadingItsInstructions_thenTheJavaCopyIsIdentical() throws Exception {
    // given
    String source = Files.readString(Path.of("problem-generator/wiki-backend-src/backend/mcp_server.py"));
    int start = source.indexOf("instructions=(");
    int end = source.indexOf("),", start);

    // when: 파이썬 문자열 조각('...')을 이어 붙인다
    var text = new StringBuilder();
    var piece = Pattern.compile("'((?:[^'\\\\]|\\\\.)*)'").matcher(source.substring(start, end));
    while (piece.find()) text.append(piece.group(1));

    // then
    assertThat(text).isNotEmpty();
    assertThat(McpServerGuide.WIKI).isEqualTo(text.toString());
  }

  @Test
  void givenCodiTurn_whenBuildingItsConnectorGuide_thenItCarriesHitReportAndWikiUsageWithCardsInsteadOfConfirmSteps() {
    // given
    String guide = McpServerGuide.forCodi();

    // when / then: 적중 리포트·정답 찾기·Wiki 사용법은 같고, 확정 단계는 승인 카드 한 줄로 바뀐다
    assertThat(guide).contains("승인 카드", "f2r_hit_report_draft", "get_final_context", "get_material_pages",
        "f2r_naesin_answer_key", "f2r_hit_report_prepare_confirmation", "get_jikbo_context", "save_generated_test",
        "직접 풀어서 채점할까요", "직접 풀이 기준", "save_wiki_material");
    assertThat(guide).doesNotContain("confirm_token", "f2r_confirm", "workInstructions", "Claude가 직접", "Claude 풀이",
        "Claude 앱", "Code → 새 세션", "원장님", "원장이", "원장의", "studio:propose", "academy-move", "student-roster",
        "cafe", "assistant_room_post", "f2r_pc_task_upload_begin");
  }

  @Test
  void givenCodiTurn_whenBuildingItsConnectorGuide_thenRoomPostAskAndTaskAssignAreTold() {
    // given: 2026-12-14 질문만 올리고 비서마다 일은 맡기지 못한 일
    String guide = McpServerGuide.forCodi();
    // when / then: 맡기기는 assistant_task_assign(비서마다), 글·묻기만으로는 맡긴 일이 생기지 않음, 승인 전에는 맡겼다고 말하지 않음
    assertThat(guide).contains("assistant_task_assign", "ask_assistants", "비서마다 한 번씩",
        "맡긴 일(assistant_task_status 목록)이 생기지 않습니다", "승인 전에는 맡겼다고 말하지 않습니다");
  }

  @Test
  void givenExternalConnector_whenReadingItsGuide_thenTheOriginalTextIsUnchanged() {
    // given
    String external = McpServerGuide.F2R;
    // when
    String codi = McpServerGuide.forCodi();
    // then: 외부 /mcp 안내문은 예전 그대로(확정 절차 포함)이고 코디 판에 섞이지 않는다
    assertThat(external).contains("f2r_confirm", "confirm_token", "Claude가 직접 풀어서");
    assertThat(McpServerGuide.WIKI).contains("confirm_token");
    assertThat(codi).doesNotContain(external).doesNotContain(McpServerGuide.WIKI);
  }
}
