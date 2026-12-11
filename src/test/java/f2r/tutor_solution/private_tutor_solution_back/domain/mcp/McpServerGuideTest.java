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
  void givenCodiTurn_whenBuildingItsConnectorGuide_thenItCarriesTheSameHitReportAndWikiGuidance() {
    // given
    String guide = McpServerGuide.forCodi();

    // when / then: Claude 앱이 커넥터에서 받는 두 안내문을 그대로 담고, 코디의 승인 카드만 덧붙인다
    assertThat(guide).contains(McpServerGuide.F2R, McpServerGuide.WIKI, "승인 카드");
    assertThat(McpServerGuide.F2R).contains("f2r_hit_report_draft", "get_final_context", "f2r_naesin_answer_key",
        "f2r_hit_report_prepare_confirmation");
    assertThat(McpServerGuide.WIKI).contains("get_jikbo_context");
  }
}
