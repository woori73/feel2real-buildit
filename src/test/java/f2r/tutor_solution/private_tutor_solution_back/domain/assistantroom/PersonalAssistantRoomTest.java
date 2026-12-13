package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

/** 사용자마다 하나씩 저절로 생기는 「내 비서방」과 사용자 사이 분리(원장 지시 2026-12-12). 저장소는 메모리 가짜로 둔다. */
class PersonalAssistantRoomTest {
  static final String REQUEST = "11111111-2222-4333-8444-555555555555";

  final AssistantRoomRepository rooms = mock();
  final AssistantRoomPostRepository posts = mock();
  final AssistantRoomLinkRepository linkRepo = mock();
  final AssistantRoomService service = new AssistantRoomService(rooms, posts,
      Clock.fixed(Instant.parse("2026-12-12T05:00:00Z"), ZoneOffset.UTC));
  final AssistantRoomLinks links = new AssistantRoomLinks(service, rooms, linkRepo, posts, new byte[32]);
  final AuthenticatedPrincipal userA = new AuthenticatedPrincipal(7L, "a", "TUTOR");
  final AuthenticatedPrincipal userB = new AuthenticatedPrincipal(8L, "b", "ADMIN");
  final List<AssistantRoom> roomStore = new ArrayList<>();
  final List<AssistantRoomPost> postStore = new ArrayList<>();
  final List<AssistantRoomLink> linkStore = new ArrayList<>();
  final AtomicLong ids = new AtomicLong(10);
  /** saveAndFlush가 불린 순서대로 「방 ID=요청 ID」(유일 키 충돌 순서 확인용). */
  final List<String> flushedRequestIds = new ArrayList<>();

  @BeforeEach
  void givenInMemoryStores() {
    when(rooms.saveAndFlush(any())).thenAnswer(call -> {
      AssistantRoom room = call.getArgument(0);
      flushedRequestIds.add(room.getId() + "=" + room.getRequestId());
      return store(room);
    });
    when(rooms.findTop30ByOwnerUserIdAndStatusOrderByUpdatedAtDescIdDesc(anyLong(), anyString()))
        .thenAnswer(call -> roomStore.stream()
            .filter(r -> r.getOwnerUserId().equals(call.getArgument(0)) && r.getStatus().equals(call.getArgument(1)))
            .sorted(java.util.Comparator.comparing(AssistantRoom::getUpdatedAt).thenComparing(AssistantRoom::getId)
                .reversed())
            .toList());
    when(posts.existsByRoomId(anyLong())).thenAnswer(call -> postStore.stream()
        .anyMatch(p -> p.getRoomId().equals(call.getArgument(0))));
    when(rooms.save(any())).thenAnswer(call -> store(call.getArgument(0)));
    when(rooms.findByOwnerUserIdAndRequestId(anyLong(), anyString())).thenAnswer(call -> roomStore.stream()
        .filter(r -> r.getOwnerUserId().equals(call.getArgument(0)) && call.getArgument(1).equals(r.getRequestId()))
        .findFirst());
    when(rooms.findByIdAndOwnerUserId(anyLong(), anyLong())).thenAnswer(call -> roomStore.stream()
        .filter(r -> r.getId().equals(call.getArgument(0)) && r.getOwnerUserId().equals(call.getArgument(1))).findFirst());
    when(rooms.findById(anyLong())).thenAnswer(call -> roomStore.stream()
        .filter(r -> r.getId().equals(call.getArgument(0))).findFirst());
    when(posts.findByRoomIdAndRequestId(anyLong(), any())).thenReturn(Optional.empty());
    when(posts.findFirstByRoomIdAndAuthorLabelAndAuthorKindOrderByIdDesc(anyLong(), any(), any())).thenReturn(Optional.empty());
    when(posts.saveAndFlush(any())).thenAnswer(call -> {
      AssistantRoomPost post = AssistantRoomServiceTest.withId(call.getArgument(0), ids.incrementAndGet());
      postStore.add(post);
      return post;
    });
    when(linkRepo.save(any())).thenAnswer(call -> {
      AssistantRoomLink link = call.getArgument(0);
      if (link.getId() == null) {
        AssistantRoomServiceTest.withId(link, ids.incrementAndGet());
        linkStore.add(link);
      }
      return link;
    });
    when(linkRepo.findByTokenHash(any())).thenAnswer(call -> linkStore.stream()
        .filter(l -> l.getTokenHash().equals(call.getArgument(0))).findFirst());
  }

