package f2r.tutor_solution.private_tutor_solution_back.domain.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class RetentionCleanupTest {
  private static final Instant NOW = Instant.parse("2026-12-13T03:00:00Z");

  /** 지울 줄 수를 표마다 정해 두고, 요청 받은 cutoff·limit을 기록한다. */
  static class FakeStore implements RetentionStore {
    final Deque<Integer> postBatches = new ArrayDeque<>();
    final Deque<Integer> eventBatches = new ArrayDeque<>();
    final Deque<Integer> sendBatches = new ArrayDeque<>();
    final Deque<Integer> askBatches = new ArrayDeque<>();
    Instant askCutoff;
    final List<String> calls = new ArrayList<>();
    List<String> keys = List.of();
    Instant postCutoff, eventCutoff, sendCutoff;
    int eventLimit;
    boolean eventsFail;

    @Override
    public List<Long> oldAssistantRoomPostIds(Instant cutoff, int limit) {
      postCutoff = cutoff;
      int n = postBatches.isEmpty() ? 0 : postBatches.poll();
      return LongStream.rangeClosed(1, n).boxed().toList();
    }

    @Override
    public List<String> attachmentStorageKeys(List<Long> postIds) {
      calls.add("keys:" + postIds.size());
      return keys;
    }

    @Override
    public int deleteAssistantRoomPosts(List<Long> postIds) {
      calls.add("deletePosts:" + postIds.size());
      return postIds.size();
    }

    @Override
    public int deletePhonePortalEvents(Instant cutoff, int limit) {
      if (eventsFail) throw new IllegalStateException("lock wait timeout");
      eventCutoff = cutoff;
      eventLimit = limit;
      calls.add("events");
      return eventBatches.isEmpty() ? 0 : eventBatches.poll();
    }

    @Override
    public int deletePhoneAiChannelSends(Instant cutoff, int limit) {
      sendCutoff = cutoff;
      calls.add("sends");
      return sendBatches.isEmpty() ? 0 : sendBatches.poll();
    }

    @Override
    public int clearCodiAskTexts(Instant cutoff, int limit) {
      askCutoff = cutoff;
      calls.add("askTexts");
      return askBatches.isEmpty() ? 0 : askBatches.poll();
    }
  }

  private static RetentionCleanup cleanup(FakeStore store, FileStorage storage, int batchSize, int maxBatches) {
    return new RetentionCleanup(store, storage, InstantSource.fixed(NOW), 365, 90, 90, batchSize, maxBatches);
  }

  @Test
  void cutoff_subtracts_retention_days_from_now() {
    // given
    Instant now = NOW;

    // when
    Instant year = RetentionCleanup.cutoff(now, Duration.ofDays(365));
    Instant ninety = RetentionCleanup.cutoff(now, Duration.ofDays(90));

    // then
    assertThat(year).isEqualTo(Instant.parse("2025-12-13T03:00:00Z"));
    assertThat(ninety).isEqualTo(Instant.parse("2026-09-14T03:00:00Z"));
  }

  @Test
  void purge_uses_one_year_for_posts_and_ninety_days_for_phone_logs() {
    // given
    var store = new FakeStore();

    // when
    cleanup(store, mock(FileStorage.class), 1000, 100).purge();

    // then
    assertThat(store.postCutoff).isEqualTo(NOW.minus(Duration.ofDays(365)));
    assertThat(store.eventCutoff).isEqualTo(NOW.minus(Duration.ofDays(90)));
    assertThat(store.sendCutoff).isEqualTo(NOW.minus(Duration.ofDays(90)));
    assertThat(store.eventLimit).isEqualTo(1000);
  }

  @Test
  void drain_repeats_full_batches_and_stops_after_partial_batch() {
    // given
    var store = new FakeStore();
    store.eventBatches.addAll(List.of(3, 3, 1));
    store.sendBatches.addAll(List.of(3, 0));

    // when
    var result = cleanup(store, mock(FileStorage.class), 3, 100).purge();

    // then
    assertThat(result.phonePortalEvents()).isEqualTo(7);
    assertThat(result.phoneAiChannelSends()).isEqualTo(3);
    assertThat(store.calls.stream().filter("events"::equals).count()).isEqualTo(3);
    assertThat(store.calls.stream().filter("sends"::equals).count()).isEqualTo(2);
  }

  @Test
  void drain_stops_at_max_batches_and_leaves_rest_for_next_run() {
    // given
    var store = new FakeStore();
    store.eventBatches.addAll(List.of(2, 2, 2, 2, 2));

    // when
    var result = cleanup(store, mock(FileStorage.class), 2, 3).purge();

    // then
    assertThat(result.phonePortalEvents()).isEqualTo(6);
    assertThat(store.eventBatches).hasSize(2);
  }

  @Test
  void post_batch_deletes_rows_then_leftover_attachment_files() {
    // given
    var store = new FakeStore();
    store.postBatches.addAll(List.of(2, 1));
    store.keys = List.of("assistant-room/a.xlsx");
    var storage = mock(FileStorage.class);
    var order = inOrder(storage);

    // when
    var result = cleanup(store, storage, 2, 100).purge();

    // then
    assertThat(result.assistantRoomPosts()).isEqualTo(3);
    assertThat(store.calls).containsSubsequence("keys:2", "deletePosts:2", "keys:1", "deletePosts:1");
    order.verify(storage, org.mockito.Mockito.times(2)).deleteReported("assistant-room/a.xlsx", "UNKNOWN");
  }

  @Test
  void nothing_old_touches_no_storage() {
    // given
    var store = new FakeStore();
    var storage = mock(FileStorage.class);

    // when
    var result = cleanup(store, storage, 1000, 100).purge();

    // then
    assertThat(result).isEqualTo(new RetentionCleanup.Result(0, 0, 0));
    assertThat(store.calls).doesNotContain("deletePosts:0");
    verifyNoInteractions(storage);
  }

  @Test
  void failure_in_one_table_does_not_stop_others() {
    // given
    var store = new FakeStore();
    store.eventsFail = true;
    store.postBatches.add(1);
    store.sendBatches.add(4);

    // when
    var result = cleanup(store, mock(FileStorage.class), 1000, 100).purge();

    // then
    assertThat(result).isEqualTo(new RetentionCleanup.Result(1, 0, 4));
  }

  @Test
  void rejects_non_positive_settings() {
    // given
    var store = new FakeStore();
    var storage = mock(FileStorage.class);

    // when / then
    assertThatThrownBy(() -> new RetentionCleanup(store, storage, InstantSource.fixed(NOW), 0, 90, 90, 1000, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new RetentionCleanup(store, storage, InstantSource.fixed(NOW), 365, 90, 90, 0, 100))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void ask_texts_follow_one_year_post_rule_and_drain_in_batches() {
    // given
    var store = new FakeStore();
    store.askBatches.addAll(List.of(2, 1));

    // when
    var result = cleanup(store, mock(FileStorage.class), 2, 100).purge();

    // then
    assertThat(store.askCutoff).isEqualTo(NOW.minus(Duration.ofDays(365)));
    assertThat(store.calls.stream().filter("askTexts"::equals).count()).isEqualTo(2);
    assertThat(result).isEqualTo(new RetentionCleanup.Result(0, 0, 0));
  }
}
