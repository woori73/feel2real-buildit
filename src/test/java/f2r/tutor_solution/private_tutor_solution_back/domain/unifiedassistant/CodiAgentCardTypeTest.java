package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import org.junit.jupiter.api.Test;

/** 승인 카드 종류: 휴대폰 단추 누르기 카드는 장부 기록 카드와 다른 종류(PHONE_TAP)로 보인다. */
class CodiAgentCardTypeTest {

  @Test
  void givenPhoneTapApproval_whenChoosingCardType_thenPhoneTapNotLedgerRecord() {
    // given
    String tool = CodiAgentMcp.PHONE_APPROVE;

    // when
    String type = CodiAgentConversation.cardType(tool, false);

    // then
    assertThat(type).isEqualTo("PHONE_TAP");
  }

  @Test
  void givenOtherDrafts_whenChoosingCardType_thenUnchanged() {
    // given / when / then
    assertThat(CodiAgentConversation.cardType(CodiAgentMcp.PHONE_CANCEL, false)).isEqualTo("PHONE_CANCEL");
    assertThat(CodiAgentConversation.cardType(CodiMemories.TOOL, false)).isEqualTo("PERSON_MEMORY");
    assertThat(CodiAgentConversation.cardType("f2r_attendance_mark", false)).isEqualTo("MCP");
    assertThat(CodiAgentConversation.cardType("f2r_attendance_mark", true)).isEqualTo("NOTICE");
  }

  @Test
  void givenPhoneStartOrUndoCard_whenChoosingCardType_thenOwnButtonWords() {
    // given / when / then: 휴대폰 시작 카드와 다른 AI 기록 취소 카드는 「기록」 단추가 아니다
    assertThat(CodiAgentConversation.cardType(CodiAgentMcp.PHONE_START, false)).isEqualTo("PHONE_START");
    assertThat(CodiAgentConversation.cardType(CodiAgentMcp.UNDO_CARD, false)).isEqualTo("UNDO");
  }

  @Test
  void givenBrowserClickApproval_whenChoosingCardType_thenSameTapButtonWords() {
    // given
    String tool = f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser.BrowserTools.APPROVE;

    // when
    String type = CodiAgentConversation.cardType(tool, false);

    // then: 앱 안 브라우저 단추 누르기도 「눌러도 돼요」·「취소」 카드
    assertThat(type).isEqualTo("PHONE_TAP");
  }
}
