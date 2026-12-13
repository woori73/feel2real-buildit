package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import org.junit.jupiter.api.Test;

class AssistantInvitesTest {
  static final String BASE = "https://feel2real.co.kr";
  static final String TOKEN_PATH = "/r/AbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-AbCd";

  final AssistantRoomService rooms = mock();
  final AssistantRoomLinks links = mock();
  final AssistantCatalog catalog = new AssistantCatalog(new AssistantCatalog.CatalogFile(
      new AssistantCatalog.Guide("같은 계정으로 바로 시작하기", List.of("앱 안에서 로그인해요.")),
      List.of(
          new AssistantCatalog.Raw("linker", "링크 비서", "자료 찾기", "아쉬운 점", "연결 방식", "com.example.linker", null, "LINK", "AVAILABLE", null,
              "링크비서", List.of("Google")),
          new AssistantCatalog.Raw("connector", "연결 비서", "문서 정리", "아쉬운 점", "연결 방식", "com.example.connector", null, "MCP", "AVAILABLE", null,
              "연결비서", List.of("Google")),
          new AssistantCatalog.Raw("reader", "읽는 비서", "최신 정보", "아쉬운 점", "연결 방식", "com.example.reader", null, "READ", "AVAILABLE", null,
              "읽는비서", List.of("Google")),
          new AssistantCatalog.Raw("soon", "곧 비서", "민원", "아쉬운 점", "연결 방식", null, null, "LINK", "COMING", "2026-12-15", "곧비서", List.of()))));
  final AssistantInvites invites = new AssistantInvites(rooms, links, catalog);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner@example.com", "TUTOR");
  final AssistantRoomService.RoomView room = new AssistantRoomService.RoomView(31L, "내 비서방", "", "OPEN", "t", "t");

  @Test
  void givenLinkAssistant_whenInvited_thenDefaultRoomLinkAndOneLineTextWithoutSecrets() {
    // given
    when(rooms.ensureDefault(owner)).thenReturn(room);
    when(links.issue(owner, 31L, "링크비서")).thenReturn(new AssistantRoomLinks.Issued(5L, "링크비서", TOKEN_PATH, "2027-01-11T14:00+09:00"));

    // when
    var invite = invites.invite(owner, "linker", BASE);

    // then
    assertThat(invite.url()).isEqualTo(BASE + TOKEN_PATH);
    assertThat(invite.androidPackage()).isEqualTo("com.example.linker");
    assertThat(invite.shareText()).startsWith(BASE + TOKEN_PATH).contains("「링크비서」").doesNotContain("\n")
        .doesNotContain("owner@example.com").doesNotContainIgnoringCase("password").doesNotContain("비밀번호:");
    assertThat(invite.shareText().length()).isLessThanOrEqualTo(AssistantInvites.SHARE_LIMIT);
    verify(rooms).ensureDefault(owner);
  }

  @Test
  void givenMcpAssistant_whenInvited_thenNoLinkIssuedAndRoomIdInText() {
    // given
    when(rooms.ensureDefault(owner)).thenReturn(room);

    // when
    var invite = invites.invite(owner, "connector", BASE);

    // then
    assertThat(invite.url()).isNull();
    assertThat(invite.shareText()).contains("roomId 31").contains("assistant_room_read").doesNotContain("/r/");
    verifyNoInteractions(links);
  }

  @Test
  void givenComingOrUnknownAssistant_whenInvited_thenRefusedBeforeRoomIsMade() {
    // given / when / then
    assertThatThrownBy(() -> invites.invite(owner, "soon", BASE)).hasMessageContaining("409");
    assertThatThrownBy(() -> invites.invite(owner, "nobody", BASE)).hasMessageContaining("404");
    verifyNoInteractions(rooms, links);
  }

