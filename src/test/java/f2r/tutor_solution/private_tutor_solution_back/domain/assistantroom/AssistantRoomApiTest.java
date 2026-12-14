package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class AssistantRoomApiTest {
  static final String ORIGIN = "https://feel2real.co.kr";
  final AssistantRoomService rooms = mock();
  final AssistantRoomLinks links = mock();
  final AssistantRoomAttachments attachments = mock();
  final AssistantRoomOwnerFiles ownerFiles = mock();
  final AssistantRoomVideoSplit videoSplit = mock();
  final AssistantRoomApi api = new AssistantRoomApi(rooms, links, attachments, ownerFiles, videoSplit);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");

  AssistantRoomApiTest() {
    ReflectionTestUtils.setField(api, "origins", List.of(ORIGIN));
  }

  MockHttpServletRequest from(String origin) {
    var request = new MockHttpServletRequest();
    if (origin != null) request.addHeader("Origin", origin);
    return request;
  }

  @Test
  void givenOwner_whenListing_thenAllRoomsAndNoStore() {
    // given
    var response = new MockHttpServletResponse();
    var room = new AssistantRoomService.RoomView(1L, "겨울 특강", "", "CLOSED", "t", "t");
    when(rooms.list(owner, false)).thenReturn(List.of(room));

    // when
    var listed = api.list(owner, response);

    // then
    assertThat(listed).containsExactly(room);
    assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
  }

  @Test
  void givenForeignOrMissingOrigin_whenWriting_thenForbiddenBeforeService() {
    // given
    var body = new AssistantRoomApi.Post("11111111-2222-4333-8444-555555555555", "의견", null);

    // when / then
    assertThatThrownBy(() -> api.post(owner, 1L, body, from("https://other.example"), new MockHttpServletResponse()))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    assertThatThrownBy(() -> api.delete(owner, 1L, from(null), new MockHttpServletResponse()))
        .isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(rooms);
  }

  @Test
  void givenSameOrigin_whenOwnerPosts_thenSavedAsOwner() {
    // given
    var body = new AssistantRoomApi.Post("11111111-2222-4333-8444-555555555555", "Claude가 문제를 맡아 주세요.", 3L);

    // when
    api.post(owner, 1L, body, from(ORIGIN), new MockHttpServletResponse());

    // then
    verify(rooms).postAsOwner(owner, 1L, body.requestId(), body.body(), 3L);
  }

  @Test
  void givenSameOrigin_whenClosingDeletingAndRemovingPost_thenServiceCalledForCaller() {
    // given
    var request = from(ORIGIN);

    // when
    api.close(owner, 1L, request, new MockHttpServletResponse());
    api.deletePost(owner, 1L, 4L, request, new MockHttpServletResponse());
    api.delete(owner, 1L, request, new MockHttpServletResponse());

    // then
    verify(rooms).close(owner, 1L);
    verify(rooms).deletePost(owner, 1L, 4L);
    verify(rooms).deleteRoom(owner, 1L);
  }

  @Test
  void givenSameOrigin_whenCreatingAndReading_thenDelegates() {
    // given
    var create = new AssistantRoomApi.Create("학부모 설명회", "자료", "11111111-2222-4333-8444-555555555555");

    // when
    api.create(owner, create, from(ORIGIN), new MockHttpServletResponse());
    api.read(owner, 1L, 9L, null, false, new MockHttpServletResponse());

    // then
    verify(rooms).create(owner, "학부모 설명회", "자료", create.requestId());
    verify(rooms).read(owner, 1L, 9L);
  }

  @Test
  void givenNewestFlag_whenReading_thenNewestFirstReadIsUsed() {
    // given
    var res = new MockHttpServletResponse();

    // when
    api.read(owner, 1L, null, 40L, true, res);

    // then
    verify(rooms).readNewest(owner, 1L, 40L);
    assertThat(res.getHeader("Cache-Control")).isEqualTo("no-store");
  }

  @Test
  void givenSameOrigin_whenOpening내비서방_thenDefaultRoomEnsuredForCaller() {
    // given
    var room = new AssistantRoomService.RoomView(3L, "내 비서방", "", "OPEN", "t", "t");
    when(rooms.ensureDefault(owner)).thenReturn(room);

    // when
    var opened = api.ensureDefault(owner, from(ORIGIN), new MockHttpServletResponse());

    // then
    assertThat(opened).isEqualTo(room);
    assertThatThrownBy(() -> api.ensureDefault(owner, from(null), new MockHttpServletResponse()))
        .isInstanceOf(ResponseStatusException.class);
  }

  AssistantRoomAttachments.Stored stored(String name, String type, byte[] bytes) throws Exception {
    var file = new AssistantRoomAttachments.Stored(301L, 1L, 20L, name, type, bytes.length, "users/7/k");
    when(attachments.stored(owner, 1L, 301L)).thenReturn(file);
    when(attachments.openRange(eq(file), anyLong(), anyLong())).thenAnswer(call -> {
      int start = (int) (long) call.getArgument(1), end = (int) (long) call.getArgument(2);
      return new java.io.ByteArrayInputStream(java.util.Arrays.copyOfRange(bytes, start, bytes.length));
    });
    return file;
  }

  @Test
  void givenOwnersAttachment_whenDownloading_thenForcedDownloadWithNosniffAndNoStore() throws Exception {
    // given
    stored("12월 카드.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[] {1, 2});
    var response = new MockHttpServletResponse();

    // when
    api.download(owner, 1L, 301L, false, null, response);

    // then
    assertThat(response.getStatus()).isEqualTo(200);
    assertThat(response.getContentAsByteArray()).containsExactly(1, 2);
    assertThat(response.getContentType()).isEqualTo("application/octet-stream");
    assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(response.getHeader("Content-Disposition")).startsWith("attachment;");
    assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    assertThat(response.getContentLengthLong()).isEqualTo(2);
  }

  @Test
  void givenVideoAndRange_whenDownloading_thenPartialInlineVideoStreamedFromStorage() throws Exception {
    // given
    byte[] video = new byte[100];
    for (int i = 0; i < video.length; i++) video[i] = (byte) i;
    stored("수업.mp4", "video/mp4", video);
    var response = new MockHttpServletResponse();

    // when
    api.download(owner, 1L, 301L, false, "bytes=10-19", response);

    // then
    assertThat(response.getStatus()).isEqualTo(206);
    assertThat(response.getContentType()).isEqualTo("video/mp4");
    assertThat(response.getHeader("Content-Range")).isEqualTo("bytes 10-19/100");
    assertThat(response.getHeader("Accept-Ranges")).isEqualTo("bytes");
    assertThat(response.getHeader("Content-Disposition")).startsWith("inline;");
    assertThat(response.getContentAsByteArray()).hasSize(10).startsWith(10, 11);
    verify(attachments).openRange(any(), eq(10L), eq(19L));
    verify(attachments, never()).download(any(), anyLong(), anyLong());
  }

  @Test
  void givenVideoWithDownloadFlag_whenDownloading_thenAttachmentOctetStream() throws Exception {
    // given
    stored("수업.mp4", "video/mp4", new byte[] {1, 2, 3});
    var response = new MockHttpServletResponse();

    // when
    api.download(owner, 1L, 301L, true, null, response);

    // then
    assertThat(response.getContentType()).isEqualTo("application/octet-stream");
    assertThat(response.getHeader("Content-Disposition")).startsWith("attachment;");
  }

  @Test
  void givenUnsatisfiableRange_whenDownloading_then416WithSize() throws Exception {
    // given
    stored("수업.mp4", "video/mp4", new byte[] {1, 2, 3});
    var response = new MockHttpServletResponse();

    // when
    api.download(owner, 1L, 301L, false, "bytes=50-60", response);

    // then
    assertThat(response.getStatus()).isEqualTo(416);
    assertThat(response.getHeader("Content-Range")).isEqualTo("bytes */3");
    verify(attachments, never()).openRange(any(), anyLong(), anyLong());
  }

  @Test
  void givenRangeHeaders_whenWindowComputed_thenSingleRangesOnly() {
    // given / when / then
    assertThat(AssistantRoomApi.window(null, 100)).containsExactly(0, 99);
    assertThat(AssistantRoomApi.window("bytes=90-", 100)).containsExactly(90, 99);
    assertThat(AssistantRoomApi.window("bytes=-10", 100)).containsExactly(90, 99);
    assertThat(AssistantRoomApi.window("bytes=0-1000", 100)).containsExactly(0, 99);
    assertThat(AssistantRoomApi.window("bytes=0-1,5-6", 100)).isNull();
    assertThat(AssistantRoomApi.window("nonsense", 100)).isNull();
  }

  @Test
  void givenSameOrigin_whenOwnerPostsWithFiles_thenOwnerFilesServiceCalledForCaller() {
    // given
    var file = new org.springframework.mock.web.MockMultipartFile("files", "녹화.mp4", "video/mp4", new byte[] {1});

    // when
    api.postWithFiles(owner, 1L, "11111111-2222-4333-8444-555555555555", "영상 봐 주세요", null, List.of(file),
        from(ORIGIN), new MockHttpServletResponse());
    api.attachToPost(owner, 1L, 9L, List.of(file), from(ORIGIN), new MockHttpServletResponse());

    // then
    verify(ownerFiles).post(owner, 1L, "11111111-2222-4333-8444-555555555555", "영상 봐 주세요", null, List.of(file));
    verify(ownerFiles).attach(owner, 1L, 9L, List.of(file));
  }

  @Test
  void givenForeignOrigin_whenPostingFilesOrSplitting_thenForbiddenBeforeService() {
    // given
    var foreign = from("https://other.example");

    // when / then
    assertThatThrownBy(() -> api.postWithFiles(owner, 1L, null, "x", null, List.of(), foreign, new MockHttpServletResponse()))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> api.split(owner, 1L, 5L, null, foreign, new MockHttpServletResponse()))
        .isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(ownerFiles, videoSplit);
  }

  @Test
  void givenSameOrigin_whenSplitting_thenTargetSizePassedAndDefaultWhenNoBody() {
    // given
    var request = from(ORIGIN);

    // when
    api.split(owner, 1L, 5L, new AssistantRoomApi.SplitRequest(20), request, new MockHttpServletResponse());
    api.split(owner, 1L, 5L, null, request, new MockHttpServletResponse());

    // then
    verify(videoSplit).split(owner, 1L, 5L, 20);
    verify(videoSplit).split(owner, 1L, 5L, null);
  }

  @Test
  void givenAnotherAccountsRoom_whenDownloading_thenServiceNotFoundPropagates() throws Exception {
    // given
    var stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR");
    when(attachments.stored(stranger, 1L, 301L))
        .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "비서방을 찾을 수 없습니다."));

    // when / then
    assertThatThrownBy(() -> api.download(stranger, 1L, 301L, false, null, new MockHttpServletResponse()))
        .isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("404");
  }
}
