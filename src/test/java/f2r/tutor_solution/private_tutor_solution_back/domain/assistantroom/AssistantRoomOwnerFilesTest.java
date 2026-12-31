package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class AssistantRoomOwnerFilesTest {
  static final String REQUEST = "11111111-2222-4333-8444-555555555555";
  static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 3, 0);

  final AssistantRoomService rooms = mock();
  final AssistantRoomAttachments attachments = mock();
  final AssistantRoomOwnerFiles sut = new AssistantRoomOwnerFiles(rooms, attachments);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  final List<List<String>> attachedNames = new ArrayList<>();
  AssistantRoom room;

  static MockMultipartFile video(String name, int size) {
    return new MockMultipartFile("files", name, "video/mp4", AssistantRoomFilesTest.mp4("isom", size));
  }

  static AssistantRoomService.PostView post(long id, String kind) {
    return new AssistantRoomService.PostView(id, kind.equals("CODI") ? "코디" : "원장", kind, null, "본문", null, "t");
  }

  @BeforeEach
  void givenOwnersOpenRoom() throws Exception {
    room = AssistantRoomServiceTest.withId(AssistantRoom.open(7L, "내 비서방", "", null, NOW), 1L);
    when(rooms.room(owner, 1L)).thenReturn(room);
    when(rooms.postAsOwner(eq(owner), eq(1L), any(), any(), any())).thenReturn(post(40L, "OWNER"));
    when(rooms.postAsCodi(eq(owner), eq(1L), any(), any(), any())).thenReturn(post(41L, "CODI"));
    when(attachments.views(anyList())).thenReturn(Map.of());
    when(attachments.attach(eq(room), anyLong(), anyList())).thenAnswer(call -> {
      List<AssistantRoomFiles.Staged> staged = call.getArgument(2);
      attachedNames.add(staged.stream().map(AssistantRoomFiles.Staged::filename).toList());
      return staged.stream().map(s -> new AssistantRoomAttachments.AttachmentView(500L, s.filename(), s.contentType(),
          s.size(), true, "t")).toList();
    });
  }

  @Test
  void givenTextAndVideoOver10Mb_whenOwnerPosts_thenOwnerPostWithVideoAttachment() {
    // given
    var file = video("화면녹화.mp4", 11 * 1024 * 1024);

    // when
    var saved = sut.post(owner, 1L, REQUEST, "이 영상 봐 주세요", null, List.of(file));

    // then
    verify(rooms).postAsOwner(owner, 1L, REQUEST, "이 영상 봐 주세요", null);
    assertThat(attachedNames).containsExactly(List.of("화면녹화.mp4"));
    assertThat(saved.attachments()).extracting(AssistantRoomAttachments.AttachmentView::contentType).containsExactly("video/mp4");
  }

  @Test
  void givenFilesOnly_whenOwnerPosts_thenBodyListsFileNames() {
    // given
    var file = new MockMultipartFile("files", "카드.csv", "text/csv", "a,b\n1,2\n".getBytes(StandardCharsets.UTF_8));

    // when
    sut.post(owner, 1L, REQUEST, "  ", null, List.of(file));

    // then
    verify(rooms).postAsOwner(owner, 1L, REQUEST, "첨부 파일: 카드.csv", null);
  }

  @Test
  void givenNoFiles_whenOwnerPosts_thenPlainPostWithoutStaging() {
    // given
    var empty = new MockMultipartFile("files", "", null, new byte[0]);

    // when
    sut.post(owner, 1L, REQUEST, "글만", 3L, List.of(empty));

    // then
    verify(rooms).postAsOwner(owner, 1L, REQUEST, "글만", 3L);
    verifyNoInteractions(attachments);
  }

  @Test
  void givenOneBadFile_whenOwnerPosts_thenNoPostIsCreated() {
    // given: 두 번째 파일이 빈 파일
    var good = video("a.mp4", 64);
    var bad = new MockMultipartFile("files", "b.mp4", "video/mp4", new byte[0]);

    // when / then
    assertThatThrownBy(() -> sut.post(owner, 1L, REQUEST, "x", null, List.of(good, bad)))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("빈 파일");
    verify(rooms, never()).postAsOwner(any(), anyLong(), any(), any(), any());
  }

  @Test
  void givenFileOver300Mb_whenOwnerPosts_then413BeforeReading() {
    // given
    var big = new MockMultipartFile("files", "큰.pdf", "application/pdf", new byte[1]) {
      @Override
      public long getSize() {
        return AssistantRoomFiles.MAX_UPLOAD_BYTES + 1;
      }
    };

    // when / then
    assertThatThrownBy(() -> sut.post(owner, 1L, REQUEST, "x", null, List.of(big)))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(413));
    verify(rooms, never()).postAsOwner(any(), anyLong(), any(), any(), any());
  }

  @Test
  void givenTooManyFiles_whenOwnerPosts_then400() {
    // given
    var many = java.util.stream.IntStream.range(0, 21).mapToObj(i -> video(i + ".mp4", 64)).toList();

    // when / then
    assertThatThrownBy(() -> sut.post(owner, 1L, REQUEST, "x", null, List.copyOf(many)))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("20개");
  }

  @Test
  void givenSameRequestAlreadyWithSameFile_whenRetried_thenExistingPostReturnedWithoutReattaching() {
    // given
    var file = video("a.mp4", 64);
    var had = new AssistantRoomAttachments.AttachmentView(9L, "a.mp4", "video/mp4", 64, true, "t");
    when(attachments.views(List.of(40L))).thenReturn(Map.of(40L, List.of(had)));

    // when
    var saved = sut.post(owner, 1L, REQUEST, "x", null, List.of(file));

    // then
    assertThat(saved.attachments()).containsExactly(had);
    assertThat(attachedNames).isEmpty();
  }

  @Test
  void givenRepeatedTextWithDifferentFile_whenPosted_then409InsteadOfDroppingFile() {
    // given
    var had = new AssistantRoomAttachments.AttachmentView(9L, "old.mp4", "video/mp4", 64, true, "t");
    when(attachments.views(List.of(40L))).thenReturn(Map.of(40L, List.of(had)));

    // when / then
    assertThatThrownBy(() -> sut.post(owner, 1L, REQUEST, "x", null, List.of(video("new.mp4", 64))))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
  }

  @Test
  void givenOwnersOwnPost_whenMoreFilesAttached_thenAttachedToThatPost() {
    // given
    var ownerPost = AssistantRoomServiceTest.withId(AssistantRoomPost.of(1L, "원장", AssistantRoomPost.AuthorKind.OWNER,
        null, "영상", null, REQUEST, null, NOW), 40L);
    when(rooms.ownerPost(room, 40L)).thenReturn(ownerPost);

    // when
    var views = sut.attach(owner, 1L, 40L, List.of(video("2.mp4", 64)));

    // then
    assertThat(views).extracting(AssistantRoomAttachments.AttachmentView::filename).containsExactly("2.mp4");
  }

  @Test
  void givenAnotherAuthorsPost_whenOwnerAttaches_thenForbiddenFromService() {
    // given
    when(rooms.ownerPost(room, 20L)).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "x"));

    // when / then
    assertThatThrownBy(() -> sut.attach(owner, 1L, 20L, List.of(video("2.mp4", 64))))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    assertThat(attachedNames).isEmpty();
  }

  @Test
  void givenServerFiles_whenCodiPostsThem_thenCodiPostWithAttachments() {
    // given
    byte[] png = java.util.HexFormat.of().parseHex("89504e470d0a1a0a00");
    var files = List.of(new AssistantRoomOwnerFiles.Bytes("코디 사진 1.png", png));

    // when
    var saved = sut.postAsCodi(owner, 1L, REQUEST, null, files);

    // then
    verify(rooms).postAsCodi(owner, 1L, REQUEST, "첨부 파일: 코디 사진 1.png", null);
    assertThat(saved.attachments()).extracting(AssistantRoomAttachments.AttachmentView::contentType).containsExactly("image/png");
  }

  @Test
  void givenVeryManyNames_whenBodyFilled_thenKeptWithinPostLimit() throws Exception {
    // given
    var staged = new ArrayList<AssistantRoomFiles.Staged>();
    String name = "가".repeat(170) + ".csv";
    for (int i = 0; i < 30; i++) staged.add(new AssistantRoomFiles.Staged(null, name, "text/csv", 1, "x"));

    // when
    String body = AssistantRoomOwnerFiles.bodyOr(null, staged);

    // then
    assertThat(body).startsWith("첨부 파일: ").hasSizeLessThanOrEqualTo(AssistantRoomService.BODY_LIMIT);
    assertThat(AssistantRoomOwnerFiles.bodyOr("직접 쓴 글", staged)).isEqualTo("직접 쓴 글");
  }
}
