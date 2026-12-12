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

  @BeforeEach
  void givenInMemoryStores() {
    when(rooms.saveAndFlush(any())).thenAnswer(call -> store(call.getArgument(0)));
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
  void givenClosedDefaultRoom_whenEnsuring_thenReopenedNotDuplicated() {
    // given
    var made = service.ensureDefault(userA);
    service.close(userA, made.roomId());

    // when
    var again = service.ensureDefault(userA);

    // then
    assertThat(again.roomId()).isEqualTo(made.roomId());
    assertThat(again.status()).isEqualTo("OPEN");
    assertThat(roomStore).hasSize(1);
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
}
