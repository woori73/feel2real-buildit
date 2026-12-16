package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PhoneSpendTallyTest {

  @Test
  void givenHaikuSteps_whenSummarized_thenTokensAndDollarsAreAdded() {
    // given: 하이쿠 눈으로 두 걸음
    var tally = new PhoneSpendTally();
    tally.add(new PhoneBrain.Spend("claude-haiku-5-5", 1_000_000, 100_000, 0, 0));
    tally.add(new PhoneBrain.Spend("claude-haiku-5-5", 1_000_000, 100_000, 0, 0));

    // when
    var summary = tally.summary("DONE", 2, 12_340);

    // then: 입력 2M×$0.10 + 출력 0.2M×$0.50 = $0.30, 걸린 시간 12.3초
    assertThat(summary).containsEntry("model", "claude-haiku-5-5").containsEntry("modelCalls", 2)
        .containsEntry("inputTokens", 2_000_000L).containsEntry("usd", 0.3).containsEntry("seconds", 12.3);
    assertThat(PhoneSpendTally.line(summary)).startsWith("model=claude-haiku-5-5;status=DONE;steps=2");
  }

  @Test
  void givenUnpricedModel_whenSummarized_thenOnlyTokensAreWritten() {
    // given: 요금표에 없는 모델(테라)
    var tally = new PhoneSpendTally();
    tally.add(new PhoneBrain.Spend("gpt-6.1-terra", 500, 50, 100, 0));
    tally.add(null);

    // when
    var summary = tally.summary("FAILED", 1, 900);

    // then: 달러는 비우고 토큰만, 빈 기록(null)은 세지 않는다
    assertThat(summary).doesNotContainKey("usd").containsEntry("modelCalls", 1).containsEntry("cacheReadTokens", 100L);
  }
}
