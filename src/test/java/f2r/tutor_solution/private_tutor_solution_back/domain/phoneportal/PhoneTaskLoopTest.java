package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.*;
import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PhoneTaskLoopTest {
  final MemoryStore store = new MemoryStore();
  Instant now = Instant.parse("2026-12-12T00:00:00Z");
  final InstantSource clock = () -> now;
  final PhonePortalConnections connections = new PhonePortalConnections(store, clock, 10, 1);
  final PhonePortalAccess access = new PhonePortalAccess(store, connections, clock, true);
  final PhoneScreenshots screenshots = new PhoneScreenshots(store, clock);
  final Deque<PhoneBrain.Move> moves = new ArrayDeque<>();
  final List<String> observations = new ArrayList<>();
  final PhoneBrain brain = (goal, observation, jpeg) -> {
    observations.add(observation);
    return moves.isEmpty() ? new PhoneBrain.Move("phone_back", Map.of()) : moves.removeFirst();
  };

  PhoneTaskLoop loop(int maxSteps, long seconds) {
    return new PhoneTaskLoop(brain, connections, access, store, screenshots, clock, maxSteps, seconds, 0);
  }

  FakePortal phone(long user, String state) {
    access.issue(user, true);
    var phone = new FakePortal().attach(connections, user).answer("state", params -> state).answer("screenshot", params -> PNG);
    connections.open(user, phone);
    return phone;
  }

  static PhoneBrain.Move move(String tool, Object... args) {
    var map = new java.util.LinkedHashMap<String, Object>();
    for (int i = 0; i < args.length; i += 2) map.put((String) args[i], args[i + 1]);
    return new PhoneBrain.Move(tool, map);
  }

  @Test
  void givenNoPhoneConnected_whenRunning_thenAsksToConnectOnce() {
    // given / when
    var result = loop(5, 60).run(7, "카톡 열어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.NOT_CONNECTED);
    assertThat(result.summary()).contains("내 폰 연결");
    assertThat(access.takeNeeded(7)).isTrue();
    assertThat(access.takeResume(7)).isEqualTo("카톡 열어 줘");
  }

  @Test
  void givenIssuedButPhoneNotOnline_whenRunning_thenOfflineAndCardRequestedWithGoal() {
    // given
    access.issue(7, true);

    // when
    var result = loop(5, 60).run(7, "카톡 열어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.OFFLINE);
    assertThat(result.summary()).contains("카드");
    assertThat(access.takeNeeded(7)).isTrue();
    assertThat(access.takeResume(7)).isEqualTo("카톡 열어 줘");
  }

  @Test
  void givenConnectRequest_whenNotConnected_thenCardWithoutResumeAndWhenOnline_thenAlreadyConnected() {
    // given
    var notYet = loop(5, 60).run(7, "내 폰 연결해 줘");
    access.takeNeeded(7);
    String resume = access.takeResume(7);
    phone(8, "{}");

    // when
    var online = loop(5, 60).run(8, "내 폰 연결해 줘");

    // then
    assertThat(notYet.status()).isEqualTo(Status.NOT_CONNECTED);
    assertThat(resume).isNull();
    assertThat(online.status()).isEqualTo(Status.DONE);
    assertThat(online.summary()).contains("이미 연결");
  }

  @Test
  void givenGoals_whenCheckingConnectOnly_thenOnlyConnectRequestsMatch() {
    // given / when / then
    assertThat(PhoneTaskLoop.connectOnly("내 폰 연결해 줘")).isTrue();
    assertThat(PhoneTaskLoop.connectOnly("휴대폰 연결")).isTrue();
    assertThat(PhoneTaskLoop.connectOnly("코디 도우미 설치해 줘")).isTrue();
    assertThat(PhoneTaskLoop.connectOnly("카톡 열어서 사진 보내 줘")).isFalse();
    assertThat(PhoneTaskLoop.connectOnly("와이파이 연결해 줘")).isFalse();
    assertThat(PhoneTaskLoop.connectOnly(null)).isFalse();
  }

  @Test
  void givenBrainNeverFinishes_whenRunning_thenStopsAtStepCap() {
    // given
    var phone = phone(7, state("홈", button("설정", 300)));

    // when
    var result = loop(3, 60).run(7, "아무거나");

    // then
    assertThat(result.status()).isEqualTo(Status.STEP_LIMIT);
    assertThat(phone.methods().stream().filter("global"::equals).count()).isEqualTo(3);
    assertThat(store.events).contains("7:loop:step_limit");
  }

  @Test
  void givenSlowSteps_whenDeadlinePasses_thenStopsWithTimeout() {
    // given: 두뇌가 한 번 생각할 때마다 40초가 흐른다
    var phone = phone(7, state("홈", button("설정", 300)));
    var slow = new PhoneTaskLoop((goal, observation, jpeg) -> {
      now = now.plus(Duration.ofSeconds(40));
      return new PhoneBrain.Move("phone_back", Map.of());
    }, connections, access, store, screenshots, clock, 25, 100, 0);

    // when
    var result = slow.run(7, "아무거나");

    // then
    assertThat(result.status()).isEqualTo(Status.TIMEOUT);
    assertThat(phone.methods().stream().filter("global"::equals).count()).isEqualTo(3);
  }

  @Test
  void givenTapOnPaymentButton_whenRunning_thenPausesWithoutTappingAndShowsScreenshot() {
    // given
    var phone = phone(7, state("쇼핑", button("결제하기", 300)));
    moves.add(move("phone_tap", "node", 1));

    // when
    var result = loop(5, 60).run(7, "주문 마무리해 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(result.summary()).contains("결제하기").contains("사람 확인");
    assertThat(result.pendingId()).isNotBlank();
    assertThat(phone.methods()).doesNotContain("tap");
    assertThat(result.screenshots()).hasSize(1);
  }

  @Test
  void givenSendIconWithoutText_whenTapping_thenResourceIdTriggersPause() {
    // given: 글 없는 그림 버튼이지만 resourceId가 보내기
    var phone = phone(7, state("카카오톡", node("android.widget.ImageButton", "", "", "com.kakao.talk:id/send_button", 2000, true, false, false)));
    moves.add(move("phone_tap", "node", 1));

    // when
    var result = loop(5, 60).run(7, "방에 보내 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(phone.methods()).doesNotContain("tap");
  }

  @Test
  void givenDeleteAndOrderWords_whenCheckingSafety_thenBothNeedApproval() {
    // given
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("파일", button("삭제", 100), button("주문하기", 300),
        button("검색", 500))));

    // when / then
    assertThat(PhoneSafety.finalAction(screen.node(1))).isTrue();
    assertThat(PhoneSafety.finalAction(screen.node(2))).isTrue();
    assertThat(PhoneSafety.finalAction(screen.node(3))).isFalse();
  }

  @Test
  void givenPasswordField_whenBrainTypes_thenNeverTypesAndHandsToHuman() {
    // given
    var phone = phone(7, state("은행", field("비밀번호", "com.bank:id/pw", 300, true)));
    moves.add(move("phone_type", "node", 1, "text", "1234"));

    // when
    var result = loop(5, 60).run(7, "로그인해 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.HUMAN_INPUT);
    assertThat(phone.methods()).doesNotContain("keyboard/input", "tap");
    assertThat(observations.getFirst()).doesNotContain("1234");
  }

  @Test
  void givenFieldNamedLikePasswordButNotFlagged_whenTyping_thenStillRefused() {
    // given: isPassword가 꺼진 앱이라도 칸 이름이 인증번호면 넣지 않는다
    var phone = phone(7, state("문자", field("인증번호 6자리", "", 300, false)));
    moves.add(move("phone_type", "node", 1, "text", "000000"));

    // when
    var result = loop(5, 60).run(7, "인증번호 넣어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.HUMAN_INPUT);
    assertThat(phone.methods()).doesNotContain("keyboard/input");
  }

  @Test
  void givenPausedSend_whenOwnerApprovesTwice_thenExactlyOneTapRuns() {
    // given
    var phone = phone(7, state("카카오톡", button("전송", 2000)));
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);
    var paused = loop.run(7, "보내 줘");

    // when
    var first = loop.approve(7, paused.pendingId());
    var second = loop.approve(7, paused.pendingId());

    // then
    assertThat(first.status()).isEqualTo(Status.DONE);
    assertThat(second.status()).isEqualTo(Status.FAILED);
    assertThat(phone.methods().stream().filter("tap"::equals).count()).isEqualTo(1);
    var tap = phone.sent.stream().filter(n -> "tap".equals(n.path("method").asText())).findFirst().orElseThrow();
    assertThat(tap.path("params").path("x").asInt()).isEqualTo(300);
    assertThat(tap.path("params").path("y").asInt()).isEqualTo(2050);
  }

  @Test
  void givenAnotherUser_whenApprovingSomeoneElsesPause_thenNothingRunsAndOwnerCanStillApprove() {
    // given
    var mine = phone(7, state("카카오톡", button("전송", 2000)));
    var theirs = phone(8, state("카카오톡", button("전송", 2000)));
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);
    var paused = loop.run(7, "보내 줘");

    // when
    var stolen = loop.approve(8, paused.pendingId());

    // then
    assertThat(stolen.status()).isEqualTo(Status.FAILED);
    assertThat(mine.methods()).doesNotContain("tap");
    assertThat(theirs.methods()).doesNotContain("tap");
    assertThat(loop.approve(7, paused.pendingId()).status()).isEqualTo(Status.DONE);
  }

  @Test
  void givenScreenChangedBeforeApproval_whenApproving_thenDoesNotTap() {
    // given
    var phone = phone(7, state("카카오톡", button("전송", 2000)));
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);
    var paused = loop.run(7, "보내 줘");
    phone.answer("state", params -> state("카카오톡", button("다른 버튼", 900)));

    // when
    var result = loop.approve(7, paused.pendingId());

    // then
    assertThat(result.status()).isEqualTo(Status.FAILED);
    assertThat(phone.methods()).doesNotContain("tap");
  }

  @Test
  void givenExpiredApproval_whenApproving_thenRefused() {
    // given
    var phone = phone(7, state("카카오톡", button("전송", 2000)));
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);
    var paused = loop.run(7, "보내 줘");
    now = now.plus(Duration.ofMinutes(11));

    // when
    var result = loop.approve(7, paused.pendingId());

    // then
    assertThat(result.status()).isEqualTo(Status.FAILED);
    assertThat(phone.methods()).doesNotContain("tap");
  }

  @Test
  void givenUserKillSwitchOff_whenRunningOrApproving_thenNothingIsSent() {
    // given
    var phone = phone(7, state("카카오톡", button("전송", 2000)));
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);
    var paused = loop.run(7, "보내 줘");
    int sentBefore = phone.sent.size();

    // when
    access.setEnabled(7, false);

    // then
    assertThat(loop.run(7, "다시").status()).isIn(Status.OFF, Status.OFFLINE);
    assertThat(loop.approve(7, paused.pendingId()).status()).isIn(Status.OFF, Status.OFFLINE);
    assertThat(phone.sent).hasSize(sentBefore);
  }

  @Test
  void givenAdminSwitchOff_whenRunning_thenOffAndToolNotOffered() {
    // given
    phone(7, state("홈", button("설정", 300)));

    // when
    access.setGlobal(1, false);

    // then
    var loop = loop(5, 60);
    assertThat(loop.offered(7)).isFalse();
    assertThat(loop.run(7, "설정 열어 줘").status()).isEqualTo(Status.OFF);
  }

  @Test
  void givenOrdinarySteps_whenDone_thenSummaryAndAtMostThreeMaskedScreenshots() {
    // given
    var phone = phone(7, state("지도", field("검색", "", 200, false), button("카페 A", 600)));
    moves.add(move("phone_screen", "image", true));
    moves.add(move("phone_type", "node", 1, "text", "학원 근처 카페"));
    moves.add(move("phone_screen", "image", true));
    moves.add(move("phone_scroll", "dir", "down"));
    moves.add(move("phone_screen", "image", true));
    moves.add(move("phone_done", "result", "카페 A\n카페 B\n카페 C"));

    // when
    var result = loop(10, 60).run(7, "학원 근처 카페 찾아 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(result.summary()).isEqualTo("카페 A\n카페 B\n카페 C");
    assertThat(result.screenshots()).hasSize(3);
    assertThat(result.screenshotIds()).hasSize(3);
    assertThat(phone.methods()).contains("keyboard/input", "swipe");
    assertThat(screenshots.read(7, result.screenshotIds().getFirst())).isPresent();
    assertThat(screenshots.read(8, result.screenshotIds().getFirst())).isEmpty();
  }

  @Test
  void givenOpenAppByName_whenRunning_thenLaunchesMatchingPackage() {
    // given
    var phone = phone(7, state("홈", button("설정", 300)))
        .answer("packages", params -> "[{\"packageName\":\"com.kakao.talk\",\"label\":\"카카오톡\"},"
            + "{\"packageName\":\"com.google.android.youtube\",\"label\":\"YouTube\"}]");
    moves.add(move("phone_open_app", "name", "카카오톡"));
    moves.add(move("phone_done", "result", "열었어요"));

    // when
    var result = loop(5, 60).run(7, "카톡 열어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    var app = phone.sent.stream().filter(n -> "app".equals(n.path("method").asText())).findFirst().orElseThrow();
    assertThat(app.path("params").path("package").asText()).isEqualTo("com.kakao.talk");
  }

  @Test
  void givenActions_whenRunning_thenEventLogHasNoScreenText() {
    // given
    phone(7, state("카카오톡", button("엄마에게 보낸 비밀 메시지", 300), button("검색", 600)));
    moves.add(move("phone_tap", "node", 2));
    moves.add(move("phone_done", "result", "끝"));

    // when
    loop(5, 60).run(7, "검색 눌러 줘");

    // then
    assertThat(store.events).contains("7:tap:ok", "7:done:ok");
    assertThat(String.join(" ", store.events)).doesNotContain("엄마", "검색");
  }

  /** 화면을 차례로 보여 주는 휴대폰(마지막 화면은 계속). packages는 installedAfter번째 목록 요청부터 그 앱이 들어 있다. */
  FakePortal steppingPhone(long user, List<String> states, String pkg, int installedAfter) {
    access.issue(user, true);
    var queue = new ArrayDeque<>(states);
    int[] listed = {0};
    var phone = new FakePortal().attach(connections, user)
        .answer("state", params -> queue.size() > 1 ? queue.removeFirst() : queue.peekFirst())
        .answer("screenshot", params -> PNG)
        .answer("packages", params -> ++listed[0] >= installedAfter && pkg != null
            ? "[{\"packageName\":\"" + pkg + "\",\"label\":\"앱\"}]" : "[]");
    connections.open(user, phone);
    return phone;
  }

  List<String> taps(FakePortal phone) {
    return phone.sent.stream().filter(n -> "tap".equals(n.path("method").asText()))
        .map(n -> n.path("params").path("y").asInt() + "").toList();
  }

  List<String> launches(FakePortal phone) {
    return phone.sent.stream().filter(n -> "app".equals(n.path("method").asText()))
        .map(n -> n.path("params").path("package").asText()).toList();
  }

  static final String PKG = "ai.perplexity.app.android";

  @Test
  void givenCodiThenPlaySearchWithAdOnTop_whenInstallingApp_thenWaitsTapsAppsOwnInstallAndReturnsToCodi() {
    // given: 처음엔 코디 화면, 다음에 Play(위에 광고 줄), 설치 뒤 목록에 앱이 생긴다
    var playPage = stateIn("com.android.vending", "Play 스토어", text("광고", 150), text("AI Chat Pro", 200),
        button("설치", 260), text("Perplexity - Ask Anything", 500), button("설치", 560));
    var phone = steppingPhone(7, List.of(stateIn("kr.co.feel2real.codi", "코디"), playPage, playPage), PKG, 3);

    // when
    var result = loop(5, 60).installApp(7, PKG, "Perplexity");

    // then: 광고 줄(260)은 누르지 않고 앱 자기 설치(610=560+50 중심)만, 끝나면 코디로
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(taps(phone)).containsExactly("610");
    assertThat(launches(phone)).containsExactly("kr.co.feel2real.codi");
    assertThat(store.events).contains("7:install_tap:ok", "7:install:installed");
  }

  @Test
  void givenAlreadyInstalled_whenInstallingApp_thenNoTapAndBackToCodi() {
    // given
    var phone = steppingPhone(7, List.of(stateIn("kr.co.feel2real.codi", "코디")), PKG, 1);

    // when
    var result = loop(5, 60).installApp(7, PKG, "Perplexity");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(taps(phone)).isEmpty();
    assertThat(launches(phone)).containsExactly("kr.co.feel2real.codi");
  }

  @Test
  void givenPaidAppPriceButton_whenInstallingApp_thenStopsForPersonWithoutTapping() {
    // given
    var phone = steppingPhone(7, List.of(stateIn("com.android.vending", "Play 스토어", text("Perplexity", 200), button("₩3,300", 300))),
        PKG, 99);

    // when
    var result = loop(5, 60).installApp(7, PKG, "Perplexity");

    // then
    assertThat(result.status()).isEqualTo(Status.HUMAN_INPUT);
    assertThat(taps(phone)).isEmpty();
  }

  @Test
  void givenPlayNeverOpens_whenInstallingApp_thenTimesOutAskingPersonToTapInstall() {
    // given
    var phone = steppingPhone(7, List.of(stateIn("kr.co.feel2real.codi", "코디")), PKG, 9999);

    // when
    var result = loop(5, 60).installApp(7, PKG, "Perplexity");

    // then
    assertThat(result.status()).isEqualTo(Status.TIMEOUT);
    assertThat(result.summary()).contains("직접");
    assertThat(taps(phone)).isEmpty();
    assertThat(launches(phone)).isEmpty();
  }

  @Test
  void givenBrainPicksSponsoredInstall_whenRunning_thenRefusedInCode() {
    // given
    var phone = phone(7, state("Play 스토어", text("광고", 150), button("설치", 260)));
    moves.add(move("phone_tap", "node", 2));
    moves.add(move("phone_done", "result", "끝"));

    // when
    var result = loop(5, 60).run(7, "퍼플렉시티 설치");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods()).doesNotContain("tap");
    assertThat(store.events).contains("7:tap:sponsored_refused");
  }

  static final String INVITE = "https://feel2real.co.kr/r/abc 이 링크는 내 F2R 비서방이야. 열어서 끝까지 읽고 답해 줘.";

  @Test
  void givenUpsellAndDefaultAssistantPicker_whenDeliveringInvite_thenClosesThemTypesAndSendsThenBackToCodi() {
    // given: 구독 권유(닫기·구독하기) → 기본 비서 고르기(설정 화면) → 대화 화면
    var upsell = stateIn(PKG, "Perplexity", button("Pro 구독하기", 300), button("닫기", 100));
    var picker = stateIn("com.android.settings", "설정", button("기본 디지털 어시스턴트 앱으로 설정", 300));
    var chat = stateIn(PKG, "Perplexity", field("무엇이든 물어보세요", "", 2000, false), button("보내기", 2100));
    var phone = steppingPhone(7, List.of(upsell, picker, chat, chat, chat), null, 1);

    // when
    var result = loop(5, 60).deliverInvite(7, PKG, "Perplexity", INVITE);

    // then: 닫기(150)만, 구독(350)·기본 설정은 누르지 않고 뒤로, 지시문 그대로 넣고 보내기(2150) 뒤 코디로
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(taps(phone)).containsExactly("150", "2050", "2150");
    assertThat(phone.methods()).contains("global", "keyboard/input");
    var typed = phone.sent.stream().filter(n -> "keyboard/input".equals(n.path("method").asText())).findFirst().orElseThrow();
    assertThat(new String(java.util.Base64.getDecoder().decode(typed.path("params").path("base64_text").asText()),
        java.nio.charset.StandardCharsets.UTF_8)).isEqualTo(INVITE);
    assertThat(launches(phone)).containsExactly("kr.co.feel2real.codi");
  }

  @Test
  void givenLoginScreenWithoutChatBox_whenDeliveringInvite_thenStopsForPersonWithoutTyping() {
    // given
    var phone = steppingPhone(7, List.of(stateIn(PKG, "Perplexity", button("Google로 계속하기", 300))), null, 1);

    // when
    var result = loop(5, 60).deliverInvite(7, PKG, "Perplexity", INVITE);

    // then
    assertThat(result.status()).isEqualTo(Status.HUMAN_INPUT);
    assertThat(result.summary()).contains("로그인", "다시 보내기");
    assertThat(phone.methods()).doesNotContain("tap", "keyboard/input");
  }

  @Test
  void givenSharedTextAlreadyInBoxButNoSendButton_whenDeliveringInvite_thenDoesNotRetypeAndAsksToTapSend() {
    // given: 공유로 이미 채워진 입력칸
    var chat = stateIn(PKG, "Perplexity", node("android.widget.EditText", INVITE, "", "", 2000, true, true, false));
    var phone = steppingPhone(7, List.of(chat), null, 1);

    // when
    var result = loop(5, 60).deliverInvite(7, PKG, "Perplexity", INVITE);

    // then
    assertThat(result.status()).isEqualTo(Status.HUMAN_INPUT);
    assertThat(result.summary()).contains("보내기만");
    assertThat(phone.methods()).doesNotContain("keyboard/input", "tap");
  }

  @Test
  void givenMultilineOrEmptyText_whenDeliveringInvite_thenRefusedBeforePhone() {
    // given / when / then
    assertThat(loop(5, 60).deliverInvite(7, PKG, "Perplexity", "첫 줄\n둘째 줄").status()).isEqualTo(Status.FAILED);
    assertThat(loop(5, 60).deliverInvite(7, PKG, "Perplexity", " ").status()).isEqualTo(Status.FAILED);
  }
}
