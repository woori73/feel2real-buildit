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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class AssistantRoomServiceTest {
  static final String REQUEST = "11111111-2222-4333-8444-555555555555";
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 5, 3);

  final AssistantRoomRepository rooms = mock();
  final AssistantRoomPostRepository posts = mock();
  final AssistantRoomService service = new AssistantRoomService(rooms, posts,
      Clock.fixed(Instant.parse("2026-12-10T05:03:00Z"), ZoneOffset.UTC));
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final AtomicLong ids = new AtomicLong(100);
  AssistantRoom room;

  @BeforeEach
  void givenOwnersOpenRoom() {
    room = withId(AssistantRoom.open(7L, "겨울 특강", "준비 의논", null, NOW), 1L);
    when(rooms.findByIdAndOwnerUserId(1L, 7L)).thenReturn(Optional.of(room));
    when(rooms.findByIdAndOwnerUserId(eq(1L), eq(8L))).thenReturn(Optional.empty());
    when(posts.findByRoomIdAndRequestId(anyLong(), any())).thenReturn(Optional.empty());
    when(posts.saveAndFlush(any())).thenAnswer(call -> withId(call.getArgument(0), ids.incrementAndGet()));
    when(rooms.save(any())).thenAnswer(call -> {
      AssistantRoom saved = call.getArgument(0);
      return saved.getId() == null ? withId(saved, ids.incrementAndGet()) : saved;
    });
  }

  static <T> T withId(T entity, long id) {
    ReflectionTestUtils.setField(entity, "id", id);
    return entity;
  }

  AssistantRoomService.PostRequest request(String label, String body) {
    return new AssistantRoomService.PostRequest(REQUEST, label, body, null);
  }

  @Test
  void givenConnectorPost_whenSaved_thenLabelKindClientAndKstTimeAreKept() {
    // given
    var post = request("ChatGPT", "수업 자료는 제가 정리할게요.");

    // when
    var saved = service.postAsConnector(owner, 1L, post, "ChatGPT");

    // then
    assertThat(saved.authorLabel()).isEqualTo("ChatGPT");
    assertThat(saved.authorKind()).isEqualTo("AI_CONNECTOR");
    assertThat(saved.mcpClientName()).isEqualTo("ChatGPT");
    assertThat(saved.createdAt()).isEqualTo("2026-12-10T14:03+09:00");
    verify(rooms).save(room);
  }

  @Test
  void givenAnotherOwner_whenReadingOrPosting_thenRoomIsNotFoundAndNothingIsSaved() {
    // given
    var stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR");

    // when / then
    assertThatThrownBy(() -> service.read(stranger, 1L, null))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    assertThatThrownBy(() -> service.postAsConnector(stranger, 1L, request("Claude", "안녕"), "Claude"))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void givenStudentAccount_whenListing_thenForbidden() {
    // given
    var student = new AuthenticatedPrincipal(9L, "student", "STUDENT");

    // when / then
    assertThatThrownBy(() -> service.list(student, true)).hasMessageContaining("403");
    verifyNoInteractions(rooms);
  }

  @Test
  void givenSameRequestIdAndSameBody_whenRetried_thenReturnFirstPostWithoutSecondSave() {
    // given
    var first = withId(AssistantRoomPost.of(1L, "Claude", AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude",
        "제가 문제를 만들게요.", null, REQUEST, null, NOW), 55L);
    when(posts.findByRoomIdAndRequestId(1L, REQUEST)).thenReturn(Optional.of(first));

    // when
    var again = service.postAsConnector(owner, 1L, request("Claude", "제가 문제를 만들게요."), "Claude");

    // then
    assertThat(again.postId()).isEqualTo(55L);
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void givenSameRequestIdWithDifferentBody_whenPosted_thenConflict() {
    // given
    var first = withId(AssistantRoomPost.of(1L, "Claude", AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude",
        "원래 글", null, REQUEST, null, NOW), 55L);
    when(posts.findByRoomIdAndRequestId(1L, REQUEST)).thenReturn(Optional.of(first));

    // when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("Claude", "바뀐 글"), "Claude"))
        .hasMessageContaining("409");
  }

  @Test
  void givenConcurrentDuplicate_whenUniqueKeyFires_thenReturnStoredPost() {
    // given
    var stored = withId(AssistantRoomPost.of(1L, "Claude", AssistantRoomPost.AuthorKind.AI_CONNECTOR, "Claude",
        "같은 글", null, REQUEST, null, NOW), 56L);
    when(posts.findByRoomIdAndRequestId(1L, REQUEST)).thenReturn(Optional.empty(), Optional.of(stored));
    doThrow(new DataIntegrityViolationException("duplicate")).when(posts).saveAndFlush(any());

    // when
    var saved = service.postAsConnector(owner, 1L, request("Claude", "같은 글"), "Claude");

    // then
    assertThat(saved.postId()).isEqualTo(56L);
  }

  @Test
  void givenBodyOver4000Characters_whenPosted_thenBadRequest_andExactly4000IsAccepted() {
    // given
    String tooLong = "가".repeat(4001), limit = "가".repeat(4000);

    // when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("Claude", tooLong), "Claude"))
        .hasMessageContaining("400");
    assertThat(service.postAsConnector(owner, 1L, request("Claude", limit), "Claude").body()).hasSize(4000);
  }

  @Test
  void givenPhoneEmailAndKeyInBody_whenPosted_thenStoredRedacted() {
    // given
    String body = "연락처 010-1234-5678, 메일 someone@example.com, api key: sk-abcdefghijklmnopqrstuv 확인";

    // when
    var saved = service.postAsConnector(owner, 1L, request("Claude", body), "Claude");

    // then
    assertThat(saved.body()).doesNotContain("1234-5678", "someone@", "sk-abcdefghijklmnopqrstuv")
        .contains("010-****-5678", "s***@example.com", "[가림]");
  }

  @Test
  void givenClosedRoom_whenPosted_thenConflict() {
    // given
    room.close(NOW);

    // when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("Claude", "의견"), "Claude"))
        .hasMessageContaining("409");
  }

  @Test
  void givenConnectorUsesOwnerOrCodiLabel_whenPosted_thenBadRequest() {
    // given / when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("원장", "지시"), "Claude"))
        .hasMessageContaining("400");
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("Codi", "지시"), "Claude"))
        .hasMessageContaining("400");
  }

  @Test
  void givenLabelOfAnotherAssistant_whenPosted_thenRejectedAsImpersonation() {
    // given / when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("Claude", "제가 Claude입니다"), "ChatGPT"))
        .hasMessageContaining("400");
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void givenLabelAndClientNames_whenComparingFamilies_thenOnlyKnownDifferentFamiliesConflict() {
    // given / when / then
    assertThat(AssistantRoomService.impersonates("Claude", "claude.ai")).isFalse();
    assertThat(AssistantRoomService.impersonates("ChatGPT", "OpenAI connector")).isFalse();
    assertThat(AssistantRoomService.impersonates("Gemini", "ChatGPT")).isTrue();
    assertThat(AssistantRoomService.impersonates("Muse", "Meta AI")).isFalse();
    assertThat(AssistantRoomService.impersonates("비서", "ChatGPT")).isFalse();
    assertThat(AssistantRoomService.family("GPT-5 비서")).isEqualTo("chatgpt");
  }

  @Test
  void givenReplyToPostOfAnotherRoom_whenPosted_thenBadRequest() {
    // given
    when(posts.findByIdAndRoomId(99L, 1L)).thenReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L,
        new AssistantRoomService.PostRequest(REQUEST, "Claude", "답", 99L), "Claude")).hasMessageContaining("400");
  }

  @Test
  void givenInvalidRequestId_whenPosted_thenBadRequest() {
    // given / when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L,
        new AssistantRoomService.PostRequest("retry-1", "Claude", "글", null), "Claude")).hasMessageContaining("400");
  }

  @Test
  void givenOwnerPost_whenSaved_thenLabelIsAlwaysOwner() {
    // given / when
    var saved = service.postAsOwner(owner, 1L, REQUEST, "Claude가 문제, ChatGPT가 안내문을 맡아 주세요.", null);

    // then
    assertThat(saved.authorLabel()).isEqualTo("원장");
    assertThat(saved.authorKind()).isEqualTo("OWNER");
    assertThat(saved.mcpClientName()).isNull();
  }

  @Test
  void givenCodiPost_whenSaved_thenKindIsCodiAndLabelIsAlwaysCodi() {
    // given
    String body = "원장님 승인: Claude는 문제, ChatGPT는 안내문을 맡아 주세요.";

    // when
    var saved = service.postAsCodi(owner, 1L, REQUEST, body, null);

    // then
    assertThat(saved.authorLabel()).isEqualTo("코디");
    assertThat(saved.authorKind()).isEqualTo("CODI");
    assertThat(saved.mcpClientName()).isNull();
    assertThat(saved.body()).isEqualTo(body);
    verify(rooms).save(room);
  }

  @Test
  void givenRelayedAnswerOfAnotherAssistant_whenCodiPostsIt_thenKindIsRelayedAndLabelNamesTheAssistant() {
    // given: 비서방 링크를 열지 못하는 비서의 답을 원장이 붙여 온 글
    String body = "저는 학부모 안내문을 맡겠습니다.";

    // when
    var saved = service.postAsRelay(owner, 1L, REQUEST, "  코파일럿 ", body, null);

    // then
    assertThat(saved.authorLabel()).isEqualTo("코파일럿 · 코디 전달");
    assertThat(saved.authorKind()).isEqualTo("RELAYED");
    assertThat(saved.mcpClientName()).isNull();
    assertThat(saved.body()).isEqualTo(body);
    verify(rooms).save(room);
  }

  @Test
  void givenRelayNameOver20OrBlankOrReserved_whenPosted_thenBadRequest_andExactly20IsAccepted() {
    // given
    String twenty = "가".repeat(20);

    // when / then
    for (String bad : new String[] {"가".repeat(21), "  ", null, "코디", "원장", "코파\n일럿"}) {
      assertThatThrownBy(() -> service.postAsRelay(owner, 1L, REQUEST, bad, "의견", null))
          .isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
    }
    verify(posts, never()).saveAndFlush(any());
    assertThat(service.postAsRelay(owner, 1L, REQUEST, twenty, "의견", null).authorLabel())
        .isEqualTo(twenty + " · 코디 전달");
  }

  @Test
  void givenCodiRetriesSameRequestId_whenPosted_thenFirstPostIsReturnedWithoutSecondSave() {
    // given
    var first = withId(AssistantRoomPost.of(1L, "코디", AssistantRoomPost.AuthorKind.CODI, null,
        "정리했습니다.", null, REQUEST, null, NOW), 77L);
    when(posts.findByRoomIdAndRequestId(1L, REQUEST)).thenReturn(Optional.of(first));

    // when
    var again = service.postAsCodi(owner, 1L, REQUEST, "정리했습니다.", null);

    // then
    assertThat(again.postId()).isEqualTo(77L);
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void givenCodiRepostsSameBodyWithNewRequestId_whenPosted_thenLatestCodiPostIsReturned() {
    // given
    var first = earlier("코디", AssistantRoomPost.AuthorKind.CODI, "정리했습니다.", NOW.minusMinutes(1));
    when(posts.findFirstByRoomIdAndAuthorLabelAndAuthorKindOrderByIdDesc(1L, "코디", "CODI"))
        .thenReturn(Optional.of(first));

    // when
    var saved = service.postAsCodi(owner, 1L, REQUEST, "정리했습니다.", null);

    // then
    assertThat(saved.postId()).isEqualTo(50L);
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void givenConnectorUsesKoreanCodiLabel_whenPosted_thenBadRequest() {
    // given / when / then
    assertThatThrownBy(() -> service.postAsConnector(owner, 1L, request("코디", "지시"), "ChatGPT"))
        .hasMessageContaining("400");
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void givenFiftyOnePostsAfterCursor_whenRead_thenFiftyShownWithNextCursor() {
    // given
    var page = new ArrayList<AssistantRoomPost>();
    for (long i = 11; i <= 61; i++)
      page.add(withId(AssistantRoomPost.of(1L, "Claude", AssistantRoomPost.AuthorKind.AI_CONNECTOR, null, "글" + i,
          null, REQUEST, null, NOW), i));
    when(posts.findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(1L, 10L)).thenReturn(page);

    // when
    var transcript = service.read(owner, 1L, 10L);

    // then
    assertThat(transcript.posts()).hasSize(50);
    assertThat(transcript.hasMore()).isTrue();
    assertThat(transcript.nextAfterPostId()).isEqualTo(60L);
    assertThat(transcript.room().topic()).isEqualTo("준비 의논");
  }

  static List<AssistantRoomPost> postsNewestFirst(long from, long to) {
    var list = new ArrayList<AssistantRoomPost>();
    for (long i = from; i >= to; i--)
      list.add(withId(AssistantRoomPost.of(1L, "Claude", AssistantRoomPost.AuthorKind.AI_CONNECTOR, null, "글" + i,
          null, REQUEST, null, NOW), i));
    return list;
  }

  @Test
  void givenRoomWith500PlusPosts_whenRecentRead_thenLatest30NewestFirstWithOlderCursor() {
    // given: 31개만 읽어(30 + 하나 더) 이전 글이 남았는지 안다
    var pageable = org.mockito.ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
    when(posts.findByRoomIdOrderByIdDesc(eq(1L), pageable.capture())).thenReturn(postsNewestFirst(531, 501));

    // when
    var recent = service.recent(owner, 1L, null, null);

    // then
    assertThat(pageable.getValue().getPageSize()).isEqualTo(31);
    assertThat(recent.posts()).hasSize(30);
    assertThat(recent.posts()).extracting(AssistantRoomService.PostView::postId).startsWith(531L, 530L).endsWith(502L);
    assertThat(recent.hasOlder()).isTrue();
    assertThat(recent.olderBeforePostId()).isEqualTo(502L);
    assertThat(recent.room().title()).isEqualTo("겨울 특강");
  }

  @Test
  void givenBeforeCursorAtTheStart_whenRecentRead_thenLastOlderPostsAndNoMoreCursor() {
    // given
    when(posts.findByRoomIdAndIdLessThanOrderByIdDesc(eq(1L), eq(4L), any())).thenReturn(postsNewestFirst(3, 1));

    // when
    var recent = service.recent(owner, 1L, 4L, 30);

    // then
    assertThat(recent.posts()).extracting(AssistantRoomService.PostView::postId).containsExactly(3L, 2L, 1L);
    assertThat(recent.hasOlder()).isFalse();
    assertThat(recent.olderBeforePostId()).isNull();
    verify(posts, never()).findByRoomIdOrderByIdDesc(anyLong(), any());
  }

  @Test
  void givenLimitMissingTooSmallOrTooLarge_whenClamped_thenDefault30AndAtMost100() {
    // given / when / then
    assertThat(AssistantRoomService.recentLimit(null)).isEqualTo(30);
    assertThat(AssistantRoomService.recentLimit(0)).isEqualTo(30);
    assertThat(AssistantRoomService.recentLimit(10)).isEqualTo(10);
    assertThat(AssistantRoomService.recentLimit(1000)).isEqualTo(100);
  }

  @Test
  void givenAnotherOwner_whenRecentRead_thenNotFound() {
    // given
    var stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR");

    // when / then
    assertThatThrownBy(() -> service.recent(stranger, 1L, null, null)).hasMessageContaining("404");
    verify(posts, never()).findByRoomIdOrderByIdDesc(anyLong(), any());
  }

  @Test
  void givenSameCreateRequestId_whenRetried_thenSameRoomIsReturned() {
    // given
    var existing = withId(AssistantRoom.open(7L, "겨울 특강", "", REQUEST, NOW), 5L);
    when(rooms.findByOwnerUserIdAndRequestId(7L, REQUEST)).thenReturn(Optional.of(existing));

    // when
    var created = service.create(owner, "겨울 특강", null, REQUEST);

    // then
    assertThat(created.roomId()).isEqualTo(5L);
    verify(rooms, never()).save(any());
  }

  @Test
  void givenNewRoom_whenCreated_thenOpenAndOwnedByCaller() {
    // given / when
    var created = service.create(owner, "  학부모 설명회  ", "자료 나누기", null);

    // then
    assertThat(created.status()).isEqualTo("OPEN");
    assertThat(created.title()).isEqualTo("학부모 설명회");
    verify(rooms).save(argThat(r -> r.getOwnerUserId() == 7L));
  }

  @Test
  void givenOpenRoom_whenClosed_thenStatusClosed() {
    // given / when
    var closed = service.close(owner, 1L);

    // then
    assertThat(closed.status()).isEqualTo("CLOSED");
  }

  @Test
  void givenOwnerRoom_whenDeleted_thenPostsAndRoomArePhysicallyDeleted() {
    // given / when
    service.deleteRoom(owner, 1L);

    // then
    var order = inOrder(posts, rooms);
    order.verify(posts).deleteByRoomId(1L);
    order.verify(rooms).delete(room);
  }

  @Test
  void givenPostOfAnotherRoom_whenOwnerDeletesIt_thenNotFound() {
    // given
    when(posts.findByIdAndRoomId(3L, 1L)).thenReturn(Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.deletePost(owner, 1L, 3L)).hasMessageContaining("404");
    verify(posts, never()).delete(any());
  }

  @Test
  void givenOpenOnly_whenListing_thenOnlyOpenRoomsQueried() {
    // given
    when(rooms.findTop30ByOwnerUserIdAndStatusOrderByUpdatedAtDescIdDesc(7L, "OPEN")).thenReturn(List.of(room));

    // when
    var listed = service.list(owner, true);

    // then
    assertThat(listed).extracting(AssistantRoomService.RoomView::roomId).containsExactly(1L);
  }

  AssistantRoomPost earlier(String label, AssistantRoomPost.AuthorKind kind, String body, LocalDateTime at) {
    return withId(AssistantRoomPost.of(1L, label, kind, null, body, null,
        "99999999-2222-4333-8444-555555555555", null, at), 50L);
  }

  @Test
  void givenSameAuthorRepostsSameBodyWithNewRequestId_whenPosted_thenFirstPostIsReturnedWithoutSecondSave() {
    // given: 웹 화면을 새로 열어 같은 글을 다시 보냄 (줄바꿈만 \r\n으로 다름)
    var first = earlier("그록", AssistantRoomPost.AuthorKind.AI_CONNECTOR, "사례 조사 결과\n1. 첫째", NOW.minusMinutes(2));
    when(posts.findFirstByRoomIdAndAuthorLabelAndAuthorKindOrderByIdDesc(1L, "그록", "AI_CONNECTOR"))
        .thenReturn(Optional.of(first));

    // when
    var saved = service.postAsConnector(owner, 1L, request("그록", "사례 조사 결과\r\n1. 첫째 "), "그록");

    // then
    assertThat(saved.postId()).isEqualTo(50L);
    verify(posts, never()).saveAndFlush(any());
  }

  @Test
  void givenSameAuthorWithDifferentBody_whenPosted_thenNewPostIsSaved() {
    // given
    var first = earlier("그록", AssistantRoomPost.AuthorKind.AI_CONNECTOR, "첫 의견", NOW.minusMinutes(2));
    when(posts.findFirstByRoomIdAndAuthorLabelAndAuthorKindOrderByIdDesc(1L, "그록", "AI_CONNECTOR"))
        .thenReturn(Optional.of(first));

    // when
    var saved = service.postAsConnector(owner, 1L, request("그록", "두 번째 의견"), "그록");

    // then
    assertThat(saved.postId()).isNotEqualTo(50L);
    verify(posts).saveAndFlush(any());
  }

  @Test
  void givenSameBodyOlderThanOneDay_whenPosted_thenNewPostIsSaved() {
    // given
    var first = earlier("그록", AssistantRoomPost.AuthorKind.AI_CONNECTOR, "매일 점검 이상 없음", NOW.minusHours(25));
    when(posts.findFirstByRoomIdAndAuthorLabelAndAuthorKindOrderByIdDesc(1L, "그록", "AI_CONNECTOR"))
        .thenReturn(Optional.of(first));

    // when
    service.postAsConnector(owner, 1L, request("그록", "매일 점검 이상 없음"), "그록");

    // then
    verify(posts).saveAndFlush(any());
  }

  @Test
  void givenTextsDifferingOnlyInLineEndsAndEdges_whenCompared_thenSame() {
    // given / when / then
    assertThat(AssistantRoomService.sameText("a\r\nb ", " a\nb")).isTrue();
    assertThat(AssistantRoomService.sameText("a b", "a  b")).isFalse();
    assertThat(AssistantRoomService.sameText(null, "a")).isFalse();
  }

  @Test
  void givenPostWithAttachment_whenOwnerReadsAndThenDeletesPost_thenMetadataShownAndFilesDiscarded() {
    // given
    var files = mock(AssistantRoomAttachments.class);
    service.setAttachments(files);
    var post = withId(AssistantRoomPost.of(1L, "피클", AssistantRoomPost.AuthorKind.AI_LINK, null, "첨부 파일을 올렸습니다.",
        null, REQUEST, null, NOW), 20L);
    when(posts.findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(1L, 0L)).thenReturn(List.of(post));
    when(posts.findByIdAndRoomId(20L, 1L)).thenReturn(Optional.of(post));
    var view = new AssistantRoomAttachments.AttachmentView(301L, "카드.csv", "text/csv", 30, true, "t");
    when(files.views(List.of(20L))).thenReturn(java.util.Map.of(20L, List.of(view)));

    // when
    var read = service.read(owner, 1L, null);
    service.deletePost(owner, 1L, 20L);

    // then: 글 본문은 그대로이고 첨부는 정보만 붙는다
    assertThat(read.posts().getFirst().attachments()).containsExactly(view);
    assertThat(read.posts().getFirst().body()).isEqualTo("첨부 파일을 올렸습니다.");
    verify(files).discardForPost(20L);
    verify(posts).delete(post);
  }
}
