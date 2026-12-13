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
}
