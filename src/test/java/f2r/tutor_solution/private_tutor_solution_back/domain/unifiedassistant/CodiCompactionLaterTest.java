package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 압축(요약)은 답 전에 돌지 않고 답을 저장한 뒤 따로 돈다(2026-12-14). */
class CodiCompactionLaterTest {
  // 100토큰을 넘으면 접을 때, 최근 2문답·40토큰 안쪽은 원문 유지.
  final CodiCompaction compaction = new CodiCompaction(100, 40, 2);

  static List<CodiCompaction.Item> items(int count, int hangul) {
    var out = new ArrayList<CodiCompaction.Item>();
    for (int i = 1; i <= count; i++) out.add(new CodiCompaction.Item(i, "질".repeat(hangul), "답".repeat(hangul)));
    return out;
  }

  @Test
  void givenPendingOverTrigger_whenBuildingCurrentTurnContext_thenStoredSummaryAndAllTurnsWithoutModelCall() {
    // given: 저장된 요약 뒤에 기준(100)을 넘는 턴이 쌓였다(접을 때가 됨)
    var stored = new CodiCompaction.Stored(0, "이전 요약");
    var pending = items(6, 10); // 6 × 20 = 120토큰
    // when: 이번 턴 맥락은 요약 모델 없이 만든다(current는 Summarizer를 받지 않는다)
    var context = compaction.current(stored, pending);
    // then: 저장된 요약 + 턴 전부, 이번 답에는 압축 표시 없음. 접기는 답 뒤에 한다
    assertThat(context.exchanges()).hasSize(7);
    assertThat(context.exchanges().getFirst().question()).isEqualTo(CodiCompaction.LABEL);
    assertThat(context.exchanges().getFirst().answer()).isEqualTo("이전 요약");
    assertThat(context.compacted()).isFalse();
    assertThat(context.memories()).isEmpty();
    assertThat(compaction.due(stored, pending)).isTrue();
  }

  @Test
  void givenPendingUnderTrigger_whenChecking_thenNothingIsDueAndTurnsGoAsIs() {
    // given
    var pending = items(2, 10);
    // when
    var context = compaction.current(null, pending);
    // then
    assertThat(compaction.due(null, pending)).isFalse();
    assertThat(context.exchanges()).hasSize(2);
  }

  @Test
  void givenSummariesKeptFailing_whenPendingIsOverTwiceTheTrigger_thenOldestTurnsFoldIntoExtractWithoutModelCall() {
    // given: 요약이 거듭 실패해 기준의 두 배(200)를 넘게 쌓였다
    var pending = items(12, 10); // 240토큰
    // when
    var context = compaction.current(null, pending);
    // then: 최근 2문답만 원문, 앞부분은 발췌 요약 한 칸
    assertThat(context.exchanges()).hasSize(3);
    assertThat(context.exchanges().getFirst().question()).isEqualTo(CodiCompaction.LABEL);
  }

  @Test
  void givenCompactionRunningForRoom_whenAskedAgain_thenOnlyOneRunsPerRoomAndNextCanStartAfterward() {
    // given: 바로 돌리지 않고 모아 두는 자리
    var queued = new ArrayList<Runnable>();
    compaction.background = queued::add;
    var runs = new ArrayList<String>();
    // when
    boolean first = compaction.later("room-a", () -> runs.add("a1"));
    boolean duplicate = compaction.later("room-a", () -> runs.add("a2"));
    boolean other = compaction.later("room-b", () -> runs.add("b1"));
    queued.forEach(Runnable::run);
    boolean afterward = compaction.later("room-a", () -> runs.add("a3"));
    // then
    assertThat(first).isTrue();
    assertThat(duplicate).isFalse();
    assertThat(other).isTrue();
    assertThat(afterward).isTrue();
    assertThat(runs).containsExactly("a1", "b1");
  }

  @Test
  void givenBackgroundWorkFails_whenItEnds_thenRoomIsFreedForTheNextTry() {
    // given
    var queued = new ArrayList<Runnable>();
    compaction.background = queued::add;
    compaction.later("room-a", () -> { throw new IllegalStateException("summary failed"); });
    // when
    queued.getFirst().run();
    // then
    assertThat(compaction.later("room-a", () -> {})).isTrue();
  }
}
