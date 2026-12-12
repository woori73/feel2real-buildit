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
  final AssistantRoomApi api = new AssistantRoomApi(rooms, links);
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
}