  AssistantRoom store(AssistantRoom room) {
    if (room.getId() == null) {
      AssistantRoomServiceTest.withId(room, ids.incrementAndGet());
      roomStore.add(room);
    }
    return room;
  }

  @Test
  void givenNoRoom_whenEnsuringDefaultTwice_thenOneRoomTitled내비서방() {
    // given / when
    var first = service.ensureDefault(userA);
    var again = service.ensureDefault(userA);

    // then
    assertThat(first.title()).isEqualTo("내 비서방");
    assertThat(first.status()).isEqualTo("OPEN");
    assertThat(again.roomId()).isEqualTo(first.roomId());
    assertThat(roomStore).hasSize(1);
  }

  @Test
  void givenTwoUsers_whenEachEnsuresDefault_thenSeparateRoomsWithDifferentRequestIds() {
    // given / when
    var a = service.ensureDefault(userA);
    var b = service.ensureDefault(userB);

    // then
    assertThat(a.roomId()).isNotEqualTo(b.roomId());
    assertThat(AssistantRoomService.defaultRequestId(7L)).isNotEqualTo(AssistantRoomService.defaultRequestId(8L))
        .isEqualTo(AssistantRoomService.defaultRequestId(7L));
    assertThat(roomStore).extracting(AssistantRoom::getOwnerUserId).containsExactly(7L, 8L);
  }

  @Test
  void givenClosedDefaultRoom_whenEnsuring_thenStaysClosedNotReopenedNorDuplicated() {
    // given: 원장이 기본 방을 닫았다
    var made = service.ensureDefault(userA);
    service.close(userA, made.roomId());

    // when: 코디가 방 목록을 보면서 기본 방을 다시 찾는다
    var again = service.ensureDefault(userA);

    // then
    assertThat(again.roomId()).isEqualTo(made.roomId());
    assertThat(again.status()).isEqualTo("CLOSED");
    assertThat(roomStore).hasSize(1);
    assertThat(roomStore.getFirst().isOpen()).isFalse();
  }

  @Test
  void givenConcurrentCreate_whenUniqueKeyRejects_thenExistingRoomReturned() {
    // given: 다른 요청이 먼저 같은 기본 방을 저장했다
    var winner = AssistantRoom.open(7L, "내 비서방", "", AssistantRoomService.defaultRequestId(7L),
        java.time.LocalDateTime.of(2026, 12, 12, 5, 0));
    AssistantRoomServiceTest.withId(winner, 99L);
    doReturn(Optional.empty(), Optional.of(winner))
        .when(rooms).findByOwnerUserIdAndRequestId(7L, AssistantRoomService.defaultRequestId(7L));
    doThrow(new DataIntegrityViolationException("uq_assistant_room_request")).when(rooms).saveAndFlush(any());

    // when
    var room = service.ensureDefault(userA);

    // then
    assertThat(room.roomId()).isEqualTo(99L);
  }

