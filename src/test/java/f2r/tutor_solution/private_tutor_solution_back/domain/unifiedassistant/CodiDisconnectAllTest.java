package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomLinks;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalAccess;
import org.junit.jupiter.api.Test;

/** 「모든 연결 끊기」: 바깥 AI 연결·비서방 링크·내 폰 열쇠를 이 원장 것만 끊고 개수를 모은다. */
class CodiDisconnectAllTest {
  final McpOAuth oauth = mock(McpOAuth.class);
  final AssistantRoomLinks links = mock(AssistantRoomLinks.class);
  final PhonePortalAccess phone = mock(PhonePortalAccess.class);
  final CodiDisconnectAll service = new CodiDisconnectAll(oauth, links, phone);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "TUTOR");

  @Test
  void givenConnectionsLinksAndPhoneKey_whenRunning_thenAllCutForOwnerWithCounts() {
    // given
    when(oauth.disconnectAll(owner)).thenReturn(2);
    when(links.revokeAll(owner)).thenReturn(4);
    when(phone.revokeActive(7L)).thenReturn(true);

    // when
    var result = service.run(owner);

    // then
    assertThat(result).isEqualTo(new CodiDisconnectAll.Result(2, 4, 1));
    verify(oauth).disconnectAll(owner);
    verify(links).revokeAll(owner);
    verify(phone).revokeActive(7L);
  }

  @Test
  void givenNothingConnected_whenRunning_thenZeroCountsButPhoneStillClosed() {
    // given
    when(phone.revokeActive(7L)).thenReturn(false);

    // when
    var result = service.run(owner);

    // then
    assertThat(result).isEqualTo(new CodiDisconnectAll.Result(0, 0, 0));
    verify(phone).revokeActive(7L);
  }
}
