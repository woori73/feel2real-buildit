package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Item;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Phase;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Task;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.PracticeProgress.Try;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 다음 방향 정하기: 수준 올리고 내리기, 다시 풀기, 다음 날·일주일 뒤 복습. */
class PracticeProgressTest {
  private static final LocalDate DAY = LocalDate.of(2026, 12, 24);
  private static final List<Item> ITEMS = List.of(item("a1", 1), item("a2", 2), item("a3", 3));

  @Test
  void givenNewStudent_whenSolvedAlone_thenStartsAtRealLevelAndGoesUpToTheEnd() {
    // given
    var p = new PracticeProgress(ITEMS, List.of());
    assertThat(p.next("t", DAY).id()).isEqualTo("a2");
    // when
    p.apply(answer("a2", true, DAY));
    var up = p.next("t", DAY).id();
    p.apply(answer("a3", true, DAY));
    // then: 혼자 푼 학생에게 기본 문제를 되돌려 내지 않는다
    assertThat(up).isEqualTo("a3");
    assertThat(p.next("t", DAY)).isNull();
    assertThat(p.solved("t", true)).isEqualTo(2);
  }

  @Test
  void givenFullSolutionSeen_whenPractising_thenRetryThenEasierThenReviewsOnTime() {
    // given: 풀이를 다 보면 숫자를 바꾼 문제로 간다
    var p = new PracticeProgress(ITEMS, List.of(help("a2", 4, DAY)));
    assertThat(p.next("t", DAY).id()).isEqualTo("a2");
    assertThat(p.state("a2").again()).isTrue();
    // when
    p.apply(answer("a2", true, DAY));
    // then: 한 단계 쉬운 문제로 내려가고, 풀이를 본 문제는 다음 날 먼저 나온다
    assertThat(p.next("t", DAY).id()).isEqualTo("a1");
    assertThat(p.next("t", DAY.plusDays(1)).id()).isEqualTo("a2");
    assertThat(p.state("a2").again()).isFalse();
    p.apply(answer("a2", true, DAY.plusDays(1)));
    assertThat(p.due("t", DAY.plusDays(7))).isZero();
    assertThat(p.due("t", DAY.plusDays(8))).isOne();
    assertThat(p.state("a2").again()).isTrue();
    p.apply(answer("a2", true, DAY.plusDays(8)));
    assertThat(p.state("a2").phase).isEqualTo(Phase.DONE);
    assertThat(p.solved("t", true)).isZero();
    assertThat(p.solved("t", false)).isOne();
  }

  @Test
  void givenWrongThenRight_whenSolved_thenAsksTheChangedNumbersBeforeGoingOn() {
    // given
    var p = new PracticeProgress(ITEMS, List.of(answer("a2", false, DAY)));
    // when
    p.apply(answer("a2", true, DAY));
    // then
    assertThat(p.state("a2").phase).isEqualTo(Phase.AGAIN);
    assertThat(p.level("t")).isEqualTo(2);
  }

  @Test
  void givenClueOnly_whenSolved_thenCountsAsAloneButConceptHelpDoesNot() {
    // given / when
    var clue = new PracticeProgress(ITEMS, List.of(help("a2", 1, DAY), answer("a2", true, DAY)));
    var concept = new PracticeProgress(ITEMS, List.of(help("a2", 2, DAY), answer("a2", true, DAY)));
    // then
    assertThat(clue.level("t")).isEqualTo(3);
    assertThat(concept.state("a2").phase).isEqualTo(Phase.AGAIN);
  }

  @Test
  void givenReviewForgotten_whenSolutionSeenAgain_thenComesBackTomorrow() {
    // given
    var p = new PracticeProgress(ITEMS, List.of(help("a2", 4, DAY), answer("a2", true, DAY), answer("a2", true, DAY.plusDays(1))));
    // when
    p.apply(help("a2", 4, DAY.plusDays(8)));
    // then
    assertThat(p.state("a2").due).isEqualTo(DAY.plusDays(9));
    assertThat(p.state("a2").round).isZero();
  }