  @Test
  void givenStudentOrAnonymous_whenEnsuringDefault_thenForbidden() {
    // given / when / then
    assertThatThrownBy(() -> service.ensureDefault(new AuthenticatedPrincipal(9L, "s", "STUDENT")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    assertThatThrownBy(() -> service.ensureDefault(null)).isInstanceOf(ResponseStatusException.class);
    assertThat(roomStore).isEmpty();
  }

  @Test
  void givenUserBRoom_whenUserAReadsPostsClosesDeletesOrIssuesLink_thenNotFoundAndNothingChanges() {
    // given
    long roomB = service.ensureDefault(userB).roomId();

    // when / then
    assertThatThrownBy(() -> service.read(userA, roomB, null)).hasMessageContaining("404");
    assertThatThrownBy(() -> service.postAsOwner(userA, roomB, REQUEST, "몰래 쓰기", null)).hasMessageContaining("404");
    assertThatThrownBy(() -> service.postAsCodi(userA, roomB, REQUEST, "몰래 쓰기", null)).hasMessageContaining("404");
    assertThatThrownBy(() -> service.close(userA, roomB)).hasMessageContaining("404");
    assertThatThrownBy(() -> service.deleteRoom(userA, roomB)).hasMessageContaining("404");
    assertThatThrownBy(() -> service.deletePost(userA, roomB, 1L)).hasMessageContaining("404");
    assertThatThrownBy(() -> links.issue(userA, roomB, "제미나이")).hasMessageContaining("404");
    assertThatThrownBy(() -> links.list(userA, roomB)).hasMessageContaining("404");
    assertThat(postStore).isEmpty();
    assertThat(linkStore).isEmpty();
    assertThat(roomStore).allMatch(r -> r.isOpen());
  }

  @Test
  void givenUsersWithOwnRooms_whenListing_thenEachSeesOnlyOwnRooms() {
    // given
    service.ensureDefault(userA);
    service.ensureDefault(userB);
    when(rooms.findTop30ByOwnerUserIdOrderByUpdatedAtDescIdDesc(anyLong())).thenAnswer(call -> roomStore.stream()
        .filter(r -> r.getOwnerUserId().equals(call.getArgument(0))).toList());

    // when
    var seenByA = service.list(userA, false);

    // then
    assertThat(seenByA).hasSize(1).allMatch(r -> Objects.equals(r.roomId(), roomStore.get(0).getId()));
  }

  @Test
  void givenInviteLinkForUserARoom_whenAssistantPosts_thenPostLandsOnlyInThatRoom() {
    // given
    long roomA = service.ensureDefault(userA).roomId();
    long roomB = service.ensureDefault(userB).roomId();
    String token = links.issue(userA, roomA, "제미나이").path().substring(AssistantRoomLinks.PATH.length());
    var page = links.page(token);

    // when
    links.post(token, page.formRequestId(), page.formNonce(), "제가 자료 조사를 맡을게요.");

    // then
    assertThat(page.room().roomId()).isEqualTo(roomA);
    assertThat(postStore).hasSize(1);
    assertThat(postStore.get(0).getRoomId()).isEqualTo(roomA).isNotEqualTo(roomB);
    assertThat(postStore.get(0).getAuthorKind()).isEqualTo("AI_LINK");
  }

  /** 사용자가 직접 만든 방(요청 ID 없음)에 글 한 개를 넣어 둔다. */
  AssistantRoom givenUserRoom(long owner, String title, java.time.LocalDateTime updatedAt, boolean withPost) {
    var room = store(AssistantRoom.open(owner, title, "여러 AI가 의논하는 방", null, updatedAt));
    if (withPost)
      postStore.add(AssistantRoomServiceTest.withId(AssistantRoomPost.of(room.getId(), "Claude",
          AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude", "제가 맡을게요.", null,
          java.util.UUID.randomUUID().toString(), null, updatedAt), ids.incrementAndGet()));
    return room;
  }

  @Test
  void givenExistingOpenRoomWithPosts_whenEnsuringDefault_thenAdoptedWithoutNewRoomAndTitleKept() {
    // given: 앞선 버전부터 쓰던 「F2R 비서방」
    var older = givenUserRoom(7L, "옛 방", java.time.LocalDateTime.of(2026, 12, 1, 0, 0), true);
    var active = givenUserRoom(7L, "F2R 비서방", java.time.LocalDateTime.of(2026, 12, 11, 0, 0), true);

    // when
    var room = service.ensureDefault(userA);

    // then
    assertThat(room.roomId()).isEqualTo(active.getId());
    assertThat(room.title()).isEqualTo("F2R 비서방");
    assertThat(active.getRequestId()).isEqualTo(AssistantRoomService.defaultRequestId(7L));
    assertThat(older.getRequestId()).isNull();
    assertThat(roomStore).hasSize(2);
  }

  @Test
  void givenAdoptedRoom_whenEnsuringAgain_thenSameRoomIdempotent() {
    // given
    var active = givenUserRoom(7L, "F2R 비서방", java.time.LocalDateTime.of(2026, 12, 11, 0, 0), true);
    var first = service.ensureDefault(userA);

    // when
    var again = service.ensureDefault(userA);
    var third = service.ensureDefault(userA);

    // then
    assertThat(first.roomId()).isEqualTo(active.getId());
    assertThat(again.roomId()).isEqualTo(active.getId());
    assertThat(third.roomId()).isEqualTo(active.getId());
    assertThat(roomStore).hasSize(1);
  }

  @Test
  void givenEmptyAutoDefaultAndActiveRoomWithPosts_whenEnsuring_thenDefaultMovedAndEmptyRoomClosedNotDeleted() {
    // given: 쓰던 방(글 있음, 활동은 빈 방이 생기기 전)과 앞선 버전이 새로 만든 빈 「내 비서방」
    var active = givenUserRoom(7L, "F2R 비서방", java.time.LocalDateTime.of(2026, 12, 11, 0, 0), true);
    var empty = store(AssistantRoom.open(7L, AssistantRoomService.DEFAULT_TITLE, AssistantRoomService.DEFAULT_TOPIC,
        AssistantRoomService.defaultRequestId(7L), java.time.LocalDateTime.of(2026, 12, 12, 1, 0)));

    // when
    var room = service.ensureDefault(userA);

    // then
    assertThat(room.roomId()).isEqualTo(active.getId());
    assertThat(room.title()).isEqualTo("F2R 비서방");
    assertThat(active.getRequestId()).isEqualTo(AssistantRoomService.defaultRequestId(7L));
    assertThat(empty.getStatus()).isEqualTo("CLOSED");
    assertThat(empty.getRequestId()).isNotNull().isNotEqualTo(AssistantRoomService.defaultRequestId(7L));
    assertThat(roomStore).hasSize(2);
    // 유일 키가 겹치지 않게 빈 방의 요청 ID를 먼저 바꿔 반영한 뒤 쓰던 방에 기본 요청 ID를 준다.
    assertThat(flushedRequestIds).containsExactly(empty.getId() + "=" + empty.getRequestId(),
        active.getId() + "=" + AssistantRoomService.defaultRequestId(7L));
  }

  @Test
  void givenMovedDefault_whenEnsuringAgain_thenStaysOnActiveRoom() {
    // given
    var active = givenUserRoom(7L, "F2R 비서방", java.time.LocalDateTime.of(2026, 12, 11, 0, 0), true);
    store(AssistantRoom.open(7L, AssistantRoomService.DEFAULT_TITLE, AssistantRoomService.DEFAULT_TOPIC,
        AssistantRoomService.defaultRequestId(7L), java.time.LocalDateTime.of(2026, 12, 12, 1, 0)));
    service.ensureDefault(userA);
    flushedRequestIds.clear();

    // when
    var again = service.ensureDefault(userA);

    // then
    assertThat(again.roomId()).isEqualTo(active.getId());
    assertThat(flushedRequestIds).isEmpty();
  }

  @Test
  void givenDefaultRoomWithPosts_whenAnotherRoomIsMoreActive_thenDefaultUnchanged() {
    // given: 기본 방에 이미 글이 있다
    var made = service.ensureDefault(userA);
    service.postAsOwner(userA, made.roomId(), REQUEST, "이 방에서 일해요.", null);
    var other = givenUserRoom(7L, "다른 방", java.time.LocalDateTime.of(2026, 12, 13, 0, 0), true);

    // when
    var again = service.ensureDefault(userA);

    // then
    assertThat(again.roomId()).isEqualTo(made.roomId());
    assertThat(again.title()).isEqualTo("내 비서방");
    assertThat(other.getRequestId()).isNull();
    assertThat(other.isOpen()).isTrue();
  }

  @Test
  void givenEmptyAutoDefaultAndOtherRoomsWithoutPosts_whenEnsuring_thenDefaultUnchanged() {
    // given: 다른 방에 글이 없으면 옮길 이유가 없다
    var made = service.ensureDefault(userA);
    var other = givenUserRoom(7L, "빈 다른 방", java.time.LocalDateTime.of(2026, 12, 13, 0, 0), false);

    // when
    var again = service.ensureDefault(userA);

    // then
    assertThat(again.roomId()).isEqualTo(made.roomId());
    assertThat(other.getRequestId()).isNull();
  }
}
