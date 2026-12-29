package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.FakePortal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.MemoryStore;
import java.time.Instant;
import java.time.InstantSource;
import org.junit.jupiter.api.Test;

class PhonePortalConnectionsTest {
  final MemoryStore store = new MemoryStore();
  final InstantSource clock = InstantSource.fixed(Instant.parse("2026-12-12T00:00:00Z"));

  @Test
  void givenSecondConnectionFromSameUser_whenOpening_thenOldOneIsClosedAndOnlyOneRemains() {
    // given
    var connections = new PhonePortalConnections(store, clock, 10, 1);
    var first = new FakePortal().attach(connections, 7);
    var second = new FakePortal().attach(connections, 7);
    connections.open(7, first);

    // when
    connections.open(7, second);

    // then
    assertThat(first.closed).isTrue();
    assertThat(first.closeCode).isEqualTo(PhonePortalConnections.CLOSE_REPLACED);
    assertThat(second.closed).isFalse();
    assertThat(connections.size()).isEqualTo(1);
    connections.call(7, PortalProtocol.back());
    assertThat(first.sent).isEmpty();
    assertThat(second.methods()).containsExactly("global");
  }

  @Test
  void givenGlobalCapReached_whenAnotherUserConnects_thenRefusedButSameUserReconnectAllowed() {
    // given
    var connections = new PhonePortalConnections(store, clock, 1, 1);
    connections.open(7, new FakePortal().attach(connections, 7));

    // when / then
    assertThat(connections.hasRoom(8)).isFalse();
    assertThat(connections.open(8, new FakePortal().attach(connections, 8))).isFalse();
    assertThat(connections.open(7, new FakePortal().attach(connections, 7))).isTrue();
  }

  @Test
  void givenOnlyAnotherUsersPhone_whenCalling_thenOffline() {
    // given
    var connections = new PhonePortalConnections(store, clock, 10, 1);
    var phone = new FakePortal().attach(connections, 7);
    connections.open(7, phone);

    // when / then: 8번 사용자는 7번 휴대폰에 닿지 못한다
    assertThatThrownBy(() -> connections.call(8, PortalProtocol.back())).isInstanceOf(PhonePortalConnections.Offline.class);
    assertThat(phone.sent).isEmpty();
  }

  @Test
  void givenReplyFromAnotherUsersLink_whenWaiting_thenItCannotCompleteTheCall() {
    // given: 7번 휴대폰은 답하지 않고, 8번 휴대폰 연결이 7번의 id로 답을 흉내 낸다
    var connections = new PhonePortalConnections(store, clock, 10, 1);
    var silent = new FakePortal().attach(connections, 7).answer("global", params -> null);
    var other = new FakePortal().attach(connections, 8);
    connections.open(7, silent);
    connections.open(8, other);
    new Thread(() -> {
      try {
        Thread.sleep(100);
      } catch (InterruptedException ignored) {
        return;
      }
      String id = silent.sent.getFirst().path("id").asText();
      connections.message(8, other, "{\"id\":\"" + id + "\",\"status\":\"success\",\"result\":\"forged\"}");
    }).start();

    // when / then: 1초 뒤 답 없음으로 끝난다(위조 답은 무시)
    assertThatThrownBy(() -> connections.call(7, PortalProtocol.back()))
        .isInstanceOf(PhonePortalConnections.Refused.class).hasMessage("phone_no_answer");
  }

  @Test
  void givenPortalError_whenCalling_thenRefusedWithPortalMessage() {
    // given
    var connections = new PhonePortalConnections(store, clock, 10, 1);
    var phone = new FakePortal().attach(connections, 7).answer("screenshot", params -> "!Secure window cannot be captured");
    connections.open(7, phone);

    // when / then
    assertThatThrownBy(() -> connections.call(7, PortalProtocol.screenshot()))
        .isInstanceOf(PhonePortalConnections.Refused.class).hasMessageContaining("Secure window");
  }

  @Test
  void givenClosedConnection_whenClosingOldLinkLate_thenNewLinkStays() {
    // given
    var connections = new PhonePortalConnections(store, clock, 10, 1);
    var first = new FakePortal().attach(connections, 7);
    var second = new FakePortal().attach(connections, 7);
    connections.open(7, first);
    connections.open(7, second);

    // when: 예전 연결의 닫힘 알림이 늦게 온다
    connections.closed(7, first);

    // then
    assertThat(connections.online(7)).isTrue();
  }

  @Test
  void givenHelperReplacesItsConnectionMidCall_whenCallIsARead_thenSentAgainOnNewLinkButTapIsNot() {
    // given: 보내는 사이 도우미가 새 연결로 다시 붙는다(예전 연결의 기다리던 명령은 끊김)
    var connections = new PhonePortalConnections(store, clock, 10, 1);
    var fresh = new FakePortal().attach(connections, 7).answer("state", params -> "{\"ok\":1}");
    var old = new FakePortal().attach(connections, 7)
        .answer("state", params -> { connections.open(7, fresh); return null; });
    connections.open(7, old);

    // when
    var read = connections.call(7, PortalProtocol.state());

    // then
    assertThat(read.path("ok").asInt()).isEqualTo(1);
    assertThat(fresh.methods()).containsExactly("state");

    // given: 누르기 도중 다시 붙음
    var newer = new FakePortal().attach(connections, 7);
    fresh.answer("tap", params -> { connections.open(7, newer); return null; });

    // when / then: 누르기는 다시 보내지 않고 끊김으로 알린다(이미 눌렸을 수 있다)
    assertThatThrownBy(() -> connections.call(7, PortalProtocol.tap(1, 2))).isInstanceOf(PhonePortalConnections.Offline.class);
    assertThat(newer.methods()).isEmpty();
  }

  @Test
  void givenNoticeFromOwnLink_whenMessage_thenPublishedForThatUserOnly() {
    // given
    var connections = new PhonePortalConnections(store, clock, 10, 1);
    var published = new java.util.ArrayList<Object>();
    connections.setEvents(published::add);
    var portal = new FakePortal().attach(connections, 7);
    connections.open(7, portal);
    String text = "{\"event\":\"notice\",\"app\":\"뮤즈\",\"title\":\"t\",\"text\":\"x\",\"key\":\"k\"}";
    // when
    connections.message(7, portal, text);
    connections.message(8, portal, text);
    // then
    assertThat(published).containsExactly(new PhoneNotice(7, new PortalProtocol.Notice("뮤즈", "t", "x", "k")));
  }

  @Test
  void givenServerMoving_whenToldToMoveAway_thenPhonesAreClosedAsOnRestartNotAsRevoked() {
    // given
    var connections = new PhonePortalConnections(store, clock, 10, 1);
    var phone = new FakePortal().attach(connections, 7);
    connections.open(7, phone);

    // when
    connections.moveAway();

    // then: 열쇠를 끊은 닫힘(4001)이 아니어야 휴대폰이 스스로 다시 붙는다
    assertThat(phone.closed).isTrue();
    assertThat(phone.closeCode).isEqualTo(1001);
  }
}