  @Test
  void givenTextWithSecretOrTooLong_whenCheckingShareText_thenRefused() {
    // given / when / then
    assertThatThrownBy(() -> AssistantInvites.shareText("링크 열어 줘 비밀번호: abc123")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> AssistantInvites.shareText("키 sk-ABCDEFGHIJKLMNOPQRSTUV")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> AssistantInvites.shareText("가".repeat(AssistantInvites.SHARE_LIMIT + 1)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(AssistantInvites.shareText("첫 줄\n둘째 줄")).isEqualTo("첫 줄 둘째 줄");
  }

  @Test
  void givenReadOnlyAssistant_whenInvited_thenLinkTextAsksToAnswerInChatNotPost() {
    // given
    when(rooms.ensureDefault(owner)).thenReturn(room);
    when(links.issue(owner, 31L, "읽는비서")).thenReturn(new AssistantRoomLinks.Issued(6L, "읽는비서", TOKEN_PATH, "2027-01-11T14:00+09:00"));

    // when
    var invite = invites.invite(owner, "reader", BASE);

    // then
    assertThat(invite.join()).isEqualTo(AssistantCatalog.Join.READ);
    assertThat(invite.helper()).isFalse();
    assertThat(invite.shareText()).startsWith(BASE + TOKEN_PATH).contains("이 대화에 답해 줘", "코디로 옮길게")
        .doesNotContain("새 글이 없으면 올리지 마");
    assertThat(invite.shareText().length()).isLessThanOrEqualTo(AssistantInvites.SHARE_LIMIT);
  }

  @Test
  void givenReadOnlyAssistantAnswer_whenRelayed_thenPostedAsRelayInDefaultRoomUnderRoomLabel() {
    // given
    when(rooms.ensureDefault(owner)).thenReturn(room);
    var saved = new AssistantRoomService.PostView(90L, "읽는비서 · 코디 전달", "RELAYED", null, "자료 정리는 제가 할게요.", null, "t");
    when(rooms.postAsRelay(owner, 31L, "relay-1", "읽는비서", "자료 정리는 제가 할게요.", null)).thenReturn(saved);

    // when
    var post = invites.relay(owner, "reader", "relay-1", "자료 정리는 제가 할게요.");

    // then
    assertThat(post.authorKind()).isEqualTo("RELAYED");
    verify(rooms).postAsRelay(owner, 31L, "relay-1", "읽는비서", "자료 정리는 제가 할게요.", null);
  }

  @Test
  void givenWritingAssistantOrEmptyAnswer_whenRelayed_thenRefusedWithoutPosting() {
    // given / when / then
    assertThatThrownBy(() -> invites.relay(owner, "linker", "r", "답")).hasMessageContaining("409");
    assertThatThrownBy(() -> invites.relay(owner, "reader", "r", "  ")).hasMessageContaining("400");
    assertThatThrownBy(() -> invites.relay(owner, "reader", "r", "가".repeat(AssistantInvites.RELAY_LIMIT + 1)))
        .hasMessageContaining("400");
    assertThatThrownBy(() -> invites.relay(owner, "nobody", "r", "답")).hasMessageContaining("404");
    verify(rooms, never()).postAsRelay(any(), anyLong(), anyString(), anyString(), anyString(), any());
  }

  @Test
  void givenIdNameOrRoomLabel_whenResolving_thenSameAssistantAndUnknownIsEmpty() {
    // given / when / then
    assertThat(invites.resolve("linker")).get().extracting(AssistantCatalog.Entry::id).isEqualTo("linker");
    assertThat(invites.resolve(" 링크 비서 ")).get().extracting(AssistantCatalog.Entry::id).isEqualTo("linker");
    assertThat(invites.resolve("링크비서")).get().extracting(AssistantCatalog.Entry::id).isEqualTo("linker");
    assertThat(invites.resolve("없는 비서")).isEmpty();
    assertThat(invites.resolve(null)).isEmpty();
    assertThat(invites.availableIds()).containsExactly("linker", "connector", "reader");
  }

  @Test
  void givenOwnRoomId_whenInvited_thenLinkIsForThatRoomNotDefault() {
    // given
    var other = AssistantRoomServiceTest.withId(AssistantRoom.open(7L, "겨울 특강", "", null, java.time.LocalDateTime.of(2026, 12, 10, 5, 3)), 44L);
    when(rooms.room(owner, 44L)).thenReturn(other);
    when(links.issue(owner, 44L, "링크비서")).thenReturn(new AssistantRoomLinks.Issued(6L, "링크비서", TOKEN_PATH, "2027-01-11T14:00+09:00"));

    // when
    var invite = invites.invite(owner, "linker", 44L, BASE);

    // then
    assertThat(invite.room().roomId()).isEqualTo(44L);
    assertThat(invite.room().title()).isEqualTo("겨울 특강");
    assertThat(invite.url()).isEqualTo(BASE + TOKEN_PATH);
    verify(rooms, never()).ensureDefault(any());
  }
}
