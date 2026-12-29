package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

class NewStartChatBroadcasterTest {
  private final NewStartChatBroadcaster broadcaster = new NewStartChatBroadcaster();

  private WebSocketSession enter(String id, long userId) {
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.getId()).thenReturn(id);
    when(session.isOpen()).thenReturn(true);
    when(session.getAttributes()).thenReturn(Map.of(NewStartChatHandshakeInterceptor.CHAT_PRINCIPAL_ATTR,
        new JwtTokenProvider.AuthenticatedPrincipal(userId, "u" + userId, "STUDENT")));
    broadcaster.register(session);
    return session;
  }

  @Test
  void givenOneMemberOnTwoDevices_whenAnnouncing_thenMembersAreCountedOnceWithoutNames() throws Exception {
    // given
    var phone = enter("a", 1);
    enter("b", 1);
    enter("c", 2);

    // when
    broadcaster.announceOnline();

    // then
    var sent = ArgumentCaptor.forClass(WebSocketMessage.class);
    verify(phone).sendMessage(sent.capture());
    assertThat((String) sent.getValue().getPayload()).contains("\"type\":\"online\"", "\"count\":2").doesNotContain("u1", "u2");
  }

  @Test
  void givenPhoneThatStoppedAnswering_whenCheckedTwice_thenOnlyTheAnsweringMemberStays() throws Exception {
    // given
    var here = enter("a", 1);
    var gone = enter("b", 2);

    // when
    broadcaster.checkAlive();
    broadcaster.alive(here);
    broadcaster.checkAlive();

    // then
    verify(here, atLeastOnce()).sendMessage(isA(PingMessage.class));
    verify(gone).close();
    assertThat(broadcaster.onlineCount()).isEqualTo(1);
  }

  @Test
  void givenServerMoving_whenToldToMoveAway_thenEverySessionIsClosed() throws Exception {
    // given
    var phone = enter("a", 1);
    var pc = enter("b", 2);

    // when
    broadcaster.moveAway();

    // then
    verify(phone).close();
    verify(pc).close();
    assertThat(broadcaster.sessionCount()).isZero();
  }
}
