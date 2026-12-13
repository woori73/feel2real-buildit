package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
  final AssistantRoomApi api = new AssistantRoomApi(rooms, links, attachments);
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
    api.read(owner, 1L, 9L, new MockHttpServletResponse());

    // then
    verify(rooms).create(owner, "학부모 설명회", "자료", create.requestId());
    verify(rooms).read(owner, 1L, 9L);
  }

  @Test
  void givenRoom_whenReadingRecentPostsWithCursor_thenDelegatesNewestFirstPagingWithoutCache() {
    // given
    var response = new MockHttpServletResponse();

    // when
    api.recent(owner, 1L, 502L, 30, response);

    // then
    verify(rooms).recent(owner, 1L, 502L, 30);
    org.assertj.core.api.Assertions.assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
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

  @Test
  void givenOwnersAttachment_whenDownloading_thenForcedDownloadWithNosniffAndNoStore() throws Exception {
    // given
    when(attachments.download(owner, 1L, 301L)).thenReturn(new AssistantRoomAttachments.Download(
        "12월 카드.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[] {1, 2}, "a", 20L, "피클"));

    // when
    var response = api.download(owner, 1L, 301L);

    // then
    assertThat(response.getBody()).containsExactly(1, 2);
    assertThat(response.getHeaders().getContentType().toString()).isEqualTo("application/octet-stream");
    assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    assertThat(response.getHeaders().getFirst("Content-Disposition")).startsWith("attachment;");
    assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
  }

  @Test
  void givenAnotherAccountsRoom_whenDownloading_thenServiceNotFoundPropagates() throws Exception {
    // given
    var stranger = new AuthenticatedPrincipal(8L, "other", "TUTOR");
    when(attachments.download(stranger, 1L, 301L))
        .thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "비서방을 찾을 수 없습니다."));

    // when / then
    assertThatThrownBy(() -> api.download(stranger, 1L, 301L)).isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("404");
  }
}
