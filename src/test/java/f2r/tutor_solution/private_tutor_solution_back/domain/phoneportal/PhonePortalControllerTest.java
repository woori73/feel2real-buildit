package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.FakePortal;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.MemoryStore;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class PhonePortalControllerTest {
  final MemoryStore store = new MemoryStore();
  final InstantSource clock = InstantSource.fixed(Instant.parse("2026-12-12T00:00:00Z"));
  final PhonePortalConnections connections = new PhonePortalConnections(store, clock, 10, 1);
  final PhonePortalAccess access = new PhonePortalAccess(store, connections, clock, true);
  final PhoneScreenshots screenshots = new PhoneScreenshots(store, clock);
  final AuthenticatedPrincipal me = new AuthenticatedPrincipal(7L, "me", "TUTOR");

  PhonePortalController controller(String publicUrl, String installUrl) {
    return new PhonePortalController(access, screenshots, List.of("https://feel2real.co.kr"), publicUrl, installUrl, 112, "0.8.10");
  }

  static MockHttpServletRequest request(String scheme, String host, int port) {
    var request = new MockHttpServletRequest();
    request.setScheme(scheme);
    request.setServerName(host);
    request.setServerPort(port);
    request.addHeader("Origin", "https://feel2real.co.kr");
    return request;
  }

  @Test
  void givenNoPublicUrl_whenBuildingSocketUrl_thenWssOnCurrentHostWithoutDefaultPort() {
    // given
    var controller = controller("", "");

    // when / then
    assertThat(controller.socketUrl(request("https", "feel2real.co.kr", 443))).isEqualTo("wss://feel2real.co.kr/ws/phone-portal");
    assertThat(controller.socketUrl(request("http", "localhost", 8080))).isEqualTo("ws://localhost:8080/ws/phone-portal");
    assertThat(controller("wss://example.test/ws/phone-portal", "").socketUrl(request("http", "localhost", 8080)))
        .isEqualTo("wss://example.test/ws/phone-portal");
  }

  @Test
  void givenNoInstallSetting_whenOpeningInstall_thenOfficialReleaseElseConfiguredUrl() {
    // given / when / then
    assertThat(controller("", "").installUrl()).isEqualTo(PhonePortalController.OFFICIAL_RELEASE);
    assertThat(controller("", "https://play.google.com/store/apps/details?id=x").installUrl())
        .isEqualTo("https://play.google.com/store/apps/details?id=x");
  }

  @Test
  void givenHelperLatestSetting_whenReadingPhoneStatus_thenLatestVersionCodeAndNameReturned() {
    // given
    var controller = controller("", "");

    // when
    var status = controller.status(me, request("https", "feel2real.co.kr", 443)).getBody();

    // then
    assertThat(status).containsEntry("helperLatest", java.util.Map.of("versionCode", 112L, "versionName", "0.8.10"));
  }

  @Test
  void givenMissingOrMalformedHelperLatest_whenBuilding_thenNoLatestSoNoUpdateCard() {
    // given / when / then
    assertThat(PhonePortalController.helperLatest(0, "0.8.10")).isNull();
    assertThat(PhonePortalController.helperLatest(112, "")).isNull();
    assertThat(PhonePortalController.helperLatest(112, "latest")).isNull();
    assertThat(PhonePortalController.helperLatest(113, " 0.8.11 ")).containsEntry("versionName", "0.8.11").containsEntry("versionCode", 113L);
    assertThat(new PhonePortalController(access, screenshots, List.of(), "", "", 0, "").status(me,
        request("https", "feel2real.co.kr", 443)).getBody()).containsEntry("helperLatest", null);
  }

  @Test
  void givenNoConsent_whenIssuingTokenOverApi_thenBadRequestAndNothingStored() {
    // given
    var controller = controller("", "");

    // when / then
    assertThatThrownBy(() -> controller.issue(me, request("https", "feel2real.co.kr", 443), new PhonePortalController.TokenInput(false)))
        .isInstanceOf(ResponseStatusException.class);
    assertThat(store.devices).isEmpty();
  }

  @Test
  void givenOtherSiteOrigin_whenIssuingToken_thenRefused() {
    // given
    var request = new MockHttpServletRequest();
    request.addHeader("Origin", "https://evil.example");

    // when / then
    assertThatThrownBy(() -> controller("", "").issue(me, request, new PhonePortalController.TokenInput(true)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(store.devices).isEmpty();
  }

  @Test
  void givenConsent_whenIssuingTokenOverApi_thenTokenReturnedOnceAndStatusHidesIt() {
    // given
    var controller = controller("", "");
    var request = request("https", "feel2real.co.kr", 443);

    // when
    var issued = controller.issue(me, request, new PhonePortalController.TokenInput(true)).getBody();
    var status = controller.status(me, request).getBody();

    // then
    assertThat((String) issued.get("token")).startsWith("f2rp_");
    assertThat(status).doesNotContainKey("token").containsEntry("connected", true).containsEntry("online", false);
  }

  @Test
  void givenPhoneTaskNeededBeforeConnecting_whenCheckingOffer_thenShowOnceWithNeededFlag() {
    // given
    access.markNeeded(7);
    var controller = controller("", "");

    // when
    var first = controller.offer(me).getBody();
    var second = controller.offer(me).getBody();

    // then
    assertThat(first).containsEntry("show", true).containsEntry("needed", true);
    assertThat(second).containsEntry("show", true).containsEntry("needed", false);
  }

  @Test
  void givenConnectedUser_whenCheckingOffer_thenCardNotShown() {
    // given
    access.issue(7, true);

    // when
    var offer = controller("", "").offer(me).getBody();

    // then
    assertThat(offer).containsEntry("show", false);
  }

  @Test
  void givenIssuedButPhoneOffline_whenPhoneTaskNeeded_thenOfflineCardOnceWithResumeGoal() {
    // given
    access.issue(7, true);
    access.markNeeded(7, "카톡 열어서 사진 보내 줘");
    var controller = controller("", "");

    // when
    var first = controller.offer(me).getBody();
    var second = controller.offer(me).getBody();

    // then
    assertThat(first).containsEntry("show", true).containsEntry("reason", "offline")
        .containsEntry("resume", "카톡 열어서 사진 보내 줘");
    assertThat(second).containsEntry("show", false).containsEntry("resume", null);
  }

  @Test
  void givenHelperDroppedMomentsAgo_whenCheckingStatusAndOffer_thenReconnectingInsteadOfHardDisconnect() {
    // given: 열쇠를 쓰던 도우미가 1분 전에 끊겼고(배포·다른 앱), 그사이 휴대폰 작업이 필요했다
    access.issue(7, true);
    store.touch(7, clock.instant().minusSeconds(60));
    access.markNeeded(7, "카톡 열어 줘");
    var controller = controller("", "");

    // when
    var status = controller.status(me, request("https", "feel2real.co.kr", 443)).getBody();
    var offer = controller.offer(me).getBody();

    // then
    assertThat(status).containsEntry("online", false).containsEntry("reconnecting", true);
    assertThat(offer).containsEntry("show", true).containsEntry("reconnecting", true)
        .containsEntry("resume", "카톡 열어 줘");
  }

  @Test
  void givenNotConnectedAndConnectOnlyRequest_whenCheckingOffer_thenNewCardWithoutResume() {
    // given
    access.markNeeded(7, "");

    // when
    var offer = controller("", "").offer(me).getBody();

    // then
    assertThat(offer).containsEntry("show", true).containsEntry("reason", "new").containsEntry("resume", null);
  }

  FakePortal onlineHelper(String a11yAnswer) {
    access.issue(7, true);
    var phone = new FakePortal().attach(connections, 7).answer("codi/a11y", params -> a11yAnswer);
    connections.open(7, phone);
    return phone;
  }

  @Test
  void givenOnlineHelperWithAccessibilityOff_whenCheckingStatusAndOffer_thenRedLineAndTurnOnCard() {
    // given: 🟢 연결됨인데 도우미가 접근성 꺼짐이라고 답한다(0.8.12+)
    onlineHelper("{\"state\":\"off\",\"bound\":false,\"enabledInSettings\":false}");
    var controller = controller("", "");

    // when
    var status = controller.status(me, request("https", "feel2real.co.kr", 443)).getBody();
    var offer = controller.offer(me).getBody();

    // then
    assertThat(status).containsEntry("online", true).containsEntry("accessibility", "off");
    assertThat(offer).containsEntry("show", true).containsEntry("reason", "accessibility").containsEntry("accessibility", "off");
  }

  @Test
  void givenOldHelperRefusingBecauseAccessibilityOff_whenCheckingStatus_thenOff() {
    // given: 0.8.11 이하는 codi/a11y를 몰라도, 접근성이 꺼져 있으면 이렇게 거절한다
    onlineHelper("!Accessibility Service not ready. Only version, timezone/get ... are available.");

    // when
    var status = controller("", "").status(me, request("https", "feel2real.co.kr", 443)).getBody();

    // then
    assertThat(status).containsEntry("accessibility", "off");
  }

  @Test
  void givenOldHelperWithAccessibilityOn_whenCheckingStatusAndOffer_thenUnknownAndNoCard() {
    // given: 옛 도우미 + 접근성 켜짐 → 모르는 명령으로 거절(경고하지 않는다)
    onlineHelper("!Unknown method: codi/a11y");
    var controller = controller("", "");

    // when
    var status = controller.status(me, request("https", "feel2real.co.kr", 443)).getBody();
    var offer = controller.offer(me).getBody();

    // then
    assertThat(status).containsEntry("accessibility", "unknown");
    assertThat(offer).containsEntry("show", false);
  }

  @Test
  void givenAccessibilityOn_whenPageChecksTwiceQuickly_thenPhoneAskedOnceThenAgainAfterForget() {
    // given
    var phone = onlineHelper("{\"state\":\"on\",\"bound\":true,\"enabledInSettings\":true}");
    var controller = controller("", "");
    var request = request("https", "feel2real.co.kr", 443);

    // when
    var first = controller.status(me, request).getBody();
    var second = controller.status(me, request).getBody();
    access.forgetAccessibility(7);
    controller.status(me, request);

    // then
    assertThat(first).containsEntry("accessibility", "on");
    assertThat(second).containsEntry("accessibility", "on");
    assertThat(phone.methods()).containsExactly("codi/a11y", "codi/a11y");
  }

  @Test
  void givenHelperNotOnline_whenCheckingStatus_thenAccessibilityUnknownWithoutAskingPhone() {
    // given
    access.issue(7, true);

    // when
    var status = controller("", "").status(me, request("https", "feel2real.co.kr", 443)).getBody();

    // then
    assertThat(status).containsEntry("online", false).containsEntry("accessibility", "unknown");
  }

  @Test
  void givenNonAdmin_whenFlippingGlobalSwitch_thenRefused() {
    // given / when / then
    assertThatThrownBy(() -> controller("", "").setGlobalSwitch(me, request("https", "feel2real.co.kr", 443),
        new PhonePortalController.SwitchInput(false))).isInstanceOf(AccessDeniedException.class);
    assertThat(access.globalEnabled()).isTrue();
  }
}
