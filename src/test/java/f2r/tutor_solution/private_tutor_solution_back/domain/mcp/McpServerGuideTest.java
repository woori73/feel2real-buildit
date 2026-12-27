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
  void givenExternalConnector_whenReadingItsGuide_thenTheOriginalTextIsUnchanged() {
    // given
    String external = McpServerGuide.F2R;
    // when / then: 외부 /mcp 안내문은 확정 절차를 그대로 둔다(정답을 못 찾으면 묻지 않고 Claude가 풀어 채점, 2026-12-14). 코디 판 안내문은 2026-12-14에 없앴다.
    assertThat(external).contains("f2r_confirm", "confirm_token", "Claude가 직접 풀어 채점");
    assertThat(McpServerGuide.WIKI).contains("confirm_token");
  }

  @Test
  void givenExternalConnector_whenClaudeReadsTheGuide_thenItKnowsCodiHandsCanUseThePhone() {
    // given: 구독 Claude 앱이 받는 F2R 안내문(원장 실사용 2026-12-17: 「휴대폰 앱은 직접 조작할 수 없다」고 답함)
    String guide = McpServerGuide.F2R;
    // when: 안내문 앞부분(앱이 잘라 보여도 남는 곳)을 보면
    String head = guide.substring(0, Math.min(guide.length(), 600));
    // then: 코디 손과 휴대폰·비서 묻기 도구를 안다
    assertThat(head).contains("코디 손", "codi_ask_assistants", "assistant_room_read", "codi_phone_task", "codi_phone_screen");
  }

  @Test
  void givenOpenAppRequest_whenClaudePicksATool_thenPhoneToolSaysItIsNotTheComputerBrowser() {
    // given: 원장 실사용 2026-12-17 — 휴대폰 Claude 앱이 「유튜브 열어」에 컴퓨터 Chrome을 골랐다
    String when = CodiAgentMcp.PHONE_TASK_WHEN;
    // when / then: 도구 설명 맨 앞과 안내문이 휴대폰 일임을 먼저 말한다
    assertThat(when).contains("유튜브 열어", "Chrome", "휴대폰");
    assertThat(CodiAgentMcp.ASK_WHEN).contains("네이버 버드", "웹 검색 대신");
    assertThat(McpServerGuide.F2R).contains("유튜브 열어", "Chrome 도구가 아니라 codi_phone_task");
  }

  @Test
  void givenGuides_whenDebtQuestionsCome_thenBothTellToSearchJipijigiFirst() {
    // given / when / then
    assertThat(McpServerGuide.F2R.substring(0, 400)).contains("먼저 newstart_case_search", "먼저 admissions_search");
    assertThat(McpServerGuide.F2R.substring(0, 500)).contains("유튜브·EBS 영상도", "웹보다 먼저 admissions_search");
    assertThat(McpServerGuide.JIPIJIGI).contains("매번 먼저 newstart_case_search", McpNewstartTools.ANSWER_RULE)
        .doesNotContain("f2r_", "codi_", "학원");
    assertThat(McpNewstartTools.SEARCH_DESCRIPTION).contains("먼저 이 도구로 찾은 뒤");
  }
}
