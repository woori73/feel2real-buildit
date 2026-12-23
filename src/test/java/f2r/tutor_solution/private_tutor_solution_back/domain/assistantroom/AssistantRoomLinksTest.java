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
  void givenLinkToken_whenDownloading_thenOnlyThatRoomsSharedFileIsAsked() {
    // given
    var files = mock(AssistantRoomAttachments.class);
    var file = new AssistantRoomAttachments.Stored(9L, 1L, 3L, "안내문.hwpx", "application/hwp+zip", 5, "k");
    when(files.sharedFile(1L, 9L)).thenReturn(file);
    sut.setAttachments(files);
    String token = issuedToken();
    // when / then
    assertThat(sut.file(token, 9L)).isEqualTo(file);
    assertThatThrownBy(() -> sut.file("x".repeat(43), 9L)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenSignedFilePath_whenOpened_thenWorksForAnHourAndRejectsChangedKey() {
    // given
    var files = mock(AssistantRoomAttachments.class);
    var file = new AssistantRoomAttachments.Stored(9L, 1L, 3L, "안내문.pdf", "application/pdf", 5, "k");
    when(files.sharedFile(1L, 9L)).thenReturn(file);
    sut.setAttachments(files);
    String key = sut.filePath(1L, 9L).substring("/r/file/".length());
    var later = new AssistantRoomLinks(new AssistantRoomService(rooms, posts,
        Clock.fixed(Instant.parse("2026-12-10T06:03:01Z"), ZoneOffset.UTC)), rooms, links, posts, new byte[32]);
    later.setAttachments(files);
    // when / then
    assertThat(sut.fileByKey(key)).isEqualTo(file);
    for (String bad : List.of(key.replaceFirst("1\\.9", "1.8"), key.substring(0, key.length() - 1), "x", ""))
      assertThatThrownBy(() -> sut.fileByKey(bad)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> later.fileByKey(key)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenIssuedLink_whenPageOpened_thenRoomPostsAndFormNonceAreGiven() {
    // given
    String token = issuedToken();
    when(posts.findTop51ByRoomIdAndIdLessThanOrderByIdDesc(1L, Long.MAX_VALUE)).thenReturn(List.of());

    // when
    var page = sut.page(token);

    // then
    assertThat(page.room().title()).isEqualTo("겨울 특강");
    assertThat(page.label()).isEqualTo("피클");
    assertThat(page.formNonce()).isEqualTo(sut.nonce(AssistantRoomLinks.hash(token), page.formRequestId()));
  }

  @Test
  void givenRoomWithManyPosts_whenPageOpened_thenNewestFiftyFirstWithOlderCursor() {
    // given: 글이 500개를 넘어도 새 글이 보여야 한다
    String token = issuedToken();
    var found = new java.util.ArrayList<AssistantRoomPost>();
    for (long id = 554; id >= 504; id--)
      found.add(AssistantRoomServiceTest.withId(AssistantRoomPost.of(1L, "뮤즈", AssistantRoomPost.AuthorKind.AI_LINK, null,
          "글" + id, null, "r" + id, null, NOW), id));
    when(posts.findTop51ByRoomIdAndIdLessThanOrderByIdDesc(1L, Long.MAX_VALUE)).thenReturn(found);

    // when
    var page = sut.page(token);

    // then
    assertThat(page.posts()).hasSize(50);
    assertThat(page.posts().getFirst().postId()).isEqualTo(554L);
    assertThat(page.olderBeforePostId()).isEqualTo(505L);
    assertThat(page.latestPage()).isTrue();
    assertThat(page.latest().getFirst().postId()).isEqualTo(554L);
  }

  @Test
  void givenBeforeCursor_whenPageOpened_thenOlderPostsAskedAndNotLatestPage() {
    // given
    String token = issuedToken();
    when(posts.findTop51ByRoomIdAndIdLessThanOrderByIdDesc(1L, 505L)).thenReturn(List.of());

    // when
    var page = sut.page(token, 505L);

    // then
    assertThat(page.posts()).isEmpty();
    assertThat(page.olderBeforePostId()).isNull();
    assertThat(page.latestPage()).isFalse();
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
  void givenOwnerAlreadyPastedLink_whenAskRunIssuesLinkForSameLabel_thenPreviousLinkStillResolves() {
    // given: 원장이 다른 비서 앱에 붙여 둔 「제미나이」 링크 하나(모든 저장 링크를 해시로 찾게 한다)
    var saved = new java.util.HashMap<String, AssistantRoomLink>();
    doAnswer(call -> {
      AssistantRoomLink link = call.getArgument(0);
      if (link.getId() == null) AssistantRoomServiceTest.withId(link, ids.incrementAndGet());
      saved.put(link.getTokenHash(), link);
      return link;
    }).when(links).save(any());
    doAnswer(call -> Optional.ofNullable(saved.get(call.<String>getArgument(0)))).when(links).findByTokenHash(any());
    when(links.findByRoomIdAndLabelAndRevokedAtIsNull(1L, "제미나이"))
        .thenAnswer(call -> saved.values().stream().filter(l -> l.getRevokedAt() == null).toList());
    when(posts.findTop51ByRoomIdAndIdLessThanOrderByIdDesc(1L, Long.MAX_VALUE)).thenReturn(List.of());
    String pasted = sut.issue(owner, 1L, "제미나이").path().substring(AssistantRoomLinks.PATH.length());

    // when: 코디가 비서들에게 묻기를 두 번 돌린다
    String first = sut.issueKeepingOthers(owner, 1L, "제미나이").path().substring(AssistantRoomLinks.PATH.length());
    sut.issueKeepingOthers(owner, 1L, "제미나이");

    // then: 붙여 둔 링크와 묻기 링크가 모두 열린다
    assertThat(sut.page(pasted).label()).isEqualTo("제미나이");
    assertThat(sut.page(first).label()).isEqualTo("제미나이");
    assertThat(saved.values()).allSatisfy(link -> assertThat(link.getRevokedAt()).isNull());
  }

  @Test
  void givenAskLinksExist_whenOwnerIssuesNewLinkExplicitly_thenAllOldLinksForLabelAreTurnedOff() {
    // given
    var saved = new java.util.HashMap<String, AssistantRoomLink>();
    doAnswer(call -> {
      AssistantRoomLink link = call.getArgument(0);
      if (link.getId() == null) AssistantRoomServiceTest.withId(link, ids.incrementAndGet());
      saved.put(link.getTokenHash(), link);
      return link;
    }).when(links).save(any());
    when(links.findByRoomIdAndLabelAndRevokedAtIsNull(1L, "제미나이"))
        .thenAnswer(call -> saved.values().stream().filter(l -> l.getRevokedAt() == null).toList());
    sut.issueKeepingOthers(owner, 1L, "제미나이");
    sut.issueKeepingOthers(owner, 1L, "제미나이");

    // when: 원장이 「새 링크」를 직접 만든다
    String fresh = sut.issue(owner, 1L, "제미나이").path().substring(AssistantRoomLinks.PATH.length());

    // then: 새 링크 하나만 켜져 있다
    assertThat(saved.values()).filteredOn(link -> link.getRevokedAt() == null)
        .singleElement().satisfies(link -> assertThat(link.getTokenHash()).isEqualTo(AssistantRoomLinks.hash(fresh)));
  }

  @Test
  void givenLinkUsed_whenOwnerListsLinks_thenLastUsedShownAndNoTokenOrHash() {
    // given
    String token = issuedToken();
    when(posts.findTop51ByRoomIdAndIdLessThanOrderByIdDesc(1L, Long.MAX_VALUE)).thenReturn(List.of());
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

  /** 링크 글 첨부(V1219): 실제 첨부 서비스 + 가짜 저장소. */
  AssistantRoomAttachmentRepository wireAttachments(java.util.Map<String, byte[]> stored) throws Exception {
    AssistantRoomAttachmentRepository files = mock();
    var storage = mock(f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage.class);
    when(storage.saveRaw(eq(7L), any(), any(), anyLong())).thenAnswer(call -> {
      stored.put(call.getArgument(1), ((java.io.InputStream) call.getArgument(2)).readAllBytes());
      return (String) call.getArgument(1);
    });
    when(files.save(any())).thenAnswer(call -> AssistantRoomServiceTest.withId(call.getArgument(0), ids.incrementAndGet()));
    var attachments = new AssistantRoomAttachments(rooms, posts, files, storage,
        Clock.fixed(Instant.parse("2026-12-10T05:03:00Z"), ZoneOffset.UTC));
    sut.setAttachments(attachments);
    service.setAttachments(attachments);
    return files;
  }

  static org.springframework.mock.web.MockMultipartFile upload(String name, byte[] bytes) {
    return new org.springframework.mock.web.MockMultipartFile("files", name, "application/octet-stream", bytes);
  }

  @Test
  void givenLinkPostWithCsvOnly_whenSent_thenPostCreatedWithDefaultBodyAndFileStoredNotEchoed() throws Exception {
    // given
    var stored = new java.util.HashMap<String, byte[]>();
    var files = wireAttachments(stored);
    String token = issuedToken();
    String nonce = sut.nonce(AssistantRoomLinks.hash(token), REQUEST);
    byte[] csv = "승인일,카드번호,금액\n2026-12-01,9410-1234-5678-9012,33000\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);

    // when
    var saved = sut.post(token, REQUEST, nonce, "  ", List.of(upload("12월 카드.csv", csv)));

    // then
    var post = ArgumentCaptor.forClass(AssistantRoomPost.class);
    verify(posts).saveAndFlush(post.capture());
    assertThat(post.getValue().getBody()).isEqualTo(AssistantRoomLinks.FILES_ONLY_BODY).doesNotContain("33000", "9410");
    assertThat(saved.attachments()).hasSize(1);
    assertThat(saved.attachments().getFirst().filename()).isEqualTo("12월 카드.csv");
    assertThat(stored.values()).containsExactly(csv);
    var row = ArgumentCaptor.forClass(AssistantRoomAttachment.class);
    verify(files).save(row.capture());
    assertThat(row.getValue().getPostId()).isEqualTo(saved.postId());
  }

  @Test
  void givenHwpxAndPdf_whenLinkPosts_thenBothSaved() throws Exception {
    // given: 원장 실사용 2026-12-23 — 버드가 한글 파일을 올리지 못했다
    var stored = new java.util.HashMap<String, byte[]>();
    wireAttachments(stored);
    String token = issuedToken();
    String nonce = sut.nonce(AssistantRoomLinks.hash(token), REQUEST);

    // when
    var saved = sut.post(token, REQUEST, nonce, "의견", List.of(upload("신청서.hwpx", "PK".getBytes()), upload("참고.pdf", "%PDF-1".getBytes())));

    // then
    assertThat(saved.attachments()).extracting(a -> a.filename()).containsExactly("신청서.hwpx", "참고.pdf");
    assertThat(stored).hasSize(2);
  }

  @Test
  void givenTooManyFiles_whenLinkPosts_thenRejectedAndNoPostCreated() throws Exception {
    // given
    var stored = new java.util.HashMap<String, byte[]>();
    wireAttachments(stored);
    String token = issuedToken();
    String nonce = sut.nonce(AssistantRoomLinks.hash(token), REQUEST);
    var many = java.util.stream.IntStream.range(0, 21).mapToObj(n -> (org.springframework.web.multipart.MultipartFile) upload(n + ".pdf", "%PDF-1".getBytes())).toList();

    // when / then
    assertThatThrownBy(() -> sut.post(token, REQUEST, nonce, "파일", many))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("20개");
    verify(posts, never()).saveAndFlush(any());
    assertThat(stored).isEmpty();
  }
}