  @Test
  void givenRemovedItem_whenReplayed_thenOldRecordsAreIgnored() {
    // given / when
    var p = new PracticeProgress(ITEMS, List.of(answer("gone", true, DAY)));
    // then
    assertThat(p.next("t", DAY).id()).isEqualTo("a2");
    assertThat(p.started("t")).isFalse();
  }

  @Test
  void givenGroupOfConcepts_whenOneIsDone_thenNextConceptComesAndReviewsComeFirst() {
    // given: 한 단원에 개념이 둘
    var task = new Task("문제", "풀이", 1, List.of(), null);
    var items = List.of(new Item("x1", "x", 2, "단서", null, null, null, "첫 줄", task, task, "g", Map.of()),
        new Item("x2", "x", 2, "단서", null, null, null, "첫 줄", task, task, "g", Map.of()),
        new Item("y1", "y", 2, "단서", null, null, null, "첫 줄", task, task, "g", Map.of()));
    var alone = new PracticeProgress(items, List.of(answer("x1", true, DAY)));
    var helped = new PracticeProgress(items, List.of(help("x1", 4, DAY), answer("x1", true, DAY)));
    // when / then: 혼자 풀면 다음 개념으로, 도움을 받았으면 같은 개념을 한 번 더
    assertThat(alone.next("g", DAY).id()).isEqualTo("y1");
    assertThat(helped.next("g", DAY).id()).isEqualTo("x2");
    assertThat(helped.next("g", DAY.plusDays(1)).id()).isEqualTo("x1");
    assertThat(alone.topics("g", true)).isOne();
    assertThat(alone.topics("g", false)).isEqualTo(2);
  }

  @Test
  void givenStepHints_whenSolved_thenStartsEasyAndOneHintMeansNotAlone() {
    // given: 수준 1·2·3이 하나씩인 단계별 힌트 묶음
    var items = List.of(hinted("h1", 1, true), hinted("h2", 2, true), hinted("h3", 3, false));
    var p = new PracticeProgress(items, List.of());
    assertThat(p.next("t", DAY).id()).isEqualTo("h1");
    assertThat(p.ahead("t")).isEqualTo(3);
    // when: 1은 혼자, 2는 힌트 하나를 보고 맞혔다
    p.apply(answer("h1", true, DAY));
    p.apply(help("h2", 1, DAY));
    p.apply(answer("h2", true, DAY));
    // then
    assertThat(p.state("h1").phase).isEqualTo(Phase.DONE);
    assertThat(p.state("h2").phase).isEqualTo(Phase.AGAIN);
    assertThat(p.solved("t", true)).isOne();
    assertThat(p.passed("t")).isEqualTo(2);
  }

  @Test
  void givenStepHintWithoutAnotherQuestion_whenHelped_thenSameQuestionComesBackLater() {
    // given
    var p = new PracticeProgress(List.of(hinted("h1", 1, false)), List.of(help("h1", 4, DAY)));
    // when / then: 다음 날과 일주일 뒤에 같은 문제를 낸다
    assertThat(p.next("t", DAY)).isNull();
    assertThat(p.next("t", DAY.plusDays(1)).id()).isEqualTo("h1");
    p.apply(answer("h1", true, DAY.plusDays(1)));
    assertThat(p.next("t", DAY.plusDays(8)).id()).isEqualTo("h1");
    assertThat(p.state("h1").again()).isFalse();
    p.apply(answer("h1", true, DAY.plusDays(8)));
    assertThat(p.state("h1").phase).isEqualTo(Phase.DONE);
  }

  private static Item hinted(String id, int level, boolean again) {
    var task = new Task("문제", "풀이", 1, List.of(), List.of("가", "나"));
    return new Item(id, "t", level, null, null, null, null, null, task, again ? task : null, "t", Map.of(), List.of(new PracticeProgress.Hint("먼저 할 일", "글")));
  }

  private static Item item(String id, int level) {
    var task = new Task("문제", "풀이", 1, List.of(), null);
    return new Item(id, "t", level, "단서", List.of("가", "나", "다"), "가", "다시", "첫 줄", task, task, "t", Map.of());
  }

  private static Try answer(String id, boolean correct, LocalDate day) {
    return new Try(id, "ANSWER", 0, correct, day);
  }

  private static Try help(String id, int step, LocalDate day) {
    return new Try(id, "HELP", step, false, day);
  }
}
