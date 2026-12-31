package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class AssistantTaskBoardTest {
  static final String REQUEST = "11111111-2222-4333-8444-555555555555";
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 1, 0);

  final AssistantTaskRepository tasks = mock();
  final AssistantRoomService rooms = mock();
  final AssistantRoomPostRepository posts = mock();
  @SuppressWarnings("unchecked")
  final ObjectProvider<AssistantTaskWaker> waker = mock();
  final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T01:00:00Z"));
  final AssistantTaskBoard board = new AssistantTaskBoard(tasks, rooms, posts, waker, clock);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final AuthenticatedPrincipal other = new AuthenticatedPrincipal(8L, "other", "TUTOR");
  final List<AssistantTask> saved = new ArrayList<>();
  AssistantRoom room;

  @BeforeEach
  void givenOpenRoom() {
    room = AssistantRoom.open(7L, "내 비서방", "", null, NOW);
    ReflectionTestUtils.setField(room, "id", 1L);
    when(rooms.room(owner, 1L)).thenReturn(room);
    when(rooms.roomById(1L)).thenReturn(Optional.of(room));
    when(rooms.list(owner, true)).thenReturn(List.of(new AssistantRoomService.RoomView(1L, "내 비서방", "", "OPEN", "", "")));
    when(rooms.postAsCodi(eq(owner), eq(1L), anyString(), anyString(), any()))
        .thenReturn(new AssistantRoomService.PostView(10L, "코디", "CODI", null, "", null, ""));
    when(tasks.findByOwnerUserIdAndRequestId(anyLong(), anyString())).thenReturn(Optional.empty());
    when(tasks.save(any())).thenAnswer(call -> {
      AssistantTask task = call.getArgument(0);
      if (task.getId() == null) {
        task.assignId(saved.size() + 1);
        saved.add(task);
      }
      return task;
    });
    when(posts.findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(anyLong(), anyLong())).thenReturn(List.of());
  }

  AssistantTask assigned() {
    board.assign(owner, null, "Pickle", "은행 거래내역 지난달 것 내려받아 줘", "LEDGER_FILE", 60, REQUEST);
    return saved.getFirst();
  }

  static AssistantRoomPost post(long id, AssistantRoomPost.AuthorKind kind, String body, Long replyTo) {
    var post = AssistantRoomPost.of(1L, "피클", kind, null, body, replyTo, null, null, NOW);
    ReflectionTestUtils.setField(post, "id", id);
    return post;
  }

  @Test
  void givenInstruction_whenAssign_thenPostsCodiTaskAndReturnsHandoff() {
    // given / when
    var result = board.assign(owner, null, "Pickle", "은행 거래내역 지난달 것 내려받아 줘", "LEDGER_FILE", 60, REQUEST);

    // then
    assertThat(result.task().status()).isEqualTo("REQUESTED");
    assertThat(result.task().code()).hasSize(6);
    verify(rooms).postAsCodi(eq(owner), eq(1L), eq(REQUEST), contains("#작업-" + result.task().code()), any());
    assertThat(result.handoffMessage()).contains("이 대화에 글로 끝까지 남겨").contains("코디가 이 대화를 읽어 비서방에 옮깁니다")
        .contains("#작업-" + result.task().code()).doesNotContain("공유 → 코디");
    assertThat(result.woken()).isFalse();
  }

  @Test
  void givenSecretsInInstruction_whenAssign_thenRejectedAndNothingPosted() {
    // given
    String withPhone = "010-1234-5678로 로그인해서 내역 받아 줘";
    String withPassword = "비밀번호 password=abcd1234 로 들어가";

    // when / then
    assertThatThrownBy(() -> board.assign(owner, null, "Pickle", withPhone, "TEXT", null, REQUEST))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
    assertThatThrownBy(() -> board.assign(owner, null, "Pickle", withPassword, "TEXT", null, REQUEST))
        .isInstanceOf(ResponseStatusException.class);
    verify(rooms, never()).postAsCodi(any(), anyLong(), any(), any(), any());
  }

  static AssistantRoomPost byline(long id, String label, AssistantRoomPost.AuthorKind kind, String body, Long replyTo) {
    var post = AssistantRoomPost.of(1L, label, kind, null, body, replyTo, null, null, NOW);
    ReflectionTestUtils.setField(post, "id", id);
    return post;
  }

  @Test
  void givenAssistantReplies_whenPosted_thenTaskDoneAndDoneCardShown() {
    // given
    var task = assigned();
    var reply = post(11L, AssistantRoomPost.AuthorKind.AI_CONNECTOR, "11월 거래내역 엑셀 올렸어요", 10L);
    when(tasks.findByRoomIdAndStatusIn(1L, AssistantTask.OPEN)).thenReturn(List.of(task));
    when(posts.findByIdAndRoomId(11L, 1L)).thenReturn(Optional.of(reply));
    when(tasks.findTop20ByOwnerUserIdAndUpdatedAtAfterOrderByIdDesc(eq(7L), any())).thenReturn(List.of(task));

    // when
    board.onPosted(new AssistantRoomPosted(1L, 11L));
    var cards = board.cards(owner);

    // then
    assertThat(task.getStatus()).isEqualTo("DONE");
    assertThat(task.getResultPostId()).isEqualTo(11L);
    assertThat(cards).singleElement().satisfies(c -> {
      assertThat(c.kind()).isEqualTo("DONE");
      assertThat(c.task().resultPreview()).isEqualTo("11월 거래내역 엑셀 올렸어요");
    });
  }

  @Test
  void givenMentionWithoutReplyTo_whenPosted_thenTaskDone() {
    // given
    var task = assigned();
    var mention = post(12L, AssistantRoomPost.AuthorKind.RELAYED, "결과입니다 #작업-" + task.getCode(), null);

    // when
    boolean answered = AssistantTaskBoard.answers(task, mention);

    // then
    assertThat(answered).isTrue();
  }

  @Test
  void givenOtherAssistantCopiesMark_whenPosted_thenTaskStaysOpenUntilAssigneePosts() {
    // given: 피클에게 맡긴 가상 작업 1건
    var task = assigned();
    when(tasks.findByRoomIdAndStatusIn(1L, AssistantTask.OPEN)).thenReturn(List.of(task));
    var copied = byline(11L, "그록", AssistantRoomPost.AuthorKind.AI_LINK, "확인했습니다 #작업-" + task.getCode(), null);
    var answered = byline(12L, "뮤즈 · 코디 전달", AssistantRoomPost.AuthorKind.RELAYED, "동의합니다", 10L);
    var mine = byline(13L, "피클 · 코디 전달", AssistantRoomPost.AuthorKind.RELAYED, "결과입니다 #작업-" + task.getCode(), null);
    for (var post : List.of(copied, answered, mine)) when(posts.findByIdAndRoomId(post.getId(), 1L)).thenReturn(Optional.of(post));

    // when / then
    board.onPosted(new AssistantRoomPosted(1L, 11L));
    board.onPosted(new AssistantRoomPosted(1L, 12L));
    assertThat(task.getStatus()).isNotEqualTo("DONE");
    board.onPosted(new AssistantRoomPosted(1L, 13L));
    assertThat(task.getStatus()).isEqualTo("DONE");
    assertThat(task.getResultPostId()).isEqualTo(13L);
  }

  @Test
  void givenNamesOfSameAssistant_whenComparing_thenOneAssistant() {
    // given / when / then
    assertThat(AssistantTaskBoard.assistant("뮤즈 · 코디 전달")).isEqualTo(AssistantTaskBoard.assistant("Meta Muse"));
    assertThat(AssistantTaskBoard.assistant("네이버 버드")).isEqualTo(AssistantTaskBoard.assistant("버드"));
    assertThat(AssistantTaskBoard.assistant("새 비서 (시험)")).isEqualTo("새비서");
    assertThat(AssistantTaskBoard.assistant("피클")).isNotEqualTo(AssistantTaskBoard.assistant("그록"));
    assertThat(AssistantTaskBoard.assistant(null)).isEmpty();
  }

  @Test
  void givenOwnerOrCodiPost_whenPosted_thenTaskStaysOpen() {
    // given
    var task = assigned();

    // when
    boolean owner = AssistantTaskBoard.answers(task, post(13L, AssistantRoomPost.AuthorKind.OWNER, "#작업-" + task.getCode(), 10L));
    boolean codi = AssistantTaskBoard.answers(task, post(14L, AssistantRoomPost.AuthorKind.CODI, "#작업-" + task.getCode(), 10L));

    // then
    assertThat(owner).isFalse();
    assertThat(codi).isFalse();
  }

  @Test
  void givenNoReplyPastDue_whenCards_thenTimedOutAndLateCard() {
    // given
    var task = assigned();
    clock.now = Instant.parse("2026-12-12T02:01:00Z");
    when(tasks.findTop20ByOwnerUserIdAndUpdatedAtAfterOrderByIdDesc(eq(7L), any())).thenReturn(List.of(task));

    // when
    var cards = board.cards(owner);

    // then
    assertThat(task.getStatus()).isEqualTo("TIMED_OUT");
    assertThat(cards).singleElement().extracting(AssistantTaskBoard.Card::kind).isEqualTo("LATE");
  }

  @Test
  void givenOtherOwner_whenStatus_thenNotFound() {
    // given
    var task = assigned();
    when(tasks.findByIdAndOwnerUserId(task.getId(), 8L)).thenReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> board.status(other, task.getId()))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
  }

  @Test
  void givenRequestedTask_whenMarkSentThenFail_thenInProgressThenFailed() {
    // given
    var task = assigned();
    when(tasks.findByIdAndOwnerUserId(task.getId(), 7L)).thenReturn(Optional.of(task));

    // when
    var sent = board.markSent(owner, task.getId());
    var failed = board.fail(owner, task.getId());

    // then
    assertThat(sent.status()).isEqualTo("IN_PROGRESS");
    assertThat(failed.status()).isEqualTo("FAILED");
  }

  static final class MutableClock extends Clock {
    Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    @Override
    public java.time.ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  @Test
  void givenOpenTaskForPickle_whenVisits_thenListedWithHandoffForCodiToDeliver() {
    // given
    var task = assigned();
    when(tasks.findTop100ByStatusInAndDueAtAfterOrderByIdAsc(any(), any())).thenReturn(List.of(task));
    // when
    var visits = board.visits();
    // then
    assertThat(visits).hasSize(1);
    assertThat(visits.getFirst().assignee()).isEqualTo("Pickle");
    assertThat(visits.getFirst().status()).isEqualTo("REQUESTED");
    assertThat(visits.getFirst().handoff()).contains("#작업-" + task.getCode()).contains("은행 거래내역");
  }

  @Test
  void givenRequestedTask_whenCodiSentIt_thenInProgressOnlyForOwner() {
    // given
    var task = assigned();
    when(tasks.findByIdAndOwnerUserId(task.getId(), 7L)).thenReturn(Optional.of(task));
    when(tasks.findByIdAndOwnerUserId(task.getId(), 8L)).thenReturn(Optional.empty());
    // when
    board.sentByCodi(8L, task.getId());
    String before = task.getStatus();
    board.sentByCodi(7L, task.getId());
    // then
    assertThat(before).isEqualTo("REQUESTED");
    assertThat(task.getStatus()).isEqualTo("IN_PROGRESS");
  }
}
