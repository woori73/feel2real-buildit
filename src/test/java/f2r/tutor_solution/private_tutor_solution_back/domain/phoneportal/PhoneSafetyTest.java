package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.field;
import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.state;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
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

  static PhoneScreen.Node view(String type, String label) {
    return new PhoneScreen.Node(1, type, label, "", "", 0, 0, 10, 10, true, false, false, false);
  }

  @Test
  void givenRouteResultRowWithFare_whenChecking_thenNotFinal() {
    // given: 폴드6 네이버 지도 길찾기 결과 줄(눌러도 결제가 아니라 경로 자세히 보기)
    var row = view("ViewGroup", "최적 2시간 1분 다음날 오전 12:27 - 오전 2:28 2,500원");

    // when
    boolean stop = PhoneSafety.finalAction(row);

    // then
    assertThat(stop).isFalse();
  }

  @Test
  void givenPayButtonWithAmount_whenChecking_thenFinal() {
    // given
    var pay = button("2,500원 결제");

    // when
    boolean stop = PhoneSafety.finalAction(pay);

    // then
    assertThat(stop).isTrue();
  }

  @Test
  void givenTaxiCallButton_whenChecking_thenFinal() {
    // given: 단추 모양이 아닌 묶음이어도 호출은 멈춘다
    var call = view("ViewGroup", "택시 호출");

    // when
    boolean stop = PhoneSafety.finalAction(call);

    // then
    assertThat(stop).isTrue();
    assertThat(PhoneSafety.finalAction(button("택시 호출"))).isTrue();
  }

  @Test
  void givenStoreListPriceTile_whenChecking_thenNotFinalButBuyButtonIs() {
    // given: 상품 목록 칸(안쪽 글 여러 개를 모은 묶음)과 상세 화면의 구매 단추
    var tile = view("ViewGroup", "실리콘 폰 케이스 블랙 ₩2,500 무료배송 리뷰 1,234");
    var buy = button("구매하기 ₩2,500");

    // when
    boolean tileStop = PhoneSafety.finalAction(tile);
    boolean buyStop = PhoneSafety.finalAction(buy);

    // then
    assertThat(tileStop).isFalse();
    assertThat(buyStop).isTrue();
  }

  @Test
  void givenPriceOnlyElementInCheckout_whenChecking_thenFinalEvenIfNotButtonClass() {
    // given: 결제 화면의 금액만 적힌 누를 수 있는 묶음(Compose 화면은 Button 종류가 아닐 수 있다)
    var price = view("View", "총 2,500원");

    // when
    boolean stop = PhoneSafety.finalAction(price);

    // then
    assertThat(stop).isTrue();
  }

  @Test
  void givenChargeSubscribeAndReserveConfirm_whenChecking_thenFinal() {
    // given / when / then
    assertThat(PhoneSafety.finalAction(button("충전하기"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("구독"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("예약 확정"))).isTrue();
  }

  @Test
  void givenRouteResultRowExposedAsButtonClass_whenChecking_thenNotFinal() {
    // given: 2026-12-13 폴드6 — 경로 결과 줄을 Button 종류로 내는 화면(요금이 보여도 경로 고르기일 뿐)
    var row = view("Button", "최적 2시간 1분 환승 1회 2,500원");

    // when
    boolean stop = PhoneSafety.finalAction(row);

    // then: 가격만 적힌 단추·결제 낱말이 있는 단추는 그대로 멈춘다
    assertThat(stop).isFalse();
    assertThat(PhoneSafety.finalAction(button("₩3,300"))).isTrue();
    assertThat(PhoneSafety.finalAction(view("Button", "최적 2시간 1분 2,500원 결제"))).isTrue();
    assertThat(PhoneSafety.finalAction(view("Button", "택시 호출 예상 12,000원"))).isTrue();
  }

  @Test
  void givenWebButtonTexts_whenCheckingFinalActionText_thenOnlyLastStepWordsNeedPerson() {
    // given / when / then: 웹 페이지 단추 글도 같은 낱말 기준(결제·보내기·로그인)으로 멈춘다
    assertThat(PhoneSafety.finalActionText("결제하기")).isTrue();
    assertThat(PhoneSafety.finalActionText("Sign in")).isTrue();
    assertThat(PhoneSafety.finalActionText("메시지 보내기")).isTrue();
    assertThat(PhoneSafety.finalActionText("다음 페이지")).isFalse();
    assertThat(PhoneSafety.finalActionText("검색")).isFalse();
    assertThat(PhoneSafety.finalActionText(null)).isFalse();
  }

  @Test
  void givenHistoryMenus_whenCheckingFinalAction_thenOnlyRealOrderButtonsStop() {
    // given / when / then: 지난 기록을 보는 메뉴는 그냥 누른다(쿠팡 「주문내역」, 2026-12-15 실사용)
    assertThat(PhoneSafety.finalAction(button("주문내역"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("결제 내역"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("주문목록"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("Order history"))).isFalse();
    // 실제 주문·결제 단추는 여전히 멈춘다
    assertThat(PhoneSafety.finalAction(button("주문하기"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("결제"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("구매하기"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("Place order"))).isTrue();
  }

  @Test
  void givenLoginOrAccountButtons_whenCheckingLoginAction_thenOnlyPureLoginHandsToOwner() {
    // given / when / then: 로그인·계정 고르기만 담은 단추는 화면에서 원장님께 넘기고, 결제 낱말·가격이 함께 있으면 카드로 멈춘다
    assertThat(PhoneSafety.loginAction(button("로그인"))).isTrue();
    assertThat(PhoneSafety.loginAction(button("Sign in"))).isTrue();
    assertThat(PhoneSafety.loginAction(button("계정 선택"))).isTrue();
    assertThat(PhoneSafety.loginAction(button("로그인하고 결제하기"))).isFalse();
    assertThat(PhoneSafety.loginAction(button("로그인 ₩3,300"))).isFalse();
    assertThat(PhoneSafety.loginAction(button("삭제"))).isFalse();
    assertThat(PhoneSafety.loginAction(null)).isFalse();
    assertThat(PhoneSafety.finalAction(button("로그인"))).isTrue();
  }

  @Test
  void givenTermsAgreeAndSignUpButtons_whenChecked_thenNotFinalButPaymentStillIs() {
    // given: 약관 동의·가입은 코디가 하고, 결제·삭제·보내기는 그대로 마지막 동작(원장 2026-12-16)
    // when / then
    assertThat(PhoneSafety.finalAction(button("확인 및 동의"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("가입하기"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("결제하기"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("삭제"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("보내기"))).isTrue();
  }

  @Test
  void givenResetButtons_whenChecked_thenAskFirst() {
    // given: 「처음 분류로」·초기화는 원장님이 손으로 맞춘 설정을 지운다(주제별 앱, 2026-12-18 실사용)
    // when / then
    assertThat(PhoneSafety.finalAction(button("처음 분류로"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("설정 초기화"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("Reset"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("처음으로"))).isFalse();
  }

  @Test
  void givenUserSaidSendToo_whenReadingGoal_thenToldToSend() {
    // given / when / then: 「전송까지 해」「보내줘」는 보내기까지, 「입력만」「전송은 누르지 말고」는 아니다
    assertThat(PhoneSafety.toldToSend("나와의 채팅에 안녕하세요 쓰고 전송까지 해")).isTrue();
    assertThat(PhoneSafety.toldToSend("엄마에게 카톡으로 곧 간다고 보내줘")).isTrue();
    assertThat(PhoneSafety.toldToSend("입력칸에 안녕하세요라고 입력만 합니다")).isFalse();
    assertThat(PhoneSafety.toldToSend("입력하고 전송 단추는 누르지 말고 멈춥니다")).isFalse();
    assertThat(PhoneSafety.toldToSend("유튜브 열어")).isFalse();
  }

  @Test
  void givenOwnerInstructionInGoal_whenReadingGoal_thenBeforeSendWordNoLongerBlocksButInputOnlyStill() {
    // given: 실사용 2026-12-18 「…전송까지 눌러 보내 주세요(원장님 지시)」
    String ordered = "가상친구에게 문자 쓰고, 보내기 전에 번호 확인하고 전송까지 눌러 보내 주세요(원장님 지시)";
    String notOrdered = "가상친구에게 문자 쓰고, 보내기 전에 번호 확인하고 전송까지 해";

    // when / then
    assertThat(PhoneSafety.toldToSend(ordered)).isTrue();
    assertThat(PhoneSafety.toldToSend(notOrdered)).isFalse();
    assertThat(PhoneSafety.toldToSend("전송 버튼 눌러 주세요")).isTrue();
    assertThat(PhoneSafety.toldToSend("전송 눌러 주세요")).isTrue();
    assertThat(PhoneSafety.toldToSend("입력만 하고 전송까지 하지는 마세요(원장님 지시)")).isFalse();
    assertThat(PhoneSafety.toldToSend("전송은 누르지 말고 멈춰 주세요(원장님 지시)")).isFalse();
  }

  @Test
  void givenWriteThenSendWording_whenReadingGoal_thenToldToSend() {
    // given: 실사용 2026-12-18 「버드 열고 이렇게 입력해 보내: …」
    String aiAsk = "네이버 앱에서 버드를 열고 이렇게 입력해 보내: \"블로그 글을 써 줘\" 발행 버튼은 누르지 마.";

    // when / then: 쓰고 보내라는 말은 보내기까지, 「입력만」은 그대로 아니다
    assertThat(PhoneSafety.toldToSend(aiAsk)).isTrue();
    assertThat(PhoneSafety.toldToSend("안녕하세요라고 써서 보내")).isTrue();
    assertThat(PhoneSafety.toldToSend("안녕하세요라고 입력만 하고 보내지 마")).isFalse();
  }

  @Test
  void givenSendAndPayButtons_whenSendOnly_thenOnlyPlainSend() {
    // given
    var send = button("전송");
    var pay = button("결제하고 보내기");
    var price = button("₩3,300 보내기");
    var open = button("열기");
    // when / then: 결제·가격이 섞인 단추는 보내기만이 아니다
    assertThat(PhoneSafety.sendOnly(send)).isTrue();
    assertThat(PhoneSafety.sendOnly(pay)).isFalse();
    assertThat(PhoneSafety.sendOnly(price)).isFalse();
    assertThat(PhoneSafety.sendOnly(open)).isFalse();
  }

  @Test
  void givenClearButtonBesideSearchField_whenChecking_thenItOnlyClearsTheFieldWithoutAsking() throws Exception {
    // given: 검색칸과 같은 줄의 「지우기」(X) 단추, 그리고 검색칸이 없는 줄의 「지우기」
    var withField = PhoneScreen.parse(PortalProtocol.JSON.readTree(
        state("퍼플렉시티", field("검색", "search", 200, false), PhonePortalFakes.button("지우기", 200))));
    var alone = PhoneScreen.parse(PortalProtocol.JSON.readTree(
        state("사진", PhonePortalFakes.button("지우기", 800))));
    var besideField = withField.nodes().stream().filter(n -> n.actionText().equals("지우기")).findFirst().orElseThrow();
    var noField = alone.nodes().stream().filter(n -> n.actionText().equals("지우기")).findFirst().orElseThrow();

    // when / then: 검색칸 X는 글자만 지우므로 묻지 않고, 다른 「지우기」는 그대로 묻는다
    assertThat(PhoneSafety.clearsField(withField, besideField)).isTrue();
    assertThat(PhoneSafety.clearsField(alone, noField)).isFalse();
    assertThat(PhoneSafety.finalAction(noField)).isTrue();
  }

  @Test
  void givenOurAppOnAppManagerScreen_whenRemoving_thenNeverPressed() {
    // given: 휴대폰이 「사용하지 않는 앱」·「위험한 앱」으로 우리 앱을 보여 주는 화면
    for (String ours : List.of("F2R 지피지기", "F2R 채무조정", "코디", "코디 원장용", "F2R 학원 코디")) {
      var screen = manager("com.samsung.android.lool", ours, "삭제");
      // when / then
      assertThat(PhoneSafety.removesOurApp(screen, screen.nodes().get(1))).as(ours).isTrue();
    }
    var stop = manager("com.android.settings", "코디", "사용 중지");
    assertThat(PhoneSafety.removesOurApp(stop, stop.nodes().get(1))).isTrue();
  }

  @Test
  void givenCacheOrOtherApps_whenClearing_thenNotBlocked() {
    // given: 크롬 캐시, 우리 앱이 없는 목록, 다른 앱의 대화 화면
    var cache = manager("com.android.settings", "코디", "캐시 삭제");
    var other = manager("com.android.settings", "크롬", "삭제");
    var chat = manager("com.kakao.talk", "코디", "삭제");
    // when / then
    assertThat(PhoneSafety.removesOurApp(cache, cache.nodes().get(1))).isFalse();
    assertThat(PhoneSafety.removesOurApp(other, other.nodes().get(1))).isFalse();
    assertThat(PhoneSafety.removesOurApp(chat, chat.nodes().get(1))).isFalse();
  }

  @Test
  void givenTrashRowInMyFiles_whenOpening_thenOnlyEmptyingAsks() {
    // given: 폴드6 「저장공간 관리」의 휴지통 줄과, 휴지통 안의 비우기
    var row = manager("com.sec.android.app.myfiles", "저장공간 관리", "휴지통 14.00 GB");
    var empty = manager("com.sec.android.app.myfiles", "휴지통", "비우기");
    // when / then
    assertThat(PhoneSafety.opensTrash(row, row.nodes().get(1))).isTrue();
    assertThat(PhoneSafety.opensTrash(empty, empty.nodes().get(1))).isFalse();
    assertThat(PhoneSafety.finalAction(empty.nodes().get(1))).isTrue();
  }

  private static PhoneScreen manager(String packageName, String appLabel, String buttonLabel) {
    var app = new PhoneScreen.Node(1, "TextView", appLabel, "", "", 0, 0, 10, 10, false, false, false, false);
    var button = new PhoneScreen.Node(2, "Button", buttonLabel, "", "", 0, 20, 10, 30, true, false, false, false);
    return new PhoneScreen("앱 관리", packageName, false, 100, 100, List.of(app, button));
  }
}
