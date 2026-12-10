package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class AssistantRoomLinksTest {
  static final String REQUEST = "11111111-2222-4333-8444-555555555555";
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 5, 3);

  final AssistantRoomRepository rooms = mock();
  final AssistantRoomPostRepository posts = mock();
  final AssistantRoomLinkRepository links = mock();
  final AssistantRoomService service = new AssistantRoomService(rooms, posts,
      Clock.fixed(Instant.parse("2026-12-10T05:03:00Z"), ZoneOffset.UTC));
  final AssistantRoomLinks sut = new AssistantRoomLinks(service, rooms, links, posts, new byte[32]);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final AtomicLong ids = new AtomicLong(100);
  final AtomicReference<AssistantRoomLink> stored = new AtomicReference<>();
  AssistantRoom room;

  @BeforeEach
  void givenOwnersOpenRoom() {
    room = AssistantRoomServiceTest.withId(AssistantRoom.open(7L, "겨울 특강", "", null, NOW), 1L);
    when(rooms.findByIdAndOwnerUserId(1L, 7L)).thenReturn(Optional.of(room));
    when(rooms.findByIdAndOwnerUserId(eq(2L), anyLong())).thenReturn(Optional.empty());
    when(rooms.findById(1L)).thenReturn(Optional.of(room));
    when(posts.findByRoomIdAndRequestId(anyLong(), any())).thenReturn(Optional.empty());
    when(posts.saveAndFlush(any())).thenAnswer(call -> AssistantRoomServiceTest.withId(call.getArgument(0), ids.incrementAndGet()));
    when(rooms.save(any())).thenAnswer(call -> call.getArgument(0));
    when(links.save(any())).thenAnswer(call -> {
      AssistantRoomLink link = call.getArgument(0);
      if (link.getId() == null) AssistantRoomServiceTest.withId(link, 50L);
      stored.set(link);
      return link;
    });
    when(links.findByTokenHash(any())).thenAnswer(call -> Optional.ofNullable(stored.get())
        .filter(link -> link.getTokenHash().equals(call.getArgument(0))));
  }

  String issuedToken() {
    var issued = sut.issue(owner, 1L, "피클");
    return issued.path().substring(AssistantRoomLinks.PATH.length());
  }

  @Test
  void givenNewLink_whenIssued_thenOnlySha256HashIsStoredAndTokenHas256Bits() {
    // given / when
    String token = issuedToken();

    // then
    assertThat(token).matches("[A-Za-z0-9_-]{43}");
    assertThat(stored.get().getTokenHash()).isEqualTo(AssistantRoomLinks.hash(token)).hasSize(64).doesNotContain(token);
    assertThat(stored.get().getExpiresAt()).isEqualTo(NOW.plusDays(30));
  }

  @Test
  void givenIssuedLink_whenPageOpened_thenRoomPostsAndFormNonceAreGiven() {
    // given
    String token = issuedToken();
    when(posts.findTop500ByRoomIdOrderByIdAsc(1L)).thenReturn(List.of());

    // when
    var page = sut.page(token);

    // then
    assertThat(page.room().title()).isEqualTo("겨울 특강");
    assertThat(page.label()).isEqualTo("피클");
    assertThat(page.formNonce()).isEqualTo(sut.nonce(AssistantRoomLinks.hash(token), page.formRequestId()));
  }

  @Test
  void givenRevokedLink_whenOpenedOrPosted_then404() {
    // given
    String token = issuedToken();
    when(links.findByIdAndRoomId(50L, 1L)).thenReturn(Optional.of(stored.get()));
    sut.revoke(owner, 1L, 50L);

    // when / then
    assertThatThrownBy(() -> sut.page(token)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    assertThatThrownBy(() -> sut.post(token, REQUEST, "x", "글")).hasMessageContaining("404");
  }

  @Test
  void givenExpiredLink_whenOpened_then404() {
    // given
    String token = issuedToken();
    org.springframework.test.util.ReflectionTestUtils.setField(stored.get(), "expiresAt", NOW.minusSeconds(1));

    // when / then
    assertThatThrownBy(() -> sut.page(token)).hasMessageContaining("404");
  }

  @Test
  void givenMalformedOrUnknownToken_whenOpened_then404() {
    // given / when / then
    assertThatThrownBy(() -> sut.page("short")).hasMessageContaining("404");
    assertThatThrownBy(() -> sut.page("A".repeat(43))).hasMessageContaining("404");
  }

  @Test
  void givenLinkPost_whenSaved_thenKindIsAiLinkLabelFromLinkAndBodyRedacted() {
    // given
    String token = issuedToken();
    String nonce = sut.nonce(AssistantRoomLinks.hash(token), REQUEST);

    // when
    var saved = sut.post(token, REQUEST, nonce, "연락은 010-1234-5678로");

    // then
    var captor = ArgumentCaptor.forClass(AssistantRoomPost.class);
    verify(posts).saveAndFlush(captor.capture());
    assertThat(saved.authorKind()).isEqualTo("AI_LINK");
    assertThat(saved.authorLabel()).isEqualTo("피클");
    assertThat(saved.body()).doesNotContain("010-1234-5678");
    assertThat(captor.getValue().getLinkId()).isEqualTo(50L);
    assertThat(captor.getValue().getRoomId()).isEqualTo(1L);
  }

  @Test
  void givenWrongNonce_whenPosted_then400AndNothingSaved() {
    // given
    String token = issuedToken();

    // when / then
    assertThatThrownBy(() -> sut.post(token, REQUEST, "0".repeat(64), "글")).hasMessageContaining("400");
    assertThatThrownBy(() -> sut.post(token, REQUEST, null, "글")).hasMessageContaining("400");
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void givenTenPostsThisHour_whenLinkPostsAgain_then429() {
    // given
    String token = issuedToken();
    when(posts.countByLinkIdAndCreatedAtAfter(50L, NOW.minusHours(1))).thenReturn(10L);

    // when / then
    assertThatThrownBy(() -> sut.post(token, REQUEST, sut.nonce(AssistantRoomLinks.hash(token), REQUEST), "글"))
        .hasMessageContaining("429");
  }

  @Test
  void givenSameRequestIdTwice_whenPosted_thenOnePostIsReturned() {
    // given
    String token = issuedToken();
    String nonce = sut.nonce(AssistantRoomLinks.hash(token), REQUEST);
    var first = sut.post(token, REQUEST, nonce, "같은 글");
    var captor = ArgumentCaptor.forClass(AssistantRoomPost.class);
    verify(posts).saveAndFlush(captor.capture());
    when(posts.findByRoomIdAndRequestId(1L, REQUEST)).thenReturn(Optional.of(captor.getValue()));

    // when
    var second = sut.post(token, REQUEST, nonce, "같은 글");

    // then
    assertThat(second.postId()).isEqualTo(first.postId());
    verify(posts, times(1)).saveAndFlush(any());
  }

  @Test
  void givenOtherOwnersRoom_whenIssuingOrRevoking_then404() {
    // given / when / then
    assertThatThrownBy(() -> sut.issue(owner, 2L, "피클")).hasMessageContaining("404");
    when(links.findByIdAndRoomId(50L, 1L)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> sut.revoke(owner, 1L, 50L)).hasMessageContaining("404");
  }

  @Test
  void givenDefaultSet_whenIssuedAtOnce_thenPickleGeminiGrokLinksWithDistinctTokens() {
    // given
    var saved = new java.util.ArrayList<AssistantRoomLink>();
    doAnswer(call -> {
      AssistantRoomLink link = call.getArgument(0);
      if (link.getId() == null) AssistantRoomServiceTest.withId(link, ids.incrementAndGet());
      saved.add(link);
      return link;
    }).when(links).save(any());

    // when
    var issued = sut.issueDefaults(owner, 1L);

    // then
    assertThat(issued).extracting(AssistantRoomLinks.Issued::label).containsExactly("피클", "제미나이", "그록");
    assertThat(issued).extracting(AssistantRoomLinks.Issued::path).doesNotHaveDuplicates();
    assertThat(saved).extracting(AssistantRoomLink::getRoomId).containsOnly(1L);
  }

  @Test
  void givenActiveLinkForSameLabel_whenIssuedAgain_thenOldLinkIsTurnedOff() {
    // given
    var old = AssistantRoomServiceTest.withId(AssistantRoomLink.issue(1L, "피클", "f".repeat(64), NOW, NOW.plusDays(30)), 7L);
    when(links.findByRoomIdAndLabelAndRevokedAtIsNull(1L, "피클")).thenReturn(List.of(old));

    // when
    sut.issue(owner, 1L, "피클");

    // then
    assertThat(old.getRevokedAt()).isEqualTo(NOW);
    assertThat(stored.get().getRevokedAt()).isNull();
  }

  @Test
  void givenLinkUsed_whenOwnerListsLinks_thenLastUsedShownAndNoTokenOrHash() {
    // given
    String token = issuedToken();
    when(posts.findTop500ByRoomIdOrderByIdAsc(1L)).thenReturn(List.of());
    sut.page(token);
    when(links.findTop30ByRoomIdOrderByIdDesc(1L)).thenReturn(List.of(stored.get()));

    // when
    var listed = sut.list(owner, 1L);

    // then
    assertThat(listed).singleElement().satisfies(view -> {
      assertThat(view.lastUsedAt()).isEqualTo("2026-12-10T14:03+09:00");
      assertThat(view.status()).isEqualTo("ACTIVE");
      assertThat(view.toString()).doesNotContain(token).doesNotContain(stored.get().getTokenHash());
    });
  }

  @Test
  void givenClosedRoom_whenIssuing_then409() {
    // given
    room.close(NOW);

    // when / then
    assertThatThrownBy(() -> sut.issue(owner, 1L, "피클")).hasMessageContaining("409");
    assertThatThrownBy(() -> sut.issueDefaults(owner, 1L)).hasMessageContaining("409");
  }
}
