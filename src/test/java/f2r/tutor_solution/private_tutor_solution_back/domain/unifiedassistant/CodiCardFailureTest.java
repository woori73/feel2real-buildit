package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** 승인했지만 서버 오류로 실행하지 못한 카드의 안내와 서버 기록(2026-12-15 「비서들에게 묻기」 409 고리). */
class CodiCardFailureTest {
  @Test
  void givenAskAssistantsSummary_whenFormattingFailure_thenNamesTheCardAndSaysItWasClearedAndCanBeAskedAgain() {
    // given
    String summary = "비서들에게 묻기\n질문: 학원 난방비 아끼는 법\n코디 도우미가 앱에 직접 묻고 답을 옮김";
    // when
    String reply = CodiAgentConversation.cardFailedReply(summary);
    // then
    assertThat(reply).startsWith("「비서들에게 묻기」").contains("시작하지 못했습니다").contains("정리했어요")
        .contains("다시 말씀해 주시면 새 카드").doesNotContain("질문:");
  }

  @Test
  void givenNoSummary_whenFormattingFailure_thenUsesGenericName() {
    // given / when
    String reply = CodiAgentConversation.cardFailedReply(null);
    // then
    assertThat(reply).startsWith("승인한 작업");
  }

  @Test
  void givenFailedCard_whenWritingTurnRecord_thenRecordSaysNothingRanAndNoCardIsWaiting() {
    // given
    Instant at = Instant.parse("2026-12-15T07:40:00Z");
    // when
    String line = CodiTurnRecord.failed(at, "비서들에게 묻기\n질문: 난방비");
    // then
    assertThat(line).contains("「비서들에게 묻기 / 질문: 난방비」").contains("서버 오류로 실행하지 못함")
        .contains("대기 중인 카드 없음").doesNotContain("서버가 실행함");
    assertThat(CodiTurnRecord.recorded("답" + line)).isEqualTo(line);
  }
}
