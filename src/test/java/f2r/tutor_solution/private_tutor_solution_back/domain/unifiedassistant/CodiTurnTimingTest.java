package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class CodiTurnTimingTest {
  private final AtomicLong nanos = new AtomicLong();

  private void at(long ms) {
    nanos.set(ms * 1_000_000);
  }

  @AfterEach
  void clear() {
    CodiTurnTiming.end();
  }

  @Test
  void givenATurnOnThisThread_whenStagesAreMarked_thenOneLineHasEachStageInMsFromTheTurnStart() {
    // given
    var timing = new CodiTurnTiming(nanos::get);
    CodiTurnTiming.begin(timing);
    // when
    at(120); CodiTurnTiming.model("OpenAI", "gpt-6.1-sol");
    CodiTurnTiming.request();
    at(900); CodiTurnTiming.firstByte();
    at(1500); CodiTurnTiming.toolsListed();
    at(2300); timing.text();
    at(2400); timing.text();
    CodiTurnTiming.usage(30_000, 24_000, 150, 90);
    at(3100);
    // then
    assertThat(timing.line("done")).isEqualTo("Codi turn timing outcome=done total_ms=3100 prep_ms=120 first_byte_ms=900"
        + " tools_listed_ms=1500 first_text_ms=2300 first_tool_ms=- requests=1 tool_calls=0 provider=OpenAI"
        + " model=gpt-6.1-sol input_tokens=30000 cached_tokens=24000 output_tokens=150 reasoning_tokens=90");
  }

  @Test
  void givenToolRounds_whenModelIsCalledAgain_thenModelStartStaysTheFirstAndToolsAndTokensAddUp() {
    // given
    var timing = new CodiTurnTiming(nanos::get);
    CodiTurnTiming.begin(timing);
    at(50); CodiTurnTiming.model("Claude", "claude-sonnet-5-5");
    // when
    at(700); CodiTurnTiming.toolCall();
    at(900); CodiTurnTiming.model("Claude", "other");
    CodiTurnTiming.toolCall();
    CodiTurnTiming.usage(10, 5, 1, 0);
    CodiTurnTiming.usage(20, 15, 2, 0);
    // then
    assertThat(timing.line("done")).contains("prep_ms=50", "first_tool_ms=700", "tool_calls=2", "model=claude-sonnet-5-5",
        "input_tokens=30", "cached_tokens=20", "output_tokens=3");
  }

  @Test
  void givenNoTurnOnThisThread_whenProviderMarksStages_thenNothingHappens() {
    // given
    var timing = new CodiTurnTiming(nanos::get);
    // when: 백그라운드 호출(요약·기억 후보)처럼 턴이 걸리지 않은 스레드
    CodiTurnTiming.model("OpenAI", "x");
    CodiTurnTiming.firstByte();
    // then
    assertThat(timing.line("failed")).contains("outcome=failed", "prep_ms=-", "first_byte_ms=-", "provider=-");
  }

  @Test
  void givenAModelNameWithText_whenLogged_thenOnlyFixedValuesAreWritten() {
    // given
    var timing = new CodiTurnTiming(nanos::get);
    // when
    timing.modelStarted("OpenAI", "학생 이름 들어간 글");
    // then: 숫자와 고정 이름만(글은 other)
    assertThat(timing.line("done")).contains("model=other").doesNotContain("학생");
  }

  @Test
  void givenHistoryAndTurnContext_whenTwoTurnsAreBuilt_thenHistoryPrefixIsIdenticalAndContextSitsBeforeTheUserTurn() {
    // given
    List<Object> first = new ArrayList<>(List.of(Map.of("role", "user", "content", "지난 질문"),
        Map.of("role", "assistant", "content", "지난 답"), Map.of("role", "user", "content", "새 질문")));
    List<Object> second = new ArrayList<>(first);
    // when: 1분 뒤 같은 대화의 다음 턴(시각·상황이 바뀜)
    CodiChatGpt.withTurnContext(first, "현재 한국 시간 2026-12-13 일요일 10:01");
    CodiChatGpt.withTurnContext(second, "현재 한국 시간 2026-12-13 일요일 10:02");
    // then: 지난 대화(캐시되는 앞부분)는 같고, 바뀌는 맥락은 사용자 차례 바로 앞에만 있다
    assertThat(first.subList(0, 2)).isEqualTo(second.subList(0, 2));
    assertThat(first.get(2)).isEqualTo(Map.of("role", "developer", "content", "현재 한국 시간 2026-12-13 일요일 10:01"));
    assertThat(first.get(3)).isEqualTo(Map.of("role", "user", "content", "새 질문"));
    assertThat(CodiChatGpt.withTurnContext(new ArrayList<>(List.of("x")), " ")).containsExactly("x");
  }
}
