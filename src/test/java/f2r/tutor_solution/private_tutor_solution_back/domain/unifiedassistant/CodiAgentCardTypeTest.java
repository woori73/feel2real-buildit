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
}
