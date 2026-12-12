package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PhoneSafetyTest {
  static PhoneScreen.Node button(String label) {
    return new PhoneScreen.Node(1, "Button", label, "", "", 0, 0, 10, 10, true, false, false, false);
  }

  @Test
  void givenPaidAppPriceButtons_whenChecking_thenNeedsPerson() {
    // given / when / then: 유료 앱 가격 단추는 누르기 전에 멈춘다
    assertThat(PhoneSafety.finalAction(button("₩3,300"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("$ 4.99"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("1,100원"))).isTrue();
  }

  @Test
  void givenAccountPicker_whenChecking_thenNeedsPerson() {
    // given / when / then
    assertThat(PhoneSafety.finalAction(button("계정 선택"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("Choose an account"))).isTrue();
  }

  @Test
  void givenFreeInstallButton_whenChecking_thenHelperMayTap() {
    // given / when / then: 무료 「설치」·「열기」와 원장 같은 낱말은 막지 않는다
    assertThat(PhoneSafety.finalAction(button("설치"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("Install"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("열기"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("원장님 메모"))).isFalse();
  }

  static PhoneScreen play(String... nodes) {
    return PhoneScreen.parse(PortalProtocol.JSON.readTree(PhonePortalFakes.stateIn("com.android.vending", "Play 스토어", nodes)));
  }

  @Test
  void givenPlayDetailsPage_whenPickingInstall_thenTheButtonUnderTheAppTitle() {
    // given
    var screen = play(PhonePortalFakes.text("Perplexity - Ask Anything", 200), PhonePortalFakes.text("Perplexity AI", 260),
        PhonePortalFakes.button("설치", 400));

    // when
    var button = PhoneSafety.installButton(screen, "Perplexity");

    // then
    assertThat(button).isNotNull();
    assertThat(button.top()).isEqualTo(400);
  }

  @Test
  void givenSearchPageWithSponsoredRowOnTop_whenPickingInstall_thenSkipsAdAndTapsAppsOwnInstall() {
    // given: 폴드6에서 본 화면 — 위에 광고 앱, 아래 퍼플렉시티
    var screen = play(PhonePortalFakes.text("광고", 150), PhonePortalFakes.text("AI 챗봇 - Ask Perplexity 대신", 200),
        PhonePortalFakes.button("설치", 260), PhonePortalFakes.text("Perplexity - Ask Anything", 500),
        PhonePortalFakes.button("설치", 560));

    // when
    var button = PhoneSafety.installButton(screen, "Perplexity");

    // then: 광고 줄 제목에 앱 이름이 들어 있어도 광고 줄의 설치는 고르지 않는다
    assertThat(button.top()).isEqualTo(560);
    assertThat(PhoneSafety.sponsoredInstall(screen, screen.node(3))).isTrue();
    assertThat(PhoneSafety.sponsoredInstall(screen, screen.node(5))).isFalse();
  }

  @Test
  void givenOnlyAdOrOtherApp_whenPickingInstall_thenNothing() {
    // given
    var adOnly = play(PhonePortalFakes.text("Sponsored · Perplexity helper", 150), PhonePortalFakes.button("Install", 260));
    var other = play(PhonePortalFakes.text("Other Chat", 150), PhonePortalFakes.button("설치", 260));

    // when / then
    assertThat(PhoneSafety.installButton(adOnly, "Perplexity")).isNull();
    assertThat(PhoneSafety.installButton(other, "Perplexity")).isNull();
    assertThat(PhoneSafety.installButton(other, " ")).isNull();
  }

  @Test
  void givenOnboardingButtons_whenCheckingDismiss_thenOnlyCloseLaterSkip() {
    // given / when / then: 닫기·나중에·건너뛰기·X만, 구독·체험·기본 비서 설정은 아니다
    for (String ok : new String[] {"X", "닫기", "나중에", "건너뛰기", "Not now", "No thanks", "취소"})
      assertThat(PhoneSafety.dismissButton(button(ok))).as(ok).isTrue();
    for (String no : new String[] {"구독하기", "무료 체험 시작", "Pro 업그레이드", "기본 디지털 어시스턴트 앱으로 설정", "활성화", "₩29,000 계속",
        "계속", "Perplexity를 기본으로 설정 닫기"})
      assertThat(PhoneSafety.dismissButton(button(no))).as(no).isFalse();
    var iconClose = new PhoneScreen.Node(1, "ImageButton", "", "", "ai.perplexity.app.android:id/close_button", 0, 0, 10, 10, true,
        false, false, false);
    assertThat(PhoneSafety.dismissButton(iconClose)).isTrue();
  }

  @Test
  void givenChatButtons_whenCheckingSend_thenSendOnlyNotSubscribe() {
    // given / when / then
    assertThat(PhoneSafety.sendButton(button("보내기"))).isTrue();
    assertThat(PhoneSafety.sendButton(new PhoneScreen.Node(1, "ImageButton", "", "", "app:id/submit_button", 0, 0, 10, 10, true,
        false, false, false))).isTrue();
    assertThat(PhoneSafety.sendButton(button("구독 보내기"))).isFalse();
    assertThat(PhoneSafety.sendButton(button("설정"))).isFalse();
  }
}
