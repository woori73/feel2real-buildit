package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.FakePortal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.MemoryStore;
import java.time.Instant;
import java.time.InstantSource;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class PhonePortalAccessTest {
  final MemoryStore store = new MemoryStore();
  final InstantSource clock = InstantSource.fixed(Instant.parse("2026-12-12T00:00:00Z"));
  final PhonePortalConnections connections = new PhonePortalConnections(store, clock, 10, 1);
  final PhonePortalAccess access = new PhonePortalAccess(store, connections, clock, true);

  @Test
  void givenNoConsent_whenIssuing_thenRefusesAndStoresNothing() {
    // given / when / then
    assertThatThrownBy(() -> access.issue(7, false)).isInstanceOf(IllegalArgumentException.class);
    assertThat(store.devices).isEmpty();
  }

  @Test
  void givenConsent_whenIssuing_thenTokenShownOnceAndOnlyHashStored() {
    // given / when
    var issued = access.issue(7, true);

    // then
    assertThat(issued.token()).startsWith("f2rp_");
    assertThat(store.devices.get(7L).tokenHash()).isEqualTo(PhonePortalAccess.sha256(issued.token()))
        .isNotEqualTo(issued.token());
    assertThat(issued.toString()).doesNotContain(issued.token());
    assertThat(access.authenticate("Bearer " + issued.token())).contains(7L);
  }

  @Test
  void givenBadToken_whenAuthenticating_thenRejected() {
    // given
    access.issue(7, true);

    // when / then
    assertThat(access.authenticate("Bearer f2rp_wrong")).isEmpty();
    assertThat(access.authenticate("f2rp_without_bearer")).isEmpty();
    assertThat(access.authenticate(null)).isEmpty();
  }

  @Test
  void givenRevokedToken_whenAuthenticating_thenRejectedAndLiveConnectionClosed() {
    // given
    var issued = access.issue(7, true);
    var phone = new FakePortal().attach(connections, 7);
    connections.open(7, phone);

    // when
    access.revoke(7);

    // then
    assertThat(access.authenticate("Bearer " + issued.token())).isEmpty();
    assertThat(phone.closed).isTrue();
    assertThat(connections.online(7)).isFalse();
  }

  @Test
  void givenKeyInUseAndHelperDroppedMomentsAgo_whenAskingReconnecting_thenTrueOnlyWithinRecentWindow() {
    // given: 열쇠를 쓰던 도우미가 1분 전에 끊겼다
    access.issue(7, true);
    store.touch(7, clock.instant().minusSeconds(60));

    // when
    var status = access.status(7);

    // then
    assertThat(status.online()).isFalse();
    assertThat(access.reconnecting(status)).isTrue();
  }

  @Test
  void givenHelperNeverSeenOrLongGoneOrOnline_whenAskingReconnecting_thenFalse() {
    // given
    access.issue(7, true);
    var neverSeen = access.status(7);
    store.touch(7, clock.instant().minus(PhoneTaskLoop.RECENT).minusSeconds(1));
    var longGone = access.status(7);
    connections.open(7, new FakePortal().attach(connections, 7));
    var online = access.status(7);

    // when / then
    assertThat(access.reconnecting(neverSeen)).isFalse();
    assertThat(access.reconnecting(longGone)).isFalse();
    assertThat(access.reconnecting(online)).isFalse();
  }

  @Test
  void givenReissuedToken_whenOldTokenUsed_thenRejected() {
    // given
    var first = access.issue(7, true);

    // when
    var second = access.issue(7, true);

    // then
    assertThat(access.authenticate("Bearer " + first.token())).isEmpty();
    assertThat(access.authenticate("Bearer " + second.token())).contains(7L);
  }

  @Test
  void givenUserKillSwitchOff_whenAuthenticating_thenRejectedAndDisconnected() {
    // given
    var issued = access.issue(7, true);
    var phone = new FakePortal().attach(connections, 7);
    connections.open(7, phone);

    // when
    access.setEnabled(7, false);

    // then
    assertThat(access.authenticate("Bearer " + issued.token())).isEmpty();
    assertThat(phone.closed).isTrue();
    assertThat(access.usable(7)).isFalse();
  }

  @Test
  void givenAdminGlobalSwitchOff_whenAuthenticatingOrIssuing_thenEveryoneRefused() {
    // given
    var issued = access.issue(7, true);
    var phone = new FakePortal().attach(connections, 7);
    connections.open(7, phone);

    // when
    access.setGlobal(1, false);

    // then
    assertThat(access.authenticate("Bearer " + issued.token())).isEmpty();
    assertThat(phone.closed).isTrue();
    assertThatThrownBy(() -> access.issue(8, true)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void givenServerConfigOff_whenAuthenticating_thenRejected() {
    // given
    var issued = access.issue(7, true);
    var off = new PhonePortalAccess(store, connections, clock, false);

    // when / then
    assertThat(off.authenticate("Bearer " + issued.token())).isEmpty();
    assertThat(off.globalEnabled()).isFalse();
  }

  @Test
  void givenBadToken_whenPortalDialsIn_thenHandshakeAnswers401() {
    // given
    access.issue(7, true);
    var handshake = new PhonePortalSocket.Handshake(access, connections);
    var http = new MockHttpServletRequest("GET", PhonePortalSocket.PATH);
    http.addHeader(HttpHeaders.AUTHORIZATION, "Bearer f2rp_wrong");
    var response = new MockHttpServletResponse();
    var attributes = new HashMap<String, Object>();

    // when
    boolean accepted = handshake.beforeHandshake(new ServletServerHttpRequest(http), new ServletServerHttpResponse(response),
        null, attributes);

    // then
    assertThat(accepted).isFalse();
    assertThat(response.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
    assertThat(attributes).isEmpty();
  }

  @Test
  void givenGoodToken_whenPortalDialsIn_thenHandshakeBindsOnlyThatUser() {
    // given
    var issued = access.issue(7, true);
    access.issue(8, true);
    var handshake = new PhonePortalSocket.Handshake(access, connections);
    var http = new MockHttpServletRequest("GET", PhonePortalSocket.PATH);
    http.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + issued.token());
    http.addHeader("X-Device-ID", "device-of-someone-else");
    var attributes = new HashMap<String, Object>();

    // when
    boolean accepted = handshake.beforeHandshake(new ServletServerHttpRequest(http),
        new ServletServerHttpResponse(new MockHttpServletResponse()), null, attributes);

    // then: 사용자는 열쇠로만 정해진다(머리글의 기기 id는 믿지 않음)
    assertThat(accepted).isTrue();
    assertThat(attributes).containsEntry(PhonePortalSocket.USER, 7L);
  }

  @Test
  void givenHelperAnswersOrRefusals_whenReadingAccessibility_thenOnOffNotRunningOrUnknown() throws Exception {
    // given
    var json = PortalProtocol.JSON;

    // when / then: 0.8.12+ 답
    assertThat(PhonePortalAccess.accessibilityFrom(json.readTree("{\"state\":\"on\"}"), null)).isEqualTo("on");
    assertThat(PhonePortalAccess.accessibilityFrom(json.readTree("{\"state\":\"not_running\"}"), null)).isEqualTo("not_running");
    assertThat(PhonePortalAccess.accessibilityFrom(json.readTree("{\"bound\":false}"), null)).isEqualTo("off");
    // when / then: 옛 도우미의 거절
    assertThat(PhonePortalAccess.accessibilityFrom(null, "Accessibility Service not ready. Only version ...")).isEqualTo("off");
    assertThat(PhonePortalAccess.accessibilityFrom(null, "Unknown method: codi/a11y")).isEqualTo("unknown");
    assertThat(PhonePortalAccess.accessibilityFrom(null, "phone_no_answer")).isEqualTo("unknown");
    // when / then: 막는 상태
    assertThat(PhonePortalAccess.accessibilityBlocked("off")).isTrue();
    assertThat(PhonePortalAccess.accessibilityBlocked("not_running")).isTrue();
    assertThat(PhonePortalAccess.accessibilityBlocked("on")).isFalse();
    assertThat(PhonePortalAccess.accessibilityBlocked("unknown")).isFalse();
  }

  @Test
  void givenIssuedKey_whenRevokingActive_thenTrueAndKeyNoLongerWorks() {
    // given
    var issued = access.issue(7, true);

    // when
    boolean had = access.revokeActive(7);

    // then
    assertThat(had).isTrue();
    assertThat(access.authenticate("Bearer " + issued.token())).isEmpty();
  }

  @Test
  void givenNoKey_whenRevokingActive_thenFalse() {
    // given / when / then
    assertThat(access.revokeActive(8)).isFalse();
  }
}
