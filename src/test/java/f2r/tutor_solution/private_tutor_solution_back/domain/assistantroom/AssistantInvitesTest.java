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
          new AssistantCatalog.Raw("linker", "링크 비서", "자료 찾기", "com.example.linker", null, "LINK", "AVAILABLE", null,
              "링크비서", List.of("Google")),
          new AssistantCatalog.Raw("connector", "연결 비서", "문서 정리", "com.example.connector", null, "MCP", "AVAILABLE", null,
              "연결비서", List.of("Google")),
          new AssistantCatalog.Raw("soon", "곧 비서", "민원", null, null, "LINK", "COMING", "2026-12-15", "곧비서", List.of()))));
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
}
