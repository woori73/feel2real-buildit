package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class PcShareTest {
  static final Duration SOON = Duration.ofMillis(50);
  static final Duration LONG = Duration.ofSeconds(10);
  final AtomicLong now = new AtomicLong();
  final PcShare share = new PcShare(now::get);

  @Test
  void givenAPcThatIsOnWhenAnAiAsksThenItGetsWhatThePcSaw() throws Exception {
    // given
    share.next(1, "a", Duration.ZERO);
    // when
    var asked = CompletableFuture.supplyAsync(() -> share.ask(1, 0, List.of(Map.of("op", "open_app", "target", "한글")), true, "claude", LONG));
    var order = share.next(1, "a", LONG);
    boolean taken = share.answer(1, "a", order.id(), new PcShare.Seen(Map.of("status", "DONE"), new byte[] {1}));
    // then
    assertThat(order.steps()).isEqualTo(List.of(Map.of("op", "open_app", "target", "한글")));
    assertThat(order.from()).isEqualTo("claude");
    assertThat(taken).isTrue();
    assertThat(asked.get().report()).containsEntry("status", "DONE").doesNotContainKey("earlier");
    assertThat(asked.get().picture()).containsExactly(1);
  }

  @Test
  void givenNoPcOrOneThatWentQuietWhenAskedThenNotConnected() throws Exception {
    // given / when
    var never = share.ask(1, 0, List.of(), true, "claude", SOON);
    share.next(1, "a", Duration.ZERO);
    now.addAndGet(PcShare.PRESENT.toNanos() + 1);
    var quiet = share.ask(1, 0, List.of(), true, "claude", SOON);
    // then
    assertThat(never.report()).containsEntry("status", "NOT_CONNECTED");
    assertThat(quiet.report()).containsEntry("status", "NOT_CONNECTED");
  }

  @Test
  void givenAPcThatWaitsForThePersonWhenAskedAgainThenTheFirstResultComesAndNothingRunsTwice() throws Exception {
    // given
    share.next(1, "a", Duration.ZERO);
    var first = share.ask(1, 0, List.of(Map.of("op", "key", "key", "enter")), true, "claude", SOON);
    var order = share.next(1, "a", SOON);
    share.answer(1, "a", order.id(), new PcShare.Seen(Map.of("status", "DECLINED"), null));
    // when
    var second = share.ask(1, 0, List.of(Map.of("op", "key", "key", "tab")), true, "claude", SOON);
    // then
    assertThat(first.report()).containsEntry("status", "WORKING");
    assertThat(second.report()).containsEntry("status", "DECLINED").containsEntry("earlier", true);
    assertThat(share.next(1, "a", Duration.ZERO)).isNull();
  }

  @Test
  void givenAnotherAssistantsStepStillRunningWhenAskedThenItWaitsAndItsOwnStepRuns() throws Exception {
    // given
    share.next(1, "a", Duration.ZERO);
    var claude = CompletableFuture.supplyAsync(() -> share.ask(1, 0, List.of(Map.of("op", "click")), true, "claude", LONG));
    var first = share.next(1, "a", LONG);
    // when
    var gemini = CompletableFuture.supplyAsync(() -> share.ask(1, 0, List.of(Map.of("op", "open_app")), true, "", LONG));
    Thread.sleep(50);
    share.answer(1, "a", first.id(), new PcShare.Seen(Map.of("status", "FIRST"), null));
    var second = share.next(1, "a", LONG);
    share.answer(1, "a", second.id(), new PcShare.Seen(Map.of("status", "SECOND"), null));
    // then
    assertThat(second.steps()).isEqualTo(List.of(Map.of("op", "open_app")));
    assertThat(claude.get().report()).containsEntry("status", "FIRST").doesNotContainKey("earlier");
    assertThat(gemini.get().report()).containsEntry("status", "SECOND").doesNotContainKey("earlier");
  }

  @Test
  void givenAnotherAssistantsStepThatDoesNotEndWhenAskedThenItIsToldToTryLaterAndNothingIsQueued() throws Exception {
    // given
    share.next(1, "a", Duration.ZERO);
    share.ask(1, 0, List.of(Map.of("op", "click")), true, "claude", Duration.ofMillis(1));
    share.next(1, "a", SOON);
    // when
    var gemini = share.ask(1, 0, List.of(Map.of("op", "open_app")), true, "", SOON);
    // then
    assertThat(gemini.report()).containsEntry("status", "WORKING");
    assertThat(share.next(1, "a", Duration.ZERO)).isNull();
  }

  @Test
  void givenTwoPeopleWhenOneAnswersThenTheOtherIsUntouched() throws Exception {
    // given
    share.next(1, "a", Duration.ZERO);
    share.next(2, "b", Duration.ZERO);
    share.ask(1, 0, List.of(), true, "claude", Duration.ofMillis(1));
    var order = share.next(1, "a", SOON);
    // when / then
    assertThat(share.next(2, "b", Duration.ZERO)).isNull();
    assertThat(share.answer(2, "b", order.id(), new PcShare.Seen(Map.of(), null))).isFalse();
    assertThat(share.answer(1, "a", "other", new PcShare.Seen(Map.of(), null))).isFalse();
  }

  @Test
  void givenTwoPcsOnWhenAskedThenTheOneJustTurnedOnWorksAndTheOtherCanBeChosen() throws Exception {
    // given
    share.next(1, "home", Duration.ZERO);
    now.addAndGet(Duration.ofSeconds(30).toNanos());
    share.next(1, "home", Duration.ZERO);
    share.next(1, "academy", Duration.ZERO);
    // when
    var newest = CompletableFuture.supplyAsync(() -> share.ask(1, 0, List.of(), true, "claude", LONG));
    var first = share.next(1, "academy", LONG);
    var homeGotNothing = share.next(1, "home", Duration.ZERO);
    share.answer(1, "academy", first.id(), new PcShare.Seen(Map.of("status", "DONE"), null));
    newest.get();
    var other = CompletableFuture.supplyAsync(() -> share.ask(1, 1, List.of(), true, "claude", LONG));
    var second = share.next(1, "home", LONG);
    share.answer(1, "home", second.id(), new PcShare.Seen(Map.of("status", "DONE"), null));
    other.get();
    var stays = CompletableFuture.supplyAsync(() -> share.ask(1, 0, List.of(), true, "claude", LONG));
    var third = share.next(1, "home", LONG);
    share.answer(1, "home", third.id(), new PcShare.Seen(Map.of("status", "DONE"), null));
    // then
    assertThat(homeGotNothing).isNull();
    assertThat(newest.get().report()).containsEntry("pc", 2).containsEntry("pcsOn", 2);
    assertThat(other.get().report()).containsEntry("pc", 1);
    assertThat(stays.get().report()).containsEntry("pc", 1);
  }

  @Test
  void givenAPcTurnedOnAgainWhenAskedThenItTakesTheWorkBack() throws Exception {
    // given
    share.next(1, "academy", Duration.ZERO);
    now.addAndGet(PcShare.PRESENT.toNanos() + 1);
    share.next(1, "home", Duration.ZERO);
    now.addAndGet(1);
    share.next(1, "academy", Duration.ZERO);
    // when
    var asked = CompletableFuture.supplyAsync(() -> share.ask(1, 0, List.of(), true, "claude", LONG));
    var order = share.next(1, "academy", LONG);
    share.answer(1, "academy", order.id(), new PcShare.Seen(Map.of("status", "DONE"), null));
    // then
    assertThat(asked.get().report()).containsEntry("pc", 1).containsEntry("pcsOn", 2);
  }

  @Test
  void givenANumberThatIsNotOnWhenAskedThenNotConnected() throws Exception {
    // given
    share.next(1, "a", Duration.ZERO);
    // when
    var seen = share.ask(1, 7, List.of(), true, "claude", SOON);
    // then
    assertThat(seen.report()).containsEntry("status", "NOT_CONNECTED");
  }
}
