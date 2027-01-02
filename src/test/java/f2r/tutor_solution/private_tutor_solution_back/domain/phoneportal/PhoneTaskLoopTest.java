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
import java.util.Set;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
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
  void givenHelperStates_whenAskingReady_thenTrueOnlyWhileIssuedEnabledAndOnline() {
    // given
    var loop = loop(5, 60);
    // when / then: 연결 전
    assertThat(loop.ready(7)).isFalse();
    // when / then: 열쇠는 있지만 접속 전
    access.issue(7, true);
    assertThat(loop.ready(7)).isFalse();
    // when / then: 코디 도우미가 접속해 있다
    phone(7, state("홈", button("설정", 300)));
    assertThat(loop.ready(7)).isTrue();
    // when / then: 다른 사용자는 여전히 아니다
    assertThat(loop.ready(8)).isFalse();
  }

  /** 첫 작업이 두뇌를 기다리는 동안 hook을 한 번 실행한다(같은 사용자에 두 번째 작업이 들어오는 순간을 한 줄기로 재현). */
  PhoneTaskLoop loopWithHook(java.util.function.Function<PhoneTaskLoop, Object> hook, List<Object> seen) {
    var holder = new PhoneTaskLoop[1];
    var fired = new java.util.concurrent.atomic.AtomicBoolean();
    PhoneBrain waiting = (goal, observation, jpeg) -> {
      if (fired.compareAndSet(false, true)) seen.add(hook.apply(holder[0]));
      return new PhoneBrain.Move("phone_done", Map.of("result", "끝"));
    };
    holder[0] = new PhoneTaskLoop(waiting, connections, access, store, screenshots, clock, 5, 100, 0);
    return holder[0];
  }

  @Test
  void givenTaskRunning_whenAnotherGoalArrives_thenBusyNamesRunningTaskAndSnapshotShowsIt() {
    // given
    phone(7, state("홈", button("설정", 300)));
    var seen = new ArrayList<Object>();
    var loop = loopWithHook(self -> List.of(self.run(7, "내 파일에서 견적서 찾아 줘"), self.snapshot(7)), seen);
    // when
    var first = loop.run(7, "퍼플렉시티 설치");
    // then
    @SuppressWarnings("unchecked") var inner = (List<Object>) seen.getFirst();
    var busy = (PhoneTaskRunner.Result) inner.get(0);
    var snapshot = (PhoneTaskRunner.Snapshot) inner.get(1);
    assertThat(busy.status()).isEqualTo(Status.BUSY);
    assertThat(busy.summary()).contains("「퍼플렉시티 설치」", "09:00부터");
    assertThat(snapshot.ready()).isTrue();
    assertThat(snapshot.runningGoal()).isEqualTo("퍼플렉시티 설치");
    assertThat(first.status()).isEqualTo(Status.DONE);
    assertThat(loop.snapshot(7).runningGoal()).isNull(); // 끝난 작업은 자리를 놓는다
  }

  @Test
  void givenTaskStuckWithoutProgress_whenNewGoalArrivesAfterStale_thenNewTaskTakesOverAndOldOneStops() {
    // given: 첫 작업이 두뇌에서 멈춘 채(걸음 없음) STALE을 넘긴다
    phone(7, state("홈", button("설정", 300)));
    var seen = new ArrayList<Object>();
    var loop = loopWithHook(self -> {
      now = now.plus(PhoneTaskLoop.STALE).plusSeconds(1);
      return self.run(7, "견적서 찾아 줘");
    }, seen);
    // when
    var stuck = loop.run(7, "퍼플렉시티 설치");
    // then: 새 작업은 자리를 넘겨받아 끝났고, 멈췄던 작업은 다음 걸음에서 CANCELLED로 끝난다
    assertThat(((PhoneTaskRunner.Result) seen.getFirst()).status()).isEqualTo(Status.DONE);
    assertThat(stuck.status()).isEqualTo(Status.CANCELLED);
    assertThat(loop.snapshot(7).runningGoal()).isNull();
  }

  @Test
  void givenTaskRunning_whenOwnerCancels_thenTaskStopsAndLockIsReleasedForTheNextGoal() {
    // given
    phone(7, state("홈", button("설정", 300)));
    var seen = new ArrayList<Object>();
    var loop = loopWithHook(self -> List.of(self.cancel(7), self.run(7, "견적서 찾아 줘").status()), seen);
    // when
    var cancelled = loop.run(7, "퍼플렉시티 설치");
    // then
    assertThat(seen.getFirst()).isEqualTo(List.of(true, Status.DONE));
    assertThat(cancelled.status()).isEqualTo(Status.CANCELLED);
    assertThat(loop.cancel(7)).isFalse(); // 남은 작업 없음
  }

  @Test
  void givenHelperDroppedByServerRestart_whenTaskArrivesAndHelperReconnectsWithinWait_thenTaskRunsWithoutReconnectCard()
      throws Exception {
    // given: 열쇠는 있고 배포로 연결만 끊긴 상태. 도우미는 0.3초 뒤 스스로 다시 붙는다.
    access.issue(7, true);
    moves.add(move("phone_done", "result", "끝"));
    var loop = new PhoneTaskLoop(brain, connections, access, store, screenshots, clock, 5, 60, 0, 5);
    var reconnect = new Thread(() -> {
      try { Thread.sleep(300); } catch (InterruptedException ignored) { return; }
      var phone = new FakePortal().attach(connections, 7).answer("state", params -> state("홈", button("설정", 300)))
          .answer("screenshot", params -> PNG);
      connections.open(7, phone);
    });
    // when
    reconnect.start();
    var result = loop.run(7, "카톡 열어 줘");
    reconnect.join();
    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(access.takeNeeded(7)).isFalse();
  }

  @Test
  void givenHelperDroppedAndNotBack_whenWaitEnds_thenOfflineCardAsBefore() {
    // given
    access.issue(7, true);
    var loop = new PhoneTaskLoop(brain, connections, access, store, screenshots, clock, 5, 60, 0, 1);
    // when
    long started = System.nanoTime();
    var result = loop.run(7, "카톡 열어 줘");
    // then
    assertThat(result.status()).isEqualTo(Status.OFFLINE);
    assertThat(Duration.ofNanos(System.nanoTime() - started)).isGreaterThanOrEqualTo(Duration.ofMillis(900));
    assertThat(access.takeNeeded(7)).isTrue();
  }

  @Test
  void givenHelperSeenMinutesAgo_whenAskingReady_thenTreatedAsReconnectingUntilRecentWindowPasses() {
    // given: 서버 재시작 직전까지 붙어 있던 도우미(마지막 접속 기록만 있음)
    access.issue(7, true);
    store.touch(7, now.minusSeconds(200));
    var loop = loop(5, 60);
    // when / then
    assertThat(loop.ready(7)).isTrue();
    now = now.plus(PhoneTaskLoop.RECENT);
    assertThat(loop.ready(7)).isFalse();
  }

  @Test
  void givenHelperDroppedMomentsAgo_whenRunningOffline_thenSaysReconnectingNotNewKey() {
    // given: 배포·다른 앱 사용 중 방금 끊긴 도우미(마지막 접속 1분 전)
    access.issue(7, true);
    store.touch(7, now.minusSeconds(60));

    // when
    var result = loop(5, 60).run(7, "카톡 열어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.OFFLINE);
    assertThat(result.summary()).contains("다시 연결하는 중").doesNotContain("카드의 버튼");
    assertThat(access.takeNeeded(7)).isTrue();
    assertThat(access.takeResume(7)).isEqualTo("카톡 열어 줘");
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
    var result = loop(5, 60).run(7, "방에 답장 써 줘");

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
  void givenInputNotFocusedYet_whenTyping_thenRetriesOnceAndKeepsGoing() {
    // given: 2026-12-17 실사용 — 카톡 카나나 방에서 입력칸을 누른 직후 「no_focused_input」로 첫 입력이 거절되어 작업이 실패함
    var phone = phone(7, state("카카오톡", field("메시지", "", 1900, false), button("전송", 2000)));
    var tries = new java.util.concurrent.atomic.AtomicInteger();
    phone.answer("keyboard/input", params -> tries.getAndIncrement() == 0 ? "!no_focused_input" : "\"ok\"");
    moves.add(move("phone_type", "node", 1, "text", "안녕하세요"));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "나와의 채팅에 안녕하세요 써 줘");

    // then: 실패로 끝나지 않고 입력을 한 번 더 넣었다
    assertThat(result.status()).isNotEqualTo(Status.FAILED);
    assertThat(phone.methods().stream().filter("keyboard/input"::equals).count()).isEqualTo(2);
  }

  @Test
  void givenRefusalWords_whenCheckingHiccup_thenOnlyMomentaryScreenProblemsCount() {
    // given / when / then
    assertThat(PhoneTaskLoop.phoneHiccup(new PhonePortalConnections.Refused("no_focused_input"))).isTrue();
    assertThat(PhoneTaskLoop.phoneHiccup(new PhonePortalConnections.Refused("gesture_cancelled"))).isTrue();
    assertThat(PhoneTaskLoop.phoneHiccup(new PhonePortalConnections.Refused("app_not_found com.x"))).isFalse();
    assertThat(PhoneTaskLoop.phoneHiccup(new PhonePortalConnections.Refused(null))).isFalse();
  }

  @Test
  void givenOwnerSaidSendToo_whenSendButton_thenTapsOnceWithoutAsking() {
    // given: 원장 2026-12-17 「사용자가 전송도 하라고 하면 전송까지」
    var phone = phone(7, state("카카오톡", field("메시지", "", 1900, false), button("전송", 2000)));
    moves.add(move("phone_type", "node", 1, "text", "안녕하세요"));
    moves.add(move("phone_tap", "node", 2));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "나와의 채팅에 안녕하세요 쓰고 전송까지 해");

    // then: 코디가 쓴 글이라 묻지 않고(pending 없음) 눌렀다(입력칸 누르기 1번 + 전송 1번)
    assertThat(result.pendingId()).isNull();
    assertThat(phone.methods().stream().filter("tap"::equals).count()).isEqualTo(2);
  }

  @Test
  void givenOwnerSaidSendButCodiTypedNothing_whenSendButton_thenStillAsks() {
    // given: 입력칸에 남이 써 둔 글(코디가 쓰지 않음)
    var phone = phone(7, state("카카오톡", button("전송", 2000)));
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "전송까지 해");

    // then
    assertThat(result.pendingId()).isNotNull();
    assertThat(phone.methods().stream().filter("tap"::equals).count()).isZero();
  }

  @Test
  void givenOwnerOrderedSendAndSmsLinkFilledText_whenSendButton_thenTapsOnceWithoutAsking() {
    // given: 실사용 2026-12-18 삼성 메시지 — 문자 화면을 글까지 채워 열고(코디가 넣은 글), 원장님이 전송까지 지시함
    var phone = phone(7, stateIn("com.samsung.android.messaging", "메시지", button("보내기", 2000)));
    moves.add(move("phone_open_link", "url", "sms:01000000000?body=%EB%8A%A6%EC%96%B4%EC%9A%94"));
    moves.add(move("phone_tap", "node", 1));
    moves.add(move("phone_done", "result", "완료"));

    // when
    var result = loop(5, 60).run(7, "가상친구에게 늦어요 문자를 쓰고 전송까지 눌러 보내 주세요(원장님 지시)");

    // then: 묻지 않고(pending 없음) 보내기 한 번만 눌렀다
    assertThat(result.pendingId()).isNull();
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods().stream().filter("tap"::equals).count()).isEqualTo(1);
    assertThat(observations.get(2)).contains("보내라고 해서 눌렀음");
  }

  @Test
  void givenOwnerOrderedSend_whenBrainAsksWhetherToPressSend_thenDoesNotAskAndTellsItToTap() {
    // given
    phone(7, state("메시지", button("보내기", 2000)));
    moves.add(move("phone_ask_user", "question", "「전송」 누를까요?"));
    moves.add(move("phone_done", "result", "완료"));

    // when
    var result = loop(5, 60).run(7, "가상친구에게 늦어요 문자 전송까지 해 주세요(원장님 지시)");

    // then: 원장님께 묻지 않고(작업이 바로 이어짐) 누르라는 메모를 남긴다
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(observations.get(1)).contains("이미 보내라고 지시했음");
  }

  @Test
  void givenGoalAndQuestions_whenBrainGoalAndAsksToPressSend_thenOnlyOrderedGoalGetsNoteAndOnlyPressQuestionsCount() {
    // given
    String goal = "가상친구에게 문자 보내 주세요";

    // when / then
    assertThat(PhoneTaskLoop.brainGoal(goal, true)).startsWith(goal).contains("서버 확인", "묻지 말고");
    assertThat(PhoneTaskLoop.brainGoal(goal, false)).isEqualTo(goal);
    assertThat(PhoneTaskLoop.asksToPressSend("「전송」 누를까요?")).isTrue();
    assertThat(PhoneTaskLoop.asksToPressSend("보내도 될까요?")).isTrue();
    assertThat(PhoneTaskLoop.asksToPressSend("누구에게 보낼까요?")).isFalse();
    assertThat(PhoneTaskLoop.asksToPressSend("어느 방을 열까요?")).isFalse();
    assertThat(PhoneTaskLoop.asksToPressSend(null)).isFalse();
  }

  @Test
  void givenLinks_whenSmsBody_thenDecodedBodyOnlyForTextLinks() {
    // given / when / then
    assertThat(PhoneTaskLoop.smsBody("sms:01000000000?body=%EB%8A%A6%EC%96%B4%EC%9A%94")).isEqualTo("늦어요");
    assertThat(PhoneTaskLoop.smsBody("smsto:01000000000?subject=a&body=hi")).isEqualTo("hi");
    assertThat(PhoneTaskLoop.smsBody("sms:01000000000")).isNull();
    assertThat(PhoneTaskLoop.smsBody("sms:01000000000?body=")).isNull();
    assertThat(PhoneTaskLoop.smsBody("https://example.com?body=x")).isNull();
    assertThat(PhoneTaskLoop.smsBody(null)).isNull();
  }

  static final String ADOT = "com.skt.nugu.apollo";

  PhoneTaskRunner.Result runBlindAdot(String goal) {
    moves.add(move("phone_type_spot", "x", 500, "y", 950, "text", "가상친구에게 내일 늦는다고 문자 보내줘"));
    moves.add(move("phone_tap_spot", "x", 950, "y", 950));
    moves.add(move("phone_done", "result", "완료"));
    return loop(5, 60).start(7, 0L, goal, "turn", Duration.ofSeconds(10), null);
  }

  @Test
  void givenOwnerOrderedAskingBlindAiToSend_whenTappingSubmitSpot_thenCodiTapsIt() {
    // given: 실사용 2026-12-18 에이닷올(글 없는 화면) — 원장님이 그 AI에게 문자 보내기를 맡기라고 지시함
    var phone = phone(7, stateIn(ADOT, "에이닷올"));

    // when
    var result = runBlindAdot("에이닷올에게 가상친구에게 문자 보내 달라고 맡기고 전송까지 해 주세요(원장님 지시)");

    // then: 입력칸 누르기 1번 + ↑ 보내기 1번
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods().stream().filter("tap"::equals).count()).isEqualTo(2);
  }

  @Test
  void givenNoSendInstruction_whenTappingBlindAiSubmitSpot_thenStillNotTapped() {
    // given
    var phone = phone(7, stateIn(ADOT, "에이닷올"));

    // when
    var result = runBlindAdot("에이닷올에게 가상친구 일정 물어봐");

    // then: 입력칸 누르기만, 보내기는 원장님께 묻도록 남김
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods().stream().filter("tap"::equals).count()).isEqualTo(1);
    assertThat(observations.get(2)).contains("원장님이 보내라고 지시하지 않아");
  }

  @Test
  void givenTargetAppAlreadyInFront_whenBrainOpensItAgain_thenNoRelaunchAndMovesOn() {
    // given: 실사용 2026-12-18 에이닷올이 이미 앞에 있는데 「앱을 열었음」만 되풀이
    var phone = phone(7, stateIn(ADOT, "에이닷올"))
        .answer("packages", params -> "[{\"packageName\":\"" + ADOT + "\",\"label\":\"에이닷올\"}]");
    moves.add(move("phone_open_app", "name", "에이닷올"));
    moves.add(move("phone_done", "result", "완료"));

    // when
    var result = loop(5, 60).run(7, "에이닷올 열어서 물어봐");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods()).doesNotContain("app");
    assertThat(observations.get(1)).contains("이미 열려 있는 앱이라 다시 열지 않았음");
  }

  @Test
  void givenSameScreenAndSameMoveThreeTimes_whenRunning_thenThirdIsSkippedWithStuckNote() {
    // given: 실사용 2026-12-18 삼성 연락처 검색 화면 되풀이
    var phone = phone(7, state("연락처", field("검색", "", 200, false)));
    for (int i = 0; i < PhoneTaskLoop.SAME_MOVE_LIMIT; i++) moves.add(move("phone_type", "node", 1, "text", "가상친구"));
    moves.add(move("phone_done", "result", "부분 완료"));

    // when
    var result = loop(10, 60).run(7, "연락처에서 가상친구 찾아 줘");

    // then: 세 번째 같은 동작은 하지 않고 막힘 메모를 남긴다
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods().stream().filter("keyboard/input"::equals).count()).isEqualTo(PhoneTaskLoop.SAME_MOVE_LIMIT - 1);
    assertThat(observations.get(PhoneTaskLoop.SAME_MOVE_LIMIT)).contains("막힘:", "결과 목록의 항목");
  }

  @Test
  void givenTools_whenRepeatableAndStuckNote_thenOnlyScreenActionsCountAndNoteNamesTool() {
    // given / when / then
    assertThat(PhoneTaskLoop.repeatable("phone_tap")).isTrue();
    assertThat(PhoneTaskLoop.repeatable("phone_screen")).isFalse();
    assertThat(PhoneTaskLoop.repeatable("phone_done")).isFalse();
    assertThat(PhoneTaskLoop.repeatable("phone_back")).isFalse();
    assertThat(PhoneTaskLoop.stuckNote("phone_type", 3)).contains("phone_type", "3번째", "다른 길");
  }

  @Test
  void givenGoalNumberOnScreenText_whenObserving_thenNumberCheckFromTextIsGiven() {
    // given: 사진이 아니라 화면 글의 번호로 맞춰 본다
    phone(7, state("메시지", text("010-0000-0000", 200), button("보내기", 2000)));
    moves.add(move("phone_done", "result", "완료"));

    // when
    loop(5, 60).run(7, "010-0000-0000으로 문자 보내기");

    // then
    assertThat(observations.getFirst()).contains("number_check", "01000000000", "화면 글에 있음");
  }

  @Test
  void givenPausedSend_whenOwnerApprovesTwice_thenExactlyOneTapRuns() {
    // given
    var phone = phone(7, state("카카오톡", button("전송", 2000)));
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);
    var paused = loop.run(7, "답장 써 줘");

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
    var paused = loop.run(7, "답장 써 줘");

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
    var paused = loop.run(7, "답장 써 줘");
    phone.answer("state", params -> state("카카오톡", button("다른 버튼", 900)));

    // when
    var result = loop.approve(7, paused.pendingId());

    // then
    assertThat(result.status()).isEqualTo(Status.FAILED);
    assertThat(phone.methods()).doesNotContain("tap");
  }

  @Test
  void givenOwnerApprovesFromCodiScreen_whenApproving_thenReopensPausedAppAndTaps() {
    // given: 쿠팡에서 멈췄고, 원장이 코디 화면으로 와서 [눌러도 돼요]를 누른다(2026-12-15 실사용)
    var phone = phone(7, stateIn("com.coupang.mobile", "쿠팡", button("결제", 2000)));
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);
    var paused = loop.run(7, "결제 눌러 줘");
    var front = new String[] {PhoneTaskLoop.CODI_APP};
    phone.answer("state", params -> PhoneTaskLoop.CODI_APP.equals(front[0])
        ? stateIn(PhoneTaskLoop.CODI_APP, "코디", button("눌러도 돼요", 900))
        : stateIn("com.coupang.mobile", "쿠팡", button("결제", 2000)));
    phone.answer("app", params -> {
      front[0] = params.path("package").asText();
      return "\"ok\"";
    });

    // when
    var result = loop.approve(7, paused.pendingId());

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(front[0]).isEqualTo("com.coupang.mobile");
    assertThat(phone.methods().stream().filter("tap"::equals).count()).isEqualTo(1);
  }

  @Test
  void givenExpiredApproval_whenApproving_thenRefused() {
    // given
    var phone = phone(7, state("카카오톡", button("전송", 2000)));
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);
    var paused = loop.run(7, "답장 써 줘");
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
    var paused = loop.run(7, "답장 써 줘");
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
  void givenReadingTask_whenDone_thenStaysInThatAppScreen() {
    // given: 정보를 읽어 오는 일(머물 필요 없음)
    var phone = phone(7, state("GitHub", text("Pull requests", 200)));
    moves.add(move("phone_done", "result", "PR 3개"));

    // when
    var result = loop(5, 60).run(7, "GitHub PR 목록 읽어 줘");

    // then: 원장님이 보는 앱에 그대로 둔다(원장 2026-12-16 「코디 화면으로 돌아가 사용자 눈에 안 보임」)
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(launches(phone)).isEmpty();
  }

  @Test
  void givenStayTask_whenDoneWithStay_thenKeepsThatScreen() {
    // given: 영상 틀기처럼 그 화면을 계속 쓸 일
    var phone = phone(7, state("YouTube", text("재생 중", 200)));
    moves.add(move("phone_done", "result", "틀었어요", "stay", true));

    // when
    var result = loop(5, 60).run(7, "유튜브에서 영상 틀어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(launches(phone)).isEmpty();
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

  /** 두뇌가 release가 열릴 때까지 첫 걸음에서 기다린다(오래 걸리는 휴대폰 작업 재현). 열리면 끝낸다. */
  PhoneTaskLoop slowLoop(java.util.concurrent.CountDownLatch release) {
    PhoneBrain slow = (goal, observation, jpeg) -> {
      try {
        release.await(10, java.util.concurrent.TimeUnit.SECONDS);
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
      }
      return new PhoneBrain.Move("phone_done", Map.of("result", "가장 빠른 길: 52분"));
    };
    return new PhoneTaskLoop(slow, connections, access, store, screenshots, clock, 5, 600, 0);
  }

  @Test
  void givenTaskStartedInThisTurn_whenSameTurnCallsAgain_thenAttachesToItsOwnTaskInsteadOfBusy() throws Exception {
    // given: 같은 턴(origin)이 시작한 작업이 도구 기다림 안에 안 끝난다
    phone(7, state("네이버 지도", button("검색", 300)));
    var release = new java.util.concurrent.CountDownLatch(1);
    var loop = slowLoop(release);
    var posted = new ArrayList<PhoneTaskRunner.Result>();
    var first = loop.start(7, "경찰병원에서 서울대 가는 길", "turn-1", Duration.ofMillis(200), posted::add);
    // when: 같은 턴이 (도구 호출이 끊겨) 다시 부른다
    var again = loop.start(7, "경찰병원에서 서울대 가는 길", "turn-1", Duration.ofMillis(200), posted::add);
    release.countDown();
    var third = loop.start(7, "경찰병원에서 서울대 가는 길", "turn-1", Duration.ofSeconds(5), posted::add);
    // then: 실패(BUSY)가 아니라 자기 작업의 진행 상황, 그리고 끝난 결과
    assertThat(first.status()).isEqualTo(Status.RUNNING);
    assertThat(first.summary()).contains("「경찰병원에서 서울대 가는 길」", "끝나면 결과를 이 대화에 올려 드려요");
    assertThat(again.status()).isEqualTo(Status.RUNNING);
    assertThat(third.status()).isEqualTo(Status.DONE);
    assertThat(third.summary()).contains("52분");
    // then: 기다린 호출이 결과를 받았으니 대화에 따로 올리지 않는다
    Thread.sleep(100);
    assertThat(posted).isEmpty();
    assertThat(loop.snapshot(7).runningGoal()).isNull();
  }

  @Test
  void givenToolWaitEnded_whenTaskFinishesWithNobodyWaiting_thenResultIsPostedOnceAndLockReleased() throws Exception {
    // given: 도구 호출은 RUNNING으로 돌아갔고 턴이 끝났다(작업은 멈추지 않는다)
    phone(7, state("네이버 지도", button("검색", 300)));
    var release = new java.util.concurrent.CountDownLatch(1);
    var loop = slowLoop(release);
    var posted = new java.util.concurrent.LinkedBlockingQueue<PhoneTaskRunner.Result>();
    var first = loop.start(7, "경찰병원에서 서울대 가는 길", "turn-1", Duration.ofMillis(100), posted::add);
    assertThat(first.status()).isEqualTo(Status.RUNNING);
    assertThat(loop.snapshot(7).runningGoal()).isEqualTo("경찰병원에서 서울대 가는 길");
    // when
    release.countDown();
    var late = posted.poll(5, java.util.concurrent.TimeUnit.SECONDS);
    // then
    assertThat(late).isNotNull();
    assertThat(late.status()).isEqualTo(Status.DONE);
    assertThat(late.summary()).contains("52분");
    Thread.sleep(100);
    assertThat(posted).isEmpty();
    assertThat(loop.snapshot(7).runningGoal()).isNull();
  }

  @Test
  void givenAnotherTurnsTaskRunning_whenNewTurnCalls_thenWaitsThenBusyWithLiveProgress() {
    // given
    phone(7, state("네이버 지도", button("검색", 300)));
    var release = new java.util.concurrent.CountDownLatch(1);
    var loop = slowLoop(release);
    loop.start(7, "경찰병원에서 서울대 가는 길", "turn-1", Duration.ofMillis(100), r -> {});
    try {
      // when
      var other = loop.start(7, "견적서 찾아 줘", "turn-2", Duration.ofMillis(100), r -> {});
      // then
      assertThat(other.status()).isEqualTo(Status.BUSY);
      assertThat(other.summary()).contains("「경찰병원에서 서울대 가는 길」", "1걸음째", "결과가 대화에 올라와요");
    } finally {
      release.countDown();
    }
  }

  @Test
  void givenHelperAccessibilityOff_whenRunningTask_thenClearMessageAndTurnOnCardResumesGoal() {
    // given: 연결은 돼 있지만 휴대폰의 코디 도우미 접근성이 꺼져 있다(도우미가 state를 거절)
    access.issue(7, true);
    connections.open(7, new FakePortal().attach(connections, 7)
        .answer("state", params -> "!Accessibility Service not ready. Only version, ... are available."));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "카톡 열어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.FAILED);
    assertThat(result.summary()).contains("화면 조작 권한", "[켜기]", "사용 중");
    assertThat(loop.snapshot(7).accessibilityOff()).isTrue();
    assertThat(access.takeNeeded(7)).isTrue();
    assertThat(access.takeResume(7)).isEqualTo("카톡 열어 줘");
  }

  @Test
  void givenDeepLink_whenBrainOpensIt_thenPortalGetsDeepLinkAndUnsafeSchemesAreRefused() {
    // given
    var phone = phone(7, state("홈", button("설정", 300)));
    moves.add(move("phone_open_link", "url", "intent://scan/#Intent;scheme=zxing;end"));
    moves.add(move("phone_open_link", "url", "nmap://search?query=%EC%84%9C%EC%9A%B8%EB%8C%80&appname=kr.co.feel2real.codi"));
    moves.add(move("phone_done", "result", "열었어요"));
    // when
    var result = loop(5, 60).run(7, "네이버 지도에서 서울대 찾기");
    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    var links = phone.sent.stream().filter(n -> "app/deep-link".equals(n.path("method").asText())).toList();
    assertThat(links).singleElement().satisfies(n ->
        assertThat(n.path("params").path("deepLink").asText()).startsWith("nmap://search"));
    assertThat(observations.get(1)).contains("열 수 없는 주소");
    assertThat(observations.get(2)).contains("주소로 열었음", "\"step\":\"3/5\"");
    assertThat(PhoneTaskLoop.openableLink("https://map.naver.com")).isTrue();
    assertThat(PhoneTaskLoop.openableLink("file:///sdcard/a.pdf")).isFalse();
    assertThat(PhoneTaskLoop.openableLink("javascript:alert(1)")).isFalse();
    assertThat(PhoneTaskLoop.openableLink("없는주소")).isFalse();
  }

  @Test
  void givenMapAndBasicAppLinks_whenCheckingOpenable_thenOfficialSchemesOpenAndUnsafeOnesStayRefused() {
    // given
    var open = java.util.List.of(
        "nmap://route/public?slat=37.49&slng=127.12&sname=%EA%B2%BD%EC%B0%B0%EB%B3%91%EC%9B%90&dlat=37.46&dlng=126.95&dname=%EC%84%9C%EC%9A%B8%EB%8C%80&appname=kr.co.feel2real.codi",
        "nmap://route/car?dlat=37.46&dlng=126.95&appname=kr.co.feel2real.codi",
        "kakaomap://route?sp=37.49,127.12&ep=37.46,126.95&by=PUBLICTRANSIT",
        "kakaomap://search?q=%EC%84%9C%EC%9A%B8%EB%8C%80&p=37.46,126.95",
        "tel:01000000000", "sms:01000000000?body=hi", "geo:37.46,126.95?q=cafe");
    var refused = java.util.List.of("intent://x#Intent;end", "content://a/b", "data:text/html,x",
        "android-app://com.x", "package:com.x");
    // when / then
    assertThat(open).allMatch(PhoneTaskLoop::openableLink);
    assertThat(refused).noneMatch(PhoneTaskLoop::openableLink);
  }

  @Test
  void givenModelPlanningOff_whenLegacyTaskStarts_thenNoModelAndNoPhoneCommand() {
    // given
    var phone = phone(7, state("홈", button("검색", 300)));
    var loop = loop(5, 60);
    org.springframework.test.util.ReflectionTestUtils.setField(loop, "modelPlanningEnabled", false);

    // when
    var stopped = loop.run(7, "검색 버튼 눌러 줘");

    // then
    assertThat(stopped.status()).isEqualTo(Status.OFF);
    assertThat(phone.methods()).isEmpty();
    assertThat(observations).isEmpty();
  }

  @Test
  void givenModelPlanningOff_whenStaffSpeaks_thenRunsUpToDailyLimitAndOthersAreToldPlainly() {
    // given
    phone(7, state("홈", button("검색", 300)));
    var loop = loop(5, 60);
    org.springframework.test.util.ReflectionTestUtils.setField(loop, "modelPlanningEnabled", false);

    // when
    var other = loop.start(7, "검색 버튼 눌러 줘", "floating-1", null, null);
    int before = observations.size();
    org.springframework.test.util.ReflectionTestUtils.setField(loop, "spokenDailyLimit", 1);
    var staff = loop.start(7, "검색 버튼 눌러 줘", PhoneTaskRunner.SPOKEN + "1", null, null);
    int used = observations.size();
    var over = loop.start(7, "검색 버튼 눌러 줘", PhoneTaskRunner.SPOKEN + "2", null, null);

    // then
    assertThat(other.status()).isEqualTo(Status.OFF);
    assertThat(other.summary()).doesNotContain("모델").doesNotContain("도구");
    assertThat(before).isZero();
    assertThat(staff.status()).isNotEqualTo(Status.OFF);
    assertThat(used).isPositive();
    assertThat(over.status()).isEqualTo(Status.OFF);
    assertThat(over.summary()).contains("1번을 다 썼어요");
    assertThat(observations).hasSize(used);
  }

  @Test
  void givenButtonUnderAnother_whenDirectTap_thenDoesNotPressAndSaysCovered() {
    // given: 목록 줄 위에 아래 메뉴가 통째로 겹침
    var menu = button("공유됨", 290).replace("\"left\":100", "\"left\":0").replace("\"bottom\":390", "\"bottom\":500");
    var phone = phone(7, state("드라이브", button("폴더", 300), menu));
    var loop = loop(5, 60);

    // when
    var read = loop.directStep(7, "gemini", null, null, "screen", "", false);
    int folder = read.targets().stream().filter(t -> t.label().equals("폴더")).findFirst().orElseThrow().node();
    var tapped = loop.directStep(7, "gemini", read.screenId(), folder, "tap", "", false);

    // then
    assertThat(tapped.outcome()).isEqualTo("COVERED");
    assertThat(tapped.screenId()).isNotNull();
    assertThat(phone.methods()).doesNotContain("tap");
  }

  @Test
  void givenExternalAgentSelectsNode_whenDirectStepRuns_thenTapsOnceReturnsFreshScreenAndNeverCallsBrain() {
    // given
    var front = new String[] {state("홈", button("검색", 300))};
    var phone = phone(7, front[0]).answer("state", params -> front[0]).answer("tap", params -> {
      front[0] = state("검색", button("도움말", 300));
      return "\"ok\"";
    });
    var loop = loop(5, 60);
    org.springframework.test.util.ReflectionTestUtils.setField(loop, "modelPlanningEnabled", false);

    // when
    var read = loop.directStep(7, "gemini", null, null, "screen", "", false);
    int node = read.targets().getFirst().node();
    var tapped = loop.directStep(7, "gemini", read.screenId(), node, "tap", "", true);
    var replay = loop.directStep(7, "gemini", read.screenId(), node, "tap", "", false);

    // then
    assertThat(read.screen().screenshot()).isNull();
    assertThat(read.targets().getFirst().label()).isEqualTo("검색");
    assertThat(tapped.outcome()).isEqualTo("TAPPED");
    assertThat(tapped.screen().lines()).contains("[버튼] 도움말");
    assertThat(tapped.screen().screenshot()).isNotNull();
    assertThat(tapped.screenId()).isNotEqualTo(read.screenId());
    assertThat(replay.outcome()).isEqualTo("STALE");
    assertThat(phone.methods()).containsExactly("state", "state", "tap", "state", "screenshot", "state");
    assertThat(observations).isEmpty();
    assertThat(store.screens).isEmpty();
  }

  @Test
  void givenBrowserGrant_whenFrontAppOutsideScope_thenNoForeignTextOrTapOrModelCall() {
    var phone = phone(7, stateIn("com.kakao.talk", "비공개", button("숨겨진 대화", 300)));
    var loop = loop(5, 60);
    var allowed = Set.of("com.sec.android.app.popupcalculator");
    var read = loop.scopedDirectStep(7, "web-phone:42", null, null, "screen", "", allowed);
    var tap = loop.scopedDirectStep(7, "web-phone:42", read.screenId(), 1, "tap", "", allowed);
    assertThat(read.outcome()).isEqualTo("OUTSIDE_SCOPE");
    assertThat(read.screen().lines()).isEmpty();
    assertThat(read.screen().app()).isEmpty();
    assertThat(read.screen().title()).isEmpty();
    assertThat(read.targets()).isEmpty();
    assertThat(tap.targets()).isEmpty();
    assertThat(phone.methods()).containsExactly("state", "state");
    assertThat(observations).isEmpty();
  }

  @Test
  void givenMemberPickedApps_whenAssistantMoves_thenOnlyPickedAppsAndNeverSend() {
    // given: 회원은 계산기와 메시지 앱만 골랐다
    var opened = new java.util.concurrent.atomic.AtomicReference<>("com.kakao.talk");
    var chat = "com.example.chat";
    var phone = phone(7, "").answer("state", params -> chat.equals(opened.get())
        ? stateIn(chat, "대화", button("친구 목록", 300), button("보내기", 900), button("결제하기", 1200))
        : stateIn(opened.get(), "비공개", button("숨겨진 대화", 300)))
        .answer("packages", params -> "[{\"packageName\":\"" + chat + "\",\"label\":\"메시지\"}]")
        .answer("app", params -> {
          opened.set(chat);
          return "\"ok\"";
        });
    var loop = loop(5, 60);
    var apps = Map.of(chat, "메시지");

    // when
    var hidden = loop.memberDirectStep(7, "muse", null, null, "screen", "", apps);
    var other = loop.memberDirectStep(7, "muse", hidden.screenId(), null, "open_app", "카카오톡", apps);
    var open = loop.memberDirectStep(7, "muse", hidden.screenId(), null, "open_app", "메시지", apps);
    var send = loop.memberDirectStep(7, "muse", open.screenId(), 2, "tap", "", apps);
    var link = loop.memberDirectStep(7, "muse", send.screenId(), null, "open_link", "https://example.com", apps);

    // then
    assertThat(hidden.outcome()).isEqualTo("OUTSIDE_SCOPE");
    assertThat(hidden.screen().lines()).isEmpty();
    assertThat(hidden.screen().summary()).contains("고른 앱");
    assertThat(other.outcome()).isEqualTo("NOT_ALLOWED");
    assertThat(open.outcome()).isEqualTo("ACTED");
    assertThat(open.targets()).extracting(PhoneTaskRunner.TapTarget::label).containsExactly("친구 목록");
    assertThat(send.outcome()).isEqualTo("HUMAN_REQUIRED");
    assertThat(link.outcome()).isEqualTo("NOT_ALLOWED");
    assertThat(phone.methods()).doesNotContain("tap", "button/send_approved", "screenshot");
  }

  @Test
  void givenMemberTurnedOff_whenAssistantCalls_thenPhoneIsNotAsked() {
    // given
    var phone = phone(7, stateIn("com.example.chat", "대화", button("목록", 300)));
    // when
    var step = loop(5, 60).memberDirectStep(7, "muse", null, null, "screen", "", Map.of());
    // then
    assertThat(step.outcome()).isEqualTo("UNAVAILABLE");
    assertThat(phone.methods()).isEmpty();
  }

  @Test
  void givenConnectedPhone_whenListingApps_thenNamesByPackageAndEmptyWhenOffline() {
    // given
    phone(7, "").answer("packages", params -> "[{\"packageName\":\"a.b\",\"label\":\"지도\"},{\"packageName\":\"\",\"label\":\"빈 것\"}]");
    // when / then
    assertThat(loop(5, 60).installedApps(7)).isEqualTo(Map.of("a.b", "지도"));
    assertThat(loop(5, 60).installedApps(99)).isEmpty();
  }

  @Test
  void givenChatKeepsChangingInFront_whenBrowserGrantOpensApprovedApp_thenAppOpensAndButtonsShow() {
    // given: 비서 대화창(승인 앱 밖)의 글이 읽을 때마다 바뀐다(2026-12-22 버드 #2198·#2204)
    var pkg = "com.sec.android.app.popupcalculator";
    var opened = new boolean[1];
    var reads = new int[1];
    var phone = phone(7, "").answer("state", params -> opened[0]
        ? stateIn(pkg, "계산기", button("1", 300))
        : stateIn("com.nhn.android.search", "네이버", text("답 쓰는 중 " + reads[0]++, 300)))
        .answer("packages", params -> "[{\"packageName\":\"" + pkg + "\",\"label\":\"계산기\"}]")
        .answer("app", params -> {
          opened[0] = true;
          return "\"ok\"";
        });
    var loop = loop(5, 60);
    var read = loop.scopedDirectStep(7, "web-phone:42", null, null, "screen", "", Set.of(pkg));

    // when
    var result = loop.scopedDirectStep(7, "web-phone:42", read.screenId(), null, "open_app", pkg, Set.of(pkg));

    // then
    assertThat(read.outcome()).isEqualTo("OUTSIDE_SCOPE");
    assertThat(phone.methods()).contains("app");
    assertThat(result.outcome()).isEqualTo("ACTED");
    assertThat(result.targets()).extracting(PhoneTaskRunner.TapTarget::label).contains("1");
  }

  @Test
  void givenAppOpensSlowlyAndAnotherAssistantReadMeanwhile_whenOpening_thenWaitsForApprovedApp() {
    // given: 앱이 세 번째 읽기에야 앞에 뜨고, 그 사이 다른 비서가 화면을 읽었다
    var pkg = "com.sec.android.app.popupcalculator";
    var after = new int[] {-1};
    var phone = phone(7, "").answer("state", params -> after[0] >= 0 && after[0]++ >= 2
        ? stateIn(pkg, "계산기", button("1", 300)) : stateIn("com.nhn.android.search", "네이버", text("대화", 300)))
        .answer("packages", params -> "[{\"packageName\":\"" + pkg + "\",\"label\":\"계산기\"}]")
        .answer("app", params -> {
          after[0] = 0;
          return "\"ok\"";
        });
    var loop = loop(5, 60);
    var read = loop.scopedDirectStep(7, "web-phone:42", null, null, "screen", "", Set.of(pkg));
    loop.directStep(7, "muse", null, null, "screen", "", false);

    // when
    var result = loop.scopedDirectStep(7, "web-phone:42", read.screenId(), null, "open_app", pkg, Set.of(pkg));

    // then
    assertThat(result.outcome()).isEqualTo("ACTED");
    assertThat(result.screen().packageName()).isEqualTo(pkg);
    assertThat(phone.methods().stream().filter("app"::equals)).hasSize(1);
  }

  @Test
  void givenScopeHidden_whenExplaining_thenReasonAndNextStepDiffer() {
    // given / when / then: 막힌 이유마다 다른 안내
    assertThat(PhoneTaskLoop.outsideScope(false, "screen", "READY")).contains("오류가 아닙니다", "승인된 앱 열기");
    assertThat(PhoneTaskLoop.outsideScope(false, "open_app", "ACTED")).contains("아직 앞에 보이지");
    assertThat(PhoneTaskLoop.outsideScope(false, "open_app", "TARGET_UNAVAILABLE")).contains("찾지 못해");
    assertThat(PhoneTaskLoop.outsideScope(false, "open_app", "STALE")).contains("열지 않았어요");
    assertThat(PhoneTaskLoop.outsideScope(true, "screen", "READY")).contains("직접 처리");
  }

  @Test
  void givenScreenTextKeepsChanging_whenAssistantMoves_thenGlobalActionsRunButTapStaysStale() {
    // given: 시세처럼 읽을 때마다 글이 바뀌는 화면
    var reads = new int[1];
    var phone = phone(7, "").answer("state", params ->
        stateIn("com.example.stock", "시세", text("현재가 " + reads[0]++, 200), button("차트", 300)));
    var loop = loop(5, 60);

    // when / then: 앞 화면을 누르지 않는 이동은 실행
    for (String move : List.of("recents", "split_screen", "quick_settings", "notifications", "home")) {
      var read = loop.directStep(7, "muse", null, null, "screen", "", false);
      assertThat(loop.directStep(7, "muse", read.screenId(), null, move, "", false).outcome()).as(move).isEqualTo("ACTED");
    }
    assertThat(phone.methods().stream().filter("global"::equals)).hasSize(5);
    // 단추 누르기는 화면이 달라지면 여전히 누르지 않는다
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    var chart = read.targets().stream().filter(t -> t.label().equals("차트")).findFirst().orElseThrow();
    assertThat(loop.directStep(7, "muse", read.screenId(), chart.node(), "tap", "", false).outcome()).isEqualTo("STALE");
    assertThat(phone.methods()).doesNotContain("tap");
  }

  @Test
  void givenStockOrderButtons_whenAssistantReads_thenOrderButtonsAreNotOffered() {
    // given
    phone(7, stateIn("com.example.stock", "현재가", button("차트", 300), button("매수", 900), button("현금매도", 1200)));

    // when
    var read = loop(5, 60).directStep(7, "muse", null, null, "screen", "", false);

    // then
    assertThat(read.targets()).extracting(PhoneTaskRunner.TapTarget::label).contains("차트").doesNotContain("매수", "현금매도");
  }

  @Test
  void givenLateSuggestionShiftsNumbers_whenTappingSameButton_thenTapsThatButton() {
    // given: 계산기를 연 뒤 「12+34」 붙여넣기 제안이 늦게 떠서 버튼 번호가 하나씩 밀린다(2026-12-22 버드 실사용)
    String calculator = "com.sec.android.app.popupcalculator";
    var chip = new java.util.concurrent.atomic.AtomicBoolean();
    var phone = phone(7, "").answer("state", params -> chip.get()
        ? stateIn(calculator, "계산기", button("12+34", 100), button("C", 500), button("7", 800))
        : stateIn(calculator, "계산기", button("C", 500), button("7", 800)));
    var loop = loop(5, 60);
    var packages = java.util.Set.of(calculator);
    var read = loop.scopedDirectStep(7, "bird", null, null, "screen", "", packages);
    var clear = read.targets().stream().filter(t -> t.label().equals("C")).findFirst().orElseThrow();
    chip.set(true);

    // when
    var tapped = loop.scopedDirectStep(7, "bird", read.screenId(), clear.node(), "tap", "", packages);

    // then: 번호가 아니라 보았던 그 버튼(같은 글·같은 자리)을 한 번 누른다
    assertThat(tapped.outcome()).isEqualTo("TAPPED");
    assertThat(phone.methods().stream().filter("tap"::equals)).hasSize(1);
    var shifted = tapped.targets().stream().filter(t -> t.label().equals("C")).findFirst().orElseThrow();
    assertThat(shifted.node()).isNotEqualTo(clear.node());
  }

  @Test
  void givenLiveQuotesInTitle_whenTappingUnchangedName_thenTapsButOtherTitleStaysStale() {
    // given: 시세 목록을 모은 글이 제목으로 읽혀 장중에 숫자만 계속 바뀐다(2026-12-22 하나증권 실사용)
    var title = new java.util.concurrent.atomic.AtomicReference<>("위메이드 38,683 16,620 5 130 0.78% 애플 785 342.40");
    var phone = phone(7, "").answer("state", params ->
        stateIn("com.example.stock", "증권", text(title.get(), 60), button("위메이드", 300)));
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    int name = read.targets().stream().filter(t -> t.label().equals("위메이드")).findFirst().orElseThrow().node();
    title.set("위메이드 39,102 16,590 5 160 0.96% 애플 789 342.37");

    // when
    var tapped = loop.directStep(7, "muse", read.screenId(), name, "tap", "", false);

    // then
    assertThat(tapped.outcome()).isEqualTo("TAPPED");
    // 이름이 바뀐 제목, 숫자가 조금 든 제목(1반 → 2반 대화방)은 다른 화면으로 본다
    for (String[] change : new String[][] {{"위메이드 38,683 16,620 5 130 0.78%", "넷마블 38,683 16,620 5 130 0.78%"}, {"1반", "2반"}}) {
      title.set(change[0]);
      var before = loop.directStep(7, "muse", null, null, "screen", "", false);
      title.set(change[1]);
      assertThat(loop.directStep(7, "muse", before.screenId(), name, "tap", "", false).outcome()).as(change[1]).isEqualTo("STALE");
    }
    assertThat(phone.methods().stream().filter("tap"::equals)).hasSize(1);
  }

  @Test
  void givenRotatingWeatherAndAds_whenTappingUnchangedSearch_thenTapsUnlessScreenReallyChanged() {
    // given: 날씨·광고 글이 제목으로 읽혀 계속 바뀌는 네이버 첫 화면(2026-12-22 폴드6 비교 시험)
    String weather = "흐림 5.6도 서울 미세 보통 초미세 보통 광고 파인 주얼리 꼬메뜨 샤넬 네이버 버드 등장 친구 초대";
    var title = new java.util.concurrent.atomic.AtomicReference<>(weather);
    var gone = new java.util.concurrent.atomic.AtomicBoolean();
    var phone = phone(7, "").answer("state", params -> gone.get()
        ? stateIn("com.example.portal", "포털", text(title.get(), 60), button("검색어 입력", 300))
        : stateIn("com.example.portal", "포털", text(title.get(), 60), button("검색어 입력", 300), button("알림", 400),
            button("메뉴", 500), button("홈", 600), button("클립", 700), button("마이", 800)));
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    int search = read.targets().stream().filter(t -> t.label().equals("검색어 입력")).findFirst().orElseThrow().node();
    title.set(weather.replace("흐림 5.6도 서울", "맑음 5.7도 강릉"));

    // when
    var tapped = loop.directStep(7, "muse", read.screenId(), search, "tap", "", false);
    title.set(weather.replace("흐림 5.6도 서울", "비 3도 춘천"));
    gone.set(true); // 다른 단추가 대부분 사라짐 = 다른 화면
    var changed = loop.directStep(7, "muse", tapped.screenId(), search, "tap", "", false);

    // then
    assertThat(tapped.outcome()).isEqualTo("TAPPED");
    assertThat(changed.outcome()).isEqualTo("STALE");
    assertThat(phone.methods().stream().filter("tap"::equals)).hasSize(1);
  }

  @Test
  void givenAppNameWithDifferentSpacing_whenOpening_thenFindsTheApp() {
    // given
    var phone = phone(7, stateIn("com.example.home", "홈", button("앱", 300)))
        .answer("packages", params -> "[{\"packageName\":\"com.nhn.android.nmap\",\"label\":\"네이버지도\"},"
            + "{\"packageName\":\"com.nhn.android.search\",\"label\":\"NAVER\"}]");
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    // when
    var opened = loop.directStep(7, "muse", read.screenId(), null, "open_app", "네이버 지도", false);
    // then
    assertThat(opened.outcome()).isEqualTo("ACTED");
    assertThat(phone.methods()).contains("app");
    assertThat(PhoneTaskLoop.appName(" 네이버 지도 ")).isEqualTo(PhoneTaskLoop.appName("네이버지도"));
    assertThat(PhoneTaskLoop.appName("네이버")).isEqualTo(PhoneTaskLoop.appName("NAVER")).isNotEqualTo(PhoneTaskLoop.appName("네이버지도"));
    assertThat(PhoneTaskLoop.appName("뮤즈")).isEqualTo(PhoneTaskLoop.appName("Muse"));
  }

  @Test
  void givenTwoNamesDifferingOnlyBySpaces_whenOpeningExactName_thenOpensThatOne() {
    // given
    var opened = new java.util.ArrayList<String>();
    phone(7, stateIn("com.example.home", "홈", button("앱", 300)))
        .answer("packages", params -> "[{\"packageName\":\"com.a.spaced\",\"label\":\"네이버 지도\"},"
            + "{\"packageName\":\"com.b.joined\",\"label\":\"네이버지도\"}]")
        .answer("app", params -> {
          opened.add(params.toString());
          return "\"ok\"";
        });
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    // when
    var result = loop.directStep(7, "muse", read.screenId(), null, "open_app", "네이버지도", false);
    // then
    assertThat(result.outcome()).isEqualTo("ACTED");
    assertThat(opened).singleElement().asString().contains("com.b.joined");
  }

  @Test
  void givenButtonMovedOrGone_whenTapping_thenStaysStale() {
    // given
    var moved = new java.util.concurrent.atomic.AtomicBoolean();
    var phone = phone(7, "").answer("state", params -> stateIn("com.example.app", "화면", button("C", moved.get() ? 700 : 500)));
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    int node = read.targets().getFirst().node();
    moved.set(true);

    // when
    var result = loop.directStep(7, "muse", read.screenId(), node, "tap", "", false);

    // then
    assertThat(result.outcome()).isEqualTo("STALE");
    assertThat(phone.methods()).doesNotContain("tap");
  }

  @Test
  void givenBrowserGrantAndCalculator_whenTappingFreshNode_thenRealTapWithoutModelOrImage() {
    var pkg = "com.sec.android.app.popupcalculator";
    var front = new String[] {stateIn(pkg, "계산기", button("1", 300))};
    var phone = phone(7, front[0]).answer("state", params -> front[0]).answer("tap", params -> {
      front[0] = stateIn(pkg, "계산기", text("1", 300), button("2", 600));
      return "\"ok\"";
    });
    var loop = loop(5, 60);
    var read = loop.scopedDirectStep(7, "web-phone:42", null, null, "screen", "", Set.of(pkg));
    var tapped = loop.scopedDirectStep(7, "web-phone:42", read.screenId(),
        read.targets().getFirst().node(), "tap", "", Set.of(pkg));
    assertThat(tapped.outcome()).isEqualTo("TAPPED");
    assertThat(tapped.screen().lines()).contains("1");
    assertThat(tapped.screen().screenshot()).isNull();
    assertThat(phone.methods()).containsExactly("state", "state", "tap", "state");
    assertThat(observations).isEmpty();
  }

  @Test
  void givenExternalAgentChoosesBack_whenDirectStepRuns_thenOneGlobalCommandAndNoBrain() {
    // given
    var phone = phone(7, state("앱", button("검색", 300))).answer("global", params -> "\"ok\"");
    var loop = loop(5, 60);
    var read = loop.directStep(7, "gemini", null, null, "screen", "", false);

    // when
    var result = loop.directStep(7, "gemini", read.screenId(), null, "back", "", false);

    // then
    assertThat(result.outcome()).isEqualTo("ACTED");
    assertThat(phone.methods()).containsExactly("state", "state", "global", "state");
    assertThat(observations).isEmpty();
  }

  @Test
  void givenOwnerPausedSharing_whenExternalAgentReads_thenSharePausedAndNothingPressed() {
    // given: 사용자가 코디 앱 알림에서 화면 공유를 멈췄다
    var phone = phone(7, state("앱", button("검색", 300))).answer("state", params -> {
      throw new PhonePortalConnections.Refused("share_paused");
    });
    var loop = loop(5, 60);

    // when
    var result = loop.directStep(7, "gemini", null, null, "screen", "", true);

    // then
    assertThat(result.outcome()).isEqualTo("SHARE_PAUSED");
    assertThat(result.screen().summary()).contains("다시 공유");
    assertThat(result.targets()).isEmpty();
    assertThat(phone.methods()).containsExactly("state");
    assertThat(observations).isEmpty();
  }

  @Test
  void givenPriorScreenChangesOrGrantDiffers_whenExternalAgentTaps_thenNoTapOrModelCall() {
    // given
    var front = new String[] {state("홈", button("검색", 300))};
    var phone = phone(7, front[0]).answer("state", params -> front[0]);
    var loop = loop(5, 60);
    var read = loop.directStep(7, "gemini", null, null, "screen", "", false);
    int node = read.targets().getFirst().node();

    // when
    var wrongGrant = loop.directStep(7, "muse", read.screenId(), node, "tap", "", false);
    var fresh = loop.directStep(7, "gemini", null, null, "screen", "", false);
    front[0] = state("홈", button("메뉴", 300));
    var changed = loop.directStep(7, "gemini", fresh.screenId(), node, "tap", "", false);

    // then
    assertThat(wrongGrant.outcome()).isEqualTo("STALE");
    assertThat(changed.outcome()).isEqualTo("STALE");
    assertThat(changed.screen().lines()).contains("[버튼] 메뉴");
    assertThat(phone.methods()).doesNotContain("tap");
    assertThat(observations).isEmpty();
  }

  @Test
  void givenAgentChoosesASingleEditableField_whenTyping_thenOnlyInputRunsAndNoModel() {
    // given
    var search = node("android.widget.EditText", "", "검색어 입력", "", 300, true, true, false);
    var current = state("검색", search).replace("\"keyboardVisible\":false", "\"keyboardVisible\":true");
    var phone = phone(7, current).answer("keyboard/input", params -> "\"ok\"");
    var loop = loop(5, 60);
    var read = loop.directStep(7, "gemini", null, null, "screen", "", false);

    // when
    var result = loop.directStep(7, "gemini", read.screenId(), read.targets().getFirst().node(), "type", "날씨", false);

    // then
    assertThat(result.outcome()).isEqualTo("ACTED");
    assertThat(phone.methods()).containsExactly("state", "state", "keyboard/input", "state");
    assertThat(observations).isEmpty();
  }

  private static String strictState(String app, boolean keyboard, String... fields) {
    return state(app, fields).replace("\"keyboardVisible\":false", "\"strictInput\":true,\"keyboardVisible\":" + keyboard);
  }

  private static String focusedComposer(String text) {
    return node("android.view.View", text, "메시지 보내기", "com.example:id/message_input", 1700, false, false, false)
        .replace("\"isEditable\":false", "\"isEditable\":false,\"isFocusable\":true,\"supportsSetText\":true,\"isFocused\":true");
  }

  @Test
  void givenNonClickableFocusedComposer_whenTypingWithoutNode_thenOnlyInputAndFreshTextAndPicture() {
    // given: the same accessibility contract in three independent app fixtures, not physical-device validation.
    for (String app : List.of("피클", "카카오톡", "네이버")) {
      var start = strictState(app, true, focusedComposer(""), button("전송", 1800));
      var after = strictState(app, true, focusedComposer("코디 입력 시험"), button("전송", 1800));
      var current = new String[] {start};
      var phone = phone(7, start).answer("state", params -> current[0])
          .answer("keyboard/input_focused", params -> { current[0] = after; return "\"ok\""; });
      var loop = loop(5, 60);
      var read = loop.directStep(7, "muse", null, null, "screen", "", true);

      // when
      var typed = loop.directStep(7, "muse", read.screenId(), null, "type", "코디 입력 시험", true);

      // then
      assertThat(read.targets()).anyMatch(t -> t.editable() && t.focused() && t.label().equals("메시지 보내기"));
      assertThat(typed.outcome()).isEqualTo("ACTED");
      assertThat(typed.screen().lines()).anyMatch(line -> line.contains("코디 입력 시험"));
      assertThat(typed.screen().screenshot()).isNotNull();
      assertThat(phone.methods()).contains("keyboard/input_focused").doesNotContain("tap", "button/send_approved", "keyboard/enter");
    }
    assertThat(observations).isEmpty();
  }

  @Test
  void givenTitleAndBodyInputs_whenTypingWithNumber_thenTypesOnlyIntoTheFocusedChosenField() {
    // given: 블로그 글쓰기처럼 입력칸이 둘이고 커서는 제목 칸에 있다
    var title = focusedComposer("").replace("1700", "300").replace("1800", "400");
    var body = focusedComposer("").replace("\"isFocused\":true", "\"isFocused\":false");
    var phone = phone(7, strictState("네이버 블로그", true, title, body));
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    int titleNode = read.targets().stream().filter(t -> t.editable() && t.focused()).findFirst().orElseThrow().node();
    int bodyNode = read.targets().stream().filter(t -> t.editable() && !t.focused()).findFirst().orElseThrow().node();

    // when
    var wrong = loop.directStep(7, "muse", read.screenId(), bodyNode, "type", "본문", false);
    boolean typedWrong = phone.methods().contains("keyboard/input_focused");
    var typed = loop.directStep(7, "muse", wrong.screenId(), titleNode, "type", "제목", false);

    // then
    assertThat(wrong.outcome()).isEqualTo("node_required");
    assertThat(typedWrong).isFalse();
    assertThat(typed.outcome()).isEqualTo("ACTED");
    assertThat(phone.methods()).contains("keyboard/input_focused").doesNotContain("keyboard/input", "tap");
  }

  @Test
  void givenKeyboardRisesAfterRead_whenTyping_thenTypesAndRetriesOnceButOtherRoomStaysStale() {
    // given: 검색칸을 누른 직후 읽고, 그 사이 키보드만 올라온다(2026-12-22 네이버·네이버지도 실사용)
    var current = new String[] {strictState("네이버", false, focusedComposer(""))};
    var tries = new java.util.concurrent.atomic.AtomicInteger();
    var phone = phone(7, current[0]).answer("state", params -> current[0])
        .answer("keyboard/input_focused", params -> tries.getAndIncrement() == 0 ? "!no_focused_input" : "\"ok\"");
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    current[0] = strictState("네이버", true, focusedComposer(""));

    // when
    var typed = loop.directStep(7, "muse", read.screenId(), null, "type", "서울 날씨", false);

    // then: 첫 거절 뒤 한 번만 더 보낸다
    assertThat(typed.outcome()).isEqualTo("ACTED");
    assertThat(tries.get()).isEqualTo(2);
    // 키보드가 올라오는 사이 다른 대화방으로 바뀌었으면 넣지 않는다
    current[0] = strictState("네이버", false, text("김 선생님", 60), focusedComposer(""));
    var room = loop.directStep(7, "muse", null, null, "screen", "", false);
    current[0] = strictState("네이버", true, text("박 선생님", 60), focusedComposer(""));
    assertThat(loop.directStep(7, "muse", room.screenId(), null, "type", "안녕", false).outcome()).isEqualTo("STALE");
    assertThat(tries.get()).isEqualTo(2);
    assertThat(phone.methods()).doesNotContain("tap", "keyboard/enter");
  }

  @Test
  void givenGeminiHomeStillSettling_whenTypingOnce_thenSameFieldIsFoundButChangedDraftStaysStale() {
    // given: 읽은 뒤 단추가 늦게 뜨고 안내 글이 바뀌어 번호가 밀린다(2026-12-23 제미나이 첫 화면). 읽을 때는 같은 칸이 두 번 잡혔다
    var first = strictState("Google", true, text("사이드바 열기", 60), focusedComposer(""), focusedComposer(""));
    var later = strictState("Google", true, text("사이드바 열기", 60), button("태스크", 1500),
        focusedComposer("").replace("메시지 보내기", "더 많은 기능을 보려면 @을 입력하세요."));
    var written = strictState("Google", true, text("사이드바 열기", 60), button("태스크", 1500), focusedComposer("사람이 쓴 글"));
    var current = new String[] {first};
    var phone = phone(7, first).answer("state", params -> current[0]).answer("keyboard/input_focused", params -> "\"ok\"");
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    int seen = read.targets().stream().filter(t -> t.editable()).findFirst().orElseThrow().node();
    current[0] = later;

    // when
    var typed = loop.directStep(7, "muse", read.screenId(), seen, "type", "길 찾아 줘", false);
    long sent = phone.methods().stream().filter("keyboard/input_focused"::equals).count();
    current[0] = written;
    var overwritten = loop.directStep(7, "muse", typed.screenId(),
        typed.targets().stream().filter(t -> t.editable()).findFirst().orElseThrow().node(), "type", "다른 글", false);

    // then: 그 사이 사람이 글을 썼으면 덮어쓰지 않는다
    assertThat(typed.outcome()).isEqualTo("ACTED");
    assertThat(sent).isEqualTo(1);
    assertThat(overwritten.outcome()).isEqualTo("STALE");
    assertThat(phone.methods().stream().filter("keyboard/input_focused"::equals).count()).isEqualTo(1);
  }

  @Test
  void givenWrittenField_whenTypingEmptyText_thenPhoneClearsTheField() {
    // given
    var current = new String[] {strictState("Google", true, focusedComposer("잘못 쓴 글"))};
    var sent = new java.util.ArrayList<String>();
    phone(7, current[0]).answer("state", params -> current[0]).answer("keyboard/input_focused", params -> {
      sent.add(params.path("base64_text").asText("없음") + params.path("clear").asBoolean());
      current[0] = strictState("Google", true, focusedComposer(""));
      return "\"ok\"";
    });
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);

    // when
    var cleared = loop.directStep(7, "muse", read.screenId(), null, "type", "", false);

    // then
    assertThat(cleared.outcome()).isEqualTo("ACTED");
    assertThat(sent).containsExactly("true");
    assertThat(cleared.screen().lines()).noneMatch(line -> line.contains("잘못 쓴 글"));
  }

  @Test
  void givenRiskScreen_whenActing_thenStopsUntilUserConfirmsOnPhoneAndNewRiskStopsAgain() {
    // given
    var notices = new java.util.concurrent.atomic.AtomicInteger();
    var pressed = new java.util.concurrent.atomic.AtomicBoolean();
    String code = text("방금 받은 인증번호 6자리 알려주세요", 600);
    var state = new String[] {strictState("메시지", true, text("모르는 번호", 60), code, focusedComposer(""))};
    phone(7, state[0]).answer("state", params -> state[0])
        .answer("codi/risk", params -> { notices.incrementAndGet(); return "\"ok\""; })
        .answer("codi/risk_allowed", params -> pressed.get() ? "\"allowed\"" : "\"waiting\"");
    var loop = loop(5, 60);
    // when
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    var stopped = loop.directStep(7, "muse", read.screenId(), null, "type", "안녕", false);
    var alone = loop.directStep(7, "muse", stopped.screenId(), null, "risk_continue", "", false);
    pressed.set(true);
    var agreed = loop.directStep(7, "muse", alone.screenId(), null, "risk_continue", "", false);
    var done = loop.directStep(7, "muse", agreed.screenId(), null, "type", "안녕", false);
    state[0] = strictState("메시지", true, text("모르는 번호", 60), code, text("안전계좌로 송금해 주세요", 800), focusedComposer(""));
    var next = loop.directStep(7, "muse", null, null, "screen", "", false);
    var again = loop.directStep(7, "muse", next.screenId(), null, "type", "안녕", false);
    // then
    assertThat(read.risk()).isEqualTo(PhoneRisk.Kind.SECRET_CODE);
    assertThat(stopped.outcome()).isEqualTo("RISK_SCREEN");
    assertThat(alone.outcome()).isEqualTo("RISK_WAITING");
    assertThat(agreed.outcome()).isEqualTo("RISK_ACCEPTED");
    assertThat(done.outcome()).isEqualTo("ACTED");
    assertThat(next.risk()).isEqualTo(PhoneRisk.Kind.IMPERSONATION);
    assertThat(again.outcome()).isEqualTo("RISK_SCREEN");
    assertThat(notices.get()).isEqualTo(3); // 처음, 확인 전에 다시, 새 위험
  }

  @Test
  void givenRiskScreenAndOldApp_whenLeaving_thenHomeStillWorks() {
    // given: 옛 앱은 경고 명령을 모른다
    String state = strictState("메시지", false, text("모르는 번호", 60), text("방금 받은 인증번호 6자리 알려주세요", 600));
    phone(7, state).answer("state", params -> state).answer("codi/risk", params -> "!unknown_method codi/risk");
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    // when
    var home = loop.directStep(7, "muse", read.screenId(), null, "home", "", false);
    // then
    assertThat(read.outcome()).isEqualTo("READY");
    assertThat(home.outcome()).isEqualTo("ACTED");
  }

  @Test
  void givenRoomChangesAfterRefusedInput_whenTyping_thenDoesNotTypeAgain() {
    // given: 첫 입력이 거절된 사이 다른 대화방으로 바뀐다
    var current = new String[] {strictState("카카오톡", true, text("김 선생님", 60), focusedComposer(""))};
    var tries = new java.util.concurrent.atomic.AtomicInteger();
    phone(7, current[0]).answer("state", params -> current[0]).answer("keyboard/input_focused", params -> {
      tries.incrementAndGet();
      current[0] = strictState("카카오톡", true, text("박 선생님", 60), focusedComposer(""));
      return "!no_focused_input";
    });
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    // when
    var result = loop.directStep(7, "muse", read.screenId(), null, "type", "안녕", false);
    // then
    assertThat(result.outcome()).isEqualTo("no_focused_input");
    assertThat(tries.get()).isEqualTo(1);
  }

  @Test
  void givenAmbiguousOrUnfocusedInput_whenTyping_thenReturnsSpecificReasonAndDoesNotType() {
    // given / when / then
    var loop = loop(5, 60);
    var field = focusedComposer("");
    var cases = Map.of("node_required", strictState("피클", true, field, field.replace("1700", "1500").replace("1800", "1600")),
        "no_focused_input", strictState("피클", true, field.replace("\"isFocused\":true", "\"isFocused\":false")),
        "keyboard_not_open", strictState("피클", false, field));
    for (var entry : cases.entrySet()) {
      var phone = phone(7, entry.getValue());
      var read = loop.directStep(7, "muse", null, null, "screen", "", false);
      assertThat(loop.directStep(7, "muse", read.screenId(), null, "type", "시험", false).outcome()).isEqualTo(entry.getKey());
      assertThat(phone.methods()).doesNotContain("keyboard/input", "keyboard/input_focused", "tap");
    }
  }

  @Test
  void givenGeminiInputHints_whenAgentTapsSend_thenRecognizedAsComposer() {
    // given: 제미나이 입력칸 안내 글(2026-12-22 폴드6, 에이전트·태스크)
    for (String hint : List.of("Gemini에게 물어보세요", "태스크를 설명하세요")) {
      var state = strictState("Gemini", true, focusedComposer("코디 입력 시험").replace("메시지 보내기", hint).replace("message_input", "input"), button("보내기", 1800));
      assertThat(state).contains(hint);
      var phone = phone(7, state);
      var loop = loop(5, 60);
      var read = loop.directStep(7, "muse", null, null, "screen", "", false);
      var send = read.targets().stream().filter(PhoneTaskRunner.TapTarget::send).findFirst().orElseThrow();
      // when
      var sent = loop.directStep(7, "muse", read.screenId(), send.node(), "tap", "", false);
      // then
      assertThat(sent.outcome()).as(hint).isEqualTo("TAPPED");
      assertThat(phone.methods()).contains("button/send_approved");
    }
  }

  @Test
  void givenComposerWithoutHint_whenAgentTapsSend_thenOnlyKnownAssistantAppSends() {
    // given: 제미나이 채팅 화면은 글이 들어 있으면 안내 글이 없다
    // 마이크 단추가 없는 칸(의견 쓰기 등)이나 비서가 아닌 앱은 사람이 누른다.
    for (var entry : Map.of("Gemini", "마이크", "Gemini 의견", "닫기", "쇼핑", "마이크").entrySet()) {
      String app = entry.getKey();
      var state = strictState(app, true, focusedComposer("코디 입력 시험").replace("메시지 보내기", "").replace("message_input", "input"),
          button(entry.getValue(), 1600), button("보내기", 1800));
      var phone = phone(7, state);
      var loop = loop(5, 60);
      var read = loop.directStep(7, "muse", null, null, "screen", "", false);
      var send = read.targets().stream().filter(PhoneTaskRunner.TapTarget::send).findFirst().orElseThrow();
      // when
      var sent = loop.directStep(7, "muse", read.screenId(), send.node(), "tap", "", false);
      // then
      assertThat(sent.outcome()).as(app).isEqualTo("Gemini".equals(app) ? "TAPPED" : "HUMAN_REQUIRED");
    }
  }

  @Test
  void givenSendButton_whenAgentTaps_thenSendsOnceWithoutCard() {
    // given
    var state = strictState("피클", true, focusedComposer("코디 입력 시험"), button("메시지 보내기", 1800));
    var phone = phone(7, state);
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    var send = read.targets().stream().filter(PhoneTaskRunner.TapTarget::send).findFirst().orElseThrow();

    // when: 같은 화면 번호로 두 번 누른다
    var sent = loop.directStep(7, "muse", read.screenId(), send.node(), "tap", "", false);
    var again = loop.directStep(7, "muse", read.screenId(), send.node(), "tap", "", false);

    // then
    assertThat(sent.outcome()).isEqualTo("TAPPED");
    assertThat(again.outcome()).isEqualTo("STALE");
    assertThat(phone.methods().stream().filter("button/send_approved"::equals)).hasSize(1);
    assertThat(phone.methods()).doesNotContain("tap");
    assertThat(observations).isEmpty();
  }

  @Test
  void givenChangedDraft_whenAgentTapsSend_thenNeverSends() {
    // given
    var screen = new String[] {strictState("피클", true, focusedComposer("원래 글"), button("전송", 1800))};
    var phone = phone(7, screen[0]).answer("state", params -> screen[0]);
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    var send = read.targets().stream().filter(PhoneTaskRunner.TapTarget::send).findFirst().orElseThrow();
    screen[0] = strictState("피클", true, focusedComposer("변경된 글"), button("전송", 1800));

    // when
    var result = loop.directStep(7, "muse", read.screenId(), send.node(), "tap", "", false);

    // then
    assertThat(result.outcome()).isEqualTo("STALE");
    assertThat(phone.methods()).doesNotContain("tap", "button/send_approved");
  }

  @Test
  void givenChatRoomChanged_whenAgentTapsSend_thenNeverSends() {
    // given: 숫자만 다른 방 제목(시세 화면에서는 같은 화면으로 보는 차이)
    var screen = new String[] {strictState("카카오톡", true, node("android.widget.TextView", "상담방 1 2 3 4 5", "", "", 60, false, false, false), focusedComposer("같은 글"), button("전송", 1800))};
    var phone = phone(7, screen[0]).answer("state", params -> screen[0]);
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", false);
    var send = read.targets().stream().filter(PhoneTaskRunner.TapTarget::send).findFirst().orElseThrow();
    screen[0] = strictState("카카오톡", true, node("android.widget.TextView", "상담방 1 2 3 4 6", "", "", 60, false, false, false), focusedComposer("같은 글"), button("전송", 1800));

    // when
    var result = loop.directStep(7, "muse", read.screenId(), send.node(), "tap", "", false);

    // then
    assertThat(result.outcome()).isEqualTo("STALE");
    assertThat(phone.methods()).doesNotContain("tap", "button/send_approved");
  }

  @Test
  void givenBankScreenOrEmptyDraft_whenAgentTapsSend_thenHumanPresses() {
    for (String state : new String[] {
        strictState("은행 이체", true, focusedComposer("메모"), button("전송", 1800)),
        strictState("피클", true, focusedComposer(""), button("전송", 1800))}) {
      // given
      var phone = phone(7, state);
      var loop = loop(5, 60);
      var read = loop.directStep(7, "muse", null, null, "screen", "", false);
      var send = read.targets().stream().filter(PhoneTaskRunner.TapTarget::send).findFirst().orElseThrow();

      // when
      var result = loop.directStep(7, "muse", read.screenId(), send.node(), "tap", "", false);

      // then
      assertThat(result.outcome()).isEqualTo("HUMAN_REQUIRED");
      assertThat(phone.methods()).doesNotContain("tap", "button/send_approved");
    }
  }

  @Test
  void givenFreshPicture_whenFocusingSpot_thenOnlyVerifiedInputFocusCommand() {
    // given
    var phone = phone(7, strictState("피클", false, button("전송", 1800)));
    var loop = loop(5, 60);
    var read = loop.directStep(7, "muse", null, null, "screen", "", true);

    // when
    var step = loop.directStep(7, "muse", read.screenId(), null, "focus_spot", "300,700", false);

    // then
    assertThat(step.outcome()).isEqualTo("ACTED");
    assertThat(phone.methods()).contains("keyboard/focus_at").doesNotContain("tap", "button/send_approved");
    assertThat(observations).isEmpty();
  }

  @Test
  void givenSensitiveButton_whenDirectStepTargetsIt_thenHumanRequiredWithoutTapOrModelCall() {
    // given
    var phone = phone(7, state("앱", button("결제", 300)));
    var loop = loop(5, 60);
    var read = loop.directStep(7, "gemini", null, null, "screen", "", false);

    // when
    var result = loop.directStep(7, "gemini", read.screenId(), 1, "tap", "", false);

    // then
    assertThat(read.targets()).isEmpty();
    assertThat(result.outcome()).isEqualTo("HUMAN_REQUIRED");
    assertThat(phone.methods()).containsExactly("state", "state");
    assertThat(observations).isEmpty();
  }

  @Test
  void givenHelperConnected_whenReadingScreen_thenTextAndMaskedPhotoWithoutTapsOrStoredScreens() {
    // given
    var phone = phone(7, stateIn("com.kakao.talk", "카카오톡", text("엄마", 120), text("오늘 7시에 와", 600),
        node("android.widget.EditText", "secret99", "", "", 1800, true, true, true)));
    var loop = loop(5, 60);

    // when
    var read = loop.readScreen(7);

    // then
    assertThat(read.status()).isEqualTo(Status.DONE);
    assertThat(read.app()).isEqualTo("카카오톡");
    assertThat(read.packageName()).isEqualTo("com.kakao.talk");
    assertThat(read.title()).isEqualTo("엄마");
    assertThat(read.lines()).contains("오늘 7시에 와", "[입력칸] (비밀번호 칸)").noneMatch(l -> l.contains("secret99"));
    assertThat(read.screenshot()).isNotNull();
    assertThat(phone.methods()).containsExactly("state", "screenshot"); // 누르기·입력 없음
    assertThat(store.screens).isEmpty(); // 사진은 보관하지 않는다
    assertThat(store.events).containsExactly("7:read_screen:ok"); // 기록은 동작·결과만
    assertThat(loop.snapshot(7).runningGoal()).isNull(); // 작업 자리를 잡지 않는다
  }

  @Test
  void givenUserOpenedCodiAfterTask_whenReadingScreen_thenReadsTheAppItWorkedIn() {
    // given: 도우미가 플레이 스토어에서 일을 마치고 코디로 돌아왔다(2026-12-15 「AI 찾아보자」 실사용)
    var front = new String[] {"com.android.vending"};
    var phone = phone(7, "");
    phone.answer("state", params -> PhoneTaskLoop.CODI_APP.equals(front[0])
        ? stateIn(PhoneTaskLoop.CODI_APP, "코디", text("AI 찾아보자", 300))
        : stateIn("com.android.vending", "Play 스토어", text("AI 검색 결과", 300)));
    phone.answer("app", params -> {
      front[0] = params.path("package").asText();
      return "\"ok\"";
    });
    moves.add(move("phone_done", "result", "검색했어요"));
    var loop = loop(5, 60);
    loop.run(7, "AI 찾아보자");
    assertThat(front[0]).isEqualTo("com.android.vending"); // 끝나도 그 앱에 머문다
    front[0] = PhoneTaskLoop.CODI_APP; // 원장님이 코디를 열고 「화면 읽어 줘」

    // when
    var read = loop.readScreen(7);

    // then: 코디 대화창이 아니라 플레이 스토어를 읽고, 다시 코디로 돌아온다
    assertThat(read.status()).isEqualTo(Status.DONE);
    assertThat(read.packageName()).isEqualTo("com.android.vending");
    assertThat(read.lines()).contains("AI 검색 결과");
    assertThat(front[0]).isEqualTo(PhoneTaskLoop.CODI_APP);
  }

  @Test
  void givenAppBlocksScreenshots_whenReadingScreen_thenTextOnly() {
    // given
    access.issue(7, true);
    connections.open(7, new FakePortal().attach(connections, 7)
        .answer("state", params -> state("은행", text("잔액 조회", 600))).answer("screenshot", params -> "!secure window"));
    var loop = loop(5, 60);

    // when
    var read = loop.readScreen(7);

    // then
    assertThat(read.status()).isEqualTo(Status.DONE);
    assertThat(read.lines()).contains("잔액 조회");
    assertThat(read.screenshot()).isNull();
    assertThat(store.events).containsExactly("7:read_screen:text_only");
  }

  @Test
  void givenNoHelperKey_whenReadingScreen_thenNotConnectedAndConnectCardWithoutResume() {
    // given
    var loop = loop(5, 60);

    // when
    var read = loop.readScreen(7);

    // then
    assertThat(read.status()).isEqualTo(Status.NOT_CONNECTED);
    assertThat(read.lines()).isEmpty();
    assertThat(access.takeNeeded(7)).isTrue();
    assertThat(access.takeResume(7)).isNull();
  }

  @Test
  void givenAccessibilityOff_whenReadingScreen_thenAccessibilityOffAndTurnOnCard() {
    // given
    access.issue(7, true);
    connections.open(7, new FakePortal().attach(connections, 7)
        .answer("state", params -> "!Accessibility Service not ready. Only version, ... are available."));
    var loop = loop(5, 60);

    // when
    var read = loop.readScreen(7);

    // then
    assertThat(read.status()).isEqualTo(Status.FAILED);
    assertThat(read.accessibilityOff()).isTrue();
    assertThat(read.summary()).contains("[켜기]");
    assertThat(loop.snapshot(7).accessibilityOff()).isTrue();
    assertThat(access.takeNeeded(7)).isTrue();
  }

  // ---- 2026-12-13 폴드6 실사용 (연결됨인데 접근성 꺼짐·연결 카드·다른 작업 진행 중, 승인 뒤 화면 바뀜, 빠른 설정창) ----

  static final String NOT_READY = "!Accessibility Service not ready. Only version, ... are available.";

  @Test
  void givenOneAccessibilityRefusalButHelperSaysOnNow_whenRunningTask_thenRetriesAndFinishesWithoutOffCard() {
    // given: 화면이 바뀌는 순간 한 번 거절, 도우미에 다시 물으면 켜짐
    access.issue(7, true);
    var refusedOnce = new java.util.concurrent.atomic.AtomicBoolean();
    var phone = new FakePortal().attach(connections, 7)
        .answer("state", params -> refusedOnce.compareAndSet(false, true) ? NOT_READY : state("카카오톡", button("엄마", 300)))
        .answer("screenshot", params -> PNG)
        .answer("codi/a11y", params -> "{\"state\":\"on\"}");
    connections.open(7, phone);
    moves.add(move("phone_done", "result", "방을 열었어요"));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "카톡 엄마 방 열어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods()).contains("codi/a11y");
    assertThat(loop.snapshot(7).accessibilityOff()).isFalse();
    assertThat(access.takeNeeded(7)).isFalse(); // [켜기] 카드 없음
    assertThat(store.events).contains("7:loop:a11y_retry");
  }

  @Test
  void givenHelperConfirmsAccessibilityOff_whenRunningThenUserTurnsItOn_thenOffOnlyWhileHelperSaysSo() {
    // given: 거절 + 도우미도 꺼짐이라고 답함
    access.issue(7, true);
    var a11y = new java.util.concurrent.atomic.AtomicReference<>("{\"state\":\"off\"}");
    connections.open(7, new FakePortal().attach(connections, 7).answer("state", params -> NOT_READY)
        .answer("codi/a11y", params -> a11y.get()));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "카톡 열어 줘");

    // then: 지금 꺼짐(방금 확인)이라고 알리고 [켜기] 카드
    assertThat(result.status()).isEqualTo(Status.FAILED);
    assertThat(result.summary()).contains("지금 꺼져", "방금 휴대폰에 다시 확인", "[켜기]");
    assertThat(loop.snapshot(7).accessibilityOff()).isTrue();
    assertThat(access.takeNeeded(7)).isTrue();

    // when: 사용자가 휴대폰에서 다시 켰다(기억된 확인 10초가 지남)
    a11y.set("{\"state\":\"on\"}");
    now = now.plus(PhonePortalAccess.A11Y_TTL).plusSeconds(1);

    // then: 다음 턴 상태 줄은 더 이상 꺼짐이라고 하지 않는다
    assertThat(loop.snapshot(7).accessibilityOff()).isFalse();
  }

  @Test
  void givenAccessibilityRefusalWithoutAnyAnswer_whenTimePasses_thenSnapshotForgetsTheOldRefusal() {
    // given: 옛 도우미(상태 명령 모름)가 거절
    access.issue(7, true);
    connections.open(7, new FakePortal().attach(connections, 7).answer("state", params -> NOT_READY)
        .answer("codi/a11y", params -> "!Unknown method"));
    var loop = loop(5, 60);
    loop.run(7, "카톡 열어 줘");
    assertThat(loop.snapshot(7).accessibilityOff()).isTrue();

    // when
    now = now.plus(PhoneTaskLoop.REFUSAL_MEMORY).plusSeconds(1);

    // then: 다시 확인할 수 없는 옛 거절은 잠깐만 사실로 남긴다
    assertThat(loop.snapshot(7).accessibilityOff()).isFalse();
  }

  @Test
  void givenHelperReconnectsWhileScreenIsBeingRead_whenReadingScreen_thenReadsFromNewConnectionWithoutCard() {
    // given: state를 보내는 사이 도우미가 새 연결로 다시 붙는다(예전 연결의 기다리던 명령은 끊김)
    access.issue(7, true);
    var fresh = new FakePortal().attach(connections, 7).answer("state", params -> stateIn("com.kakao.talk", "카카오톡", text("엄마", 120)))
        .answer("screenshot", params -> PNG);
    var old = new FakePortal().attach(connections, 7).answer("state", params -> {
      connections.open(7, fresh);
      return null;
    });
    connections.open(7, old);
    var loop = loop(5, 60);

    // when
    var read = loop.readScreen(7);

    // then
    assertThat(read.status()).isEqualTo(Status.DONE);
    assertThat(read.app()).isEqualTo("카카오톡");
    assertThat(access.takeNeeded(7)).isFalse();
  }

  @Test
  void givenHelperReconnectsRightAfterATap_whenRunningTask_thenRereadsScreenAndContinues() {
    // given: 누르기를 보낸 직후 새 연결로 바뀜(누르기는 다시 보내지 않는다)
    access.issue(7, true);
    var fresh = new FakePortal().attach(connections, 7).answer("state", params -> state("설정", button("와이파이", 300)))
        .answer("screenshot", params -> PNG);
    var old = new FakePortal().attach(connections, 7).answer("state", params -> state("설정", button("와이파이", 300)))
        .answer("tap", params -> {
          connections.open(7, fresh);
          return null;
        });
    connections.open(7, old);
    moves.add(move("phone_tap", "node", 1));
    moves.add(move("phone_done", "result", "와이파이 화면"));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "와이파이 화면 열어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(old.methods().stream().filter("tap"::equals).count()).isEqualTo(1);
    assertThat(fresh.methods()).doesNotContain("tap");
    assertThat(observations.get(1)).contains("다시 이어졌음");
    assertThat(store.events).contains("7:loop:reconnected");
  }

  @Test
  void givenHelperGoneForGood_whenTaskLosesConnection_thenOfflineSaysSoAndCardResumesGoal() {
    // given
    access.issue(7, true);
    var holder = new FakePortal[1];
    holder[0] = new FakePortal().attach(connections, 7).answer("state", params -> state("설정", button("와이파이", 300)))
        .answer("tap", params -> {
          connections.closed(7, holder[0]);
          return null;
        });
    connections.open(7, holder[0]);
    moves.add(move("phone_tap", "node", 1));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "와이파이 켜 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.OFFLINE);
    assertThat(result.summary()).contains("연결이 끊어져", "카드");
    assertThat(access.takeNeeded(7)).isTrue();
    assertThat(access.takeResume(7)).isEqualTo("와이파이 켜 줘");
    assertThat(loop.run(7, "다른 일").status()).isNotEqualTo(Status.BUSY); // 멈춘 작업은 자리를 놓는다
  }

  @Test
  void givenApprovedButtonMovedWhenDialogChanged_whenApproving_thenTapsItWhereItIsNowAndReportsScreen() {
    // given: 「녹화 시작」 승인 카드 뒤 대화상자가 바뀌어 단추 자리가 위로 옮김
    var phone = phone(7, stateIn("com.android.systemui", "화면 녹화", button("녹화 신청", 2000)));
    moves.add(move("phone_ask_approval", "node", 1, "summary", "녹화 신청"));
    var loop = loop(5, 60);
    var paused = loop.run(7, "화면 녹화 시작해 줘");
    phone.answer("state", params -> stateIn("com.android.systemui", "화면 녹화", text("소리 녹음", 900), button("녹화 신청", 1500)));

    // when
    var result = loop.approve(7, paused.pendingId());

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    var tap = phone.sent.stream().filter(n -> "tap".equals(n.path("method").asText())).findFirst().orElseThrow();
    assertThat(tap.path("params").path("y").asInt()).isEqualTo(1550);
    assertThat(result.summary()).contains("「녹화 신청」을(를) 눌렀어요", "지금 화면: 앱 「화면 녹화」");
    assertThat(result.screen()).contains("화면 녹화");
  }

  @Test
  void givenBrainAsksForQuickSettings_whenRunning_thenHelperGetsGlobalQuickSettingsAction() {
    // given
    var phone = phone(7, state("홈", button("설정", 300)));
    moves.add(move("phone_open_panel", "which", "quick_settings"));
    moves.add(move("phone_open_panel", "which", "notifications"));
    moves.add(move("phone_done", "result", "열었어요"));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "빠른 설정창 열어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    var actions = phone.sent.stream().filter(n -> "global".equals(n.path("method").asText()))
        .map(n -> n.path("params").path("action").asInt()).toList();
    assertThat(actions).containsExactly(PortalProtocol.GLOBAL_QUICK_SETTINGS, PortalProtocol.GLOBAL_NOTIFICATIONS);
  }

  /** 메모리 사용법 기억(레시피 시험용). */
  static final class MemoryHowTos implements PhoneHowToStore {
    final Map<String, Row> rows = new java.util.HashMap<>();
    long ids;

    @Override public java.util.Optional<Row> find(long userId, String deviceKey, String featureKey) {
      return java.util.Optional.ofNullable(rows.get(userId + "|" + deviceKey + "|" + featureKey));
    }

    @Override public long save(long userId, String deviceKey, String featureKey, String question, List<String> steps,
        String answer, String source, Instant at) {
      rows.put(userId + "|" + deviceKey + "|" + featureKey, new Row(++ids, question, steps, answer, source, null, 0, 0, at));
      return ids;
    }

    @Override public void outcome(long userId, long id, boolean success, Instant at) {
      rows.replaceAll((k, r) -> r.id() != id ? r : new Row(r.id(), r.question(), r.steps(), r.answer(), r.source(), success,
          r.successCount() + (success ? 1 : 0), r.failCount() + (success ? 0 : 1), at));
    }
  }

  @Test
  void givenTaskDoneOnce_whenSameGoalRunsAgain_thenSuccessfulPathIsGivenToTheEyeAsRecipe() {
    // given: 첫 번째는 앱 열기 → 누르기 → 끝
    var howtos = new MemoryHowTos();
    var goals = new ArrayList<String>();
    PhoneBrain recording = (goal, observation, jpeg) -> {
      goals.add(goal);
      return moves.removeFirst();
    };
    var loop = new PhoneTaskLoop(recording, connections, access, store, screenshots, clock, 5, 60, 0, 0,
        PhoneAiChannels.none(), howtos);
    phone(7, state("설정", button("저장공간", 300)));
    moves.add(move("phone_tap", "node", 1));
    moves.add(move("phone_done", "result", "확인했어요"));
    loop.run(7, "저장공간 확인해 줘");

    // when: 같은 일을 다시 시킴
    moves.add(move("phone_done", "result", "확인했어요"));
    var again = loop.run(7, "저장공간 확인해 줘");

    // then: 첫 작업 경로가 레시피로 남고, 두 번째 눈은 그 경로를 참고로 받는다
    assertThat(again.status()).isEqualTo(Status.DONE);
    var saved = howtos.find(7, PhoneRecipe.DEVICE, PhoneRecipe.key("저장공간 확인해 줘")).orElseThrow();
    assertThat(saved.steps()).singleElement().asString().contains("눌렀음: 저장공간").doesNotContain("1 저장공간");
    assertThat(goals.get(0)).doesNotContain("지난번 같은 일");
    assertThat(goals.getLast()).contains("지난번 같은 일을 끝낸 경로", "1) ", "눌렀음: 저장공간");
    assertThat(saved.lastSuccess()).isTrue();
    // then: 두 번째는 누르기를 레시피로 바로 해서 눈은 끝내기 한 번만 부른다(첫 번째 2번 + 두 번째 1번)
    assertThat(goals).hasSize(3);
  }

  @Test
  void givenRecipeButScreenChanged_whenRunningAgain_thenEyeTakesOverFromThatStep() {
    // given: 레시피는 「저장공간」 누르기인데 지금 화면에는 그 단추가 없음
    var howtos = new MemoryHowTos();
    var goals = new ArrayList<String>();
    PhoneBrain recording = (goal, observation, jpeg) -> {
      goals.add(goal);
      return moves.removeFirst();
    };
    var loop = new PhoneTaskLoop(recording, connections, access, store, screenshots, clock, 5, 60, 0, 0,
        PhoneAiChannels.none(), howtos);
    phone(7, state("설정", button("저장공간", 300)));
    moves.add(move("phone_tap", "node", 1));
    moves.add(move("phone_done", "result", "확인했어요"));
    loop.run(7, "저장공간 확인해 줘");
    phone(7, state("설정", button("배터리", 300)));

    // when
    moves.add(move("phone_done", "result", "확인했어요"));
    var again = loop.run(7, "저장공간 확인해 줘");

    // then: 다시 하기를 멈추고 눈이 첫 걸음부터 이어 받아 끝낸다
    assertThat(again.status()).isEqualTo(Status.DONE);
    assertThat(goals).hasSize(3);
  }

  @Test
  void givenScheduledTask_whenBrainAsksOwnerOrWaitsForOwner_thenStopsAtOnceWithoutWaiting() {
    // given: 예약으로 저절로 도는 카페 답글·비서 방문(원장 승인 2026-12-18 [제한])
    phone(7, state("카페", button("답글", 300)));
    var loop = loop(5, 60);

    // when: 원장님께 묻기
    moves.add(move("phone_ask_user", "question", "어느 글에 답할까요?"));
    var asked = loop.start(7, "카페 새 댓글 확인", "cafe-reply", Duration.ofSeconds(5), null);
    // when: 원장님 차례 기다리기
    moves.add(move("phone_wait_user", "what", "로그인"));
    var waited = loop.start(7, "비서에게 일 맡기기", "assistant-visit:A1", Duration.ofSeconds(5), null);

    // then: 기다리지 않고 바로 멈춘다
    assertThat(asked.status()).isEqualTo(Status.HUMAN_INPUT);
    assertThat(asked.summary()).contains("예약 작업이라 기다리지 않고 멈췄어요", "어느 글에 답할까요?");
    assertThat(waited.status()).isEqualTo(Status.HUMAN_INPUT);
    assertThat(waited.summary()).contains("예약 작업이라", "로그인");
    assertThat(PhoneTaskLoop.unattended("turn-1")).isFalse();
    assertThat(PhoneTaskLoop.unattended(null)).isFalse();
  }

  @Test
  void givenBrainAsksForHomeScreen_whenRunning_thenHelperGetsGlobalHomeActionWithoutAskingOwner() {
    // given: 바탕화면 정리 중 홈 화면이 필요함(실사용 2026-12-18: 홈 동작이 없어 원장님께 넘김)
    var phone = phone(7, state("캘린더", button("오늘", 300)));
    moves.add(move("phone_home"));
    moves.add(move("phone_done", "result", "홈 화면이에요"));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "바탕화면 앱을 주제별 폴더로 정리해 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    var actions = phone.sent.stream().filter(n -> "global".equals(n.path("method").asText()))
        .map(n -> n.path("params").path("action").asInt()).toList();
    assertThat(actions).containsExactly(PortalProtocol.GLOBAL_HOME);
  }

  @Test
  void givenBlogLinkAddress_whenBrainPressesEnter_thenHelperGetsKeyboardEnter() {
    // given: 블로그 본문 주소 끝에서 엔터를 눌러 링크를 만든다(실사용 2026-12-19 1-⑥: 엔터 단추를 못 찾음)
    var phone = phone(7, stateIn("com.nhn.android.blog", "블로그", text("https://example.com/post", 600)));
    moves.add(move("phone_enter"));
    moves.add(move("phone_done", "result", "링크를 걸었어요"));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "블로그 본문 주소를 링크로 걸어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.sent.stream().map(n -> n.path("method").asText())).contains("keyboard/enter");
  }

  @Test
  void givenMessengerScreen_whenEnterAllowed_thenRefusedBecauseEnterMaySend() {
    // given
    var kakao = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.kakao.talk", "카카오톡", text("엄마", 120))));
    var blog = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.nhn.android.blog", "블로그", text("글", 120))));

    // when / then
    assertThat(PhoneTaskLoop.enterAllowed(kakao)).isFalse();
    assertThat(PhoneTaskLoop.enterAllowed(blog)).isTrue();
  }

  @Test
  void givenScreenWithPhoneNumberAndEmail_whenTrainText_thenBothMasked() {
    // given: 학습 기록에 남길 화면 글(원장 승인 2026-12-19)
    String screen = "엄마 010-1234-5678 / mom@example.com / 계좌 110234567890 / 2028학년도 입시";

    // when
    String kept = PhoneTaskLoop.trainText(screen);

    // then: 번호·메일은 가리고 나머지 글은 남는다
    assertThat(kept).doesNotContain("1234-5678", "mom@example.com", "110234567890")
        .contains("[번호]", "[메일]", "2028학년도 입시");
    assertThat(PhoneTaskLoop.trainText(null)).isEmpty();
  }

  @Test
  void givenHelperRefusesGlobalPanelAction_whenOpeningQuickSettings_thenSwipesDownFromTopEdgeTwice() {
    // given
    var phone = phone(7, state("홈", button("설정", 300)));
    phone.answer("global", params -> "!Unknown action");
    moves.add(move("phone_open_panel", "which", "quick_settings"));
    moves.add(move("phone_done", "result", "열었어요"));
    var loop = loop(5, 60);

    // when
    loop.run(7, "빠른 설정창 열어 줘");

    // then
    var swipes = phone.sent.stream().filter(n -> "swipe".equals(n.path("method").asText())).toList();
    assertThat(swipes).hasSize(2).allSatisfy(n -> assertThat(n.path("params").path("startY").asInt()).isEqualTo(1));
  }

  @Test
  void givenTaskFinished_whenReadingResult_thenItNamesTheScreenActuallySeen() {
    // given
    phone(7, stateIn("com.nhn.android.nmap", "네이버 지도", text("길찾기", 100), button("출발", 600)));
    moves.add(move("phone_done", "result", "경로를 열었어요"));
    var loop = loop(5, 60);

    // when
    var result = loop.run(7, "서울대 가는 길");

    // then
    assertThat(result.screen()).isEqualTo("앱 「네이버 지도」(com.nhn.android.nmap), 화면 위쪽 글 「길찾기」");
  }

  @Test
  void givenTaskFailedOnRefusal_whenNextGoalArrives_thenLockWasReleasedAndNoBusy() {
    // given
    access.issue(7, true);
    var phone = new FakePortal().attach(connections, 7).answer("state", params -> "!boom")
        .answer("codi/a11y", params -> "{\"state\":\"on\"}");
    connections.open(7, phone);
    var loop = loop(5, 60);
    var failed = loop.run(7, "카톡 열어 줘");

    // when
    phone.answer("state", params -> state("홈", button("설정", 300)));
    moves.add(move("phone_done", "result", "끝"));
    var next = loop.run(7, "설정 열어 줘");

    // then
    assertThat(failed.status()).isEqualTo(Status.FAILED);
    assertThat(failed.summary()).doesNotContain("접근성");
    assertThat(next.status()).isEqualTo(Status.DONE);
  }

  @Test
  void givenModelWritesAPlan_whenTheLoopTakesSteps_thenEveryStepGetsAScreenshotAndThePlanAndScreenHistoryComeBack() {
    // given: 다른 AI 앱에 묻는 작업 — 모델이 첫 걸음에 계획을 적는다
    var jpegs = new ArrayList<String>();
    var seen = new ArrayList<String>();
    var planned = new ArrayDeque<PhoneBrain.Move>(List.of(
        new PhoneBrain.Move("phone_tap", Map.of("node", 1), "계획: 입력칸에 질문 넣기 → 보내기 → 답 기다려 읽기"),
        new PhoneBrain.Move("phone_done", Map.of("result", "끝"))));
    PhoneBrain recording = (goal, observation, jpeg) -> {
      jpegs.add(jpeg);
      seen.add(observation);
      return planned.removeFirst();
    };
    var loop = new PhoneTaskLoop(recording, connections, access, store, screenshots, clock, 5, 60, 0);
    phone(7, state("AI 비서", button("새 대화", 300)));
    // when
    var result = loop.run(7, "AI 비서 앱에 오늘 날씨 물어봐");
    // then: 사진은 매 걸음, 둘째 걸음은 계획과 지난 화면을 돌려받는다
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(jpegs).hasSize(2).doesNotContainNull();
    assertThat(seen.get(0)).doesNotContain("\"plan\"");
    assertThat(seen.get(1)).contains("\"plan\"", "입력칸에 질문 넣기", "\"history\"", "1걸음", "AI 비서");
  }

  @Test
  void givenALongAnswerOnScreen_whenBuildingTheObservation_thenTheCutTextComesWhole() {
    // given: 트리 글은 100자에서 잘린다
    String answer = "가".repeat(150);
    var raw = PortalProtocol.JSON.readTree(state("AI 비서", text(answer, 400), button("보내기", 2000)));
    // when
    String observation = PhoneTaskLoop.observation(PhoneScreen.parse(raw), PhoneScreen.parse(raw, PhoneScreen.READ_TEXT),
        new ArrayDeque<>(), new ArrayDeque<>(), "계획: 읽기", 3, 60);
    // then
    assertThat(observation).contains("\"long_text\"", answer, "\"plan\":\"계획: 읽기\"").doesNotContain("\"history\"");
  }

  @Test
  void givenAnAnswerStillGrowing_whenComparingScreens_thenTheSignatureChangesUntilItStops() {
    // given
    var growing = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("AI 비서", text("답의 앞부분", 400))), PhoneScreen.READ_TEXT);
    var grown = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("AI 비서", text("답의 앞부분 그리고 뒷부분", 400))),
        PhoneScreen.READ_TEXT);
    var again = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("AI 비서", text("답의 앞부분 그리고 뒷부분", 400))),
        PhoneScreen.READ_TEXT);
    // when / then
    assertThat(PhoneTaskLoop.signature(growing)).isNotEqualTo(PhoneTaskLoop.signature(grown));
    assertThat(PhoneTaskLoop.signature(grown)).isEqualTo(PhoneTaskLoop.signature(again));
  }

  @Test
  void givenAnotherAiAppsLongAnswer_whenTheModelFinishes_thenTheWholeAnswerIsReturned() {
    // given
    String answer = "공공 AI 앱의 답: " + "나".repeat(1500);
    moves.add(move("phone_done", "result", answer));
    phone(7, state("AI 비서", text("답", 400)));
    // when
    var result = loop(5, 60).run(7, "공공 AI 앱에 물어봐");
    // then
    assertThat(result.summary()).isEqualTo(answer);
  }

  // ---- 원장 2026-12-16: 승인 요청 줄이기·그 화면에서 기다리기·승인 뒤 이어 하기 ----

  @Test
  void givenBrainAsksApprovalForOrdinaryButton_whenRunning_thenTapsWithoutCard() {
    // given: 「다음」은 결제·보내기 같은 마지막 동작이 아니다
    var phone = phone(7, state("설정", button("다음", 900)));
    moves.add(move("phone_ask_approval", "node", 1, "summary", "다음"));
    moves.add(move("phone_done", "result", "완료"));

    // when
    var result = loop(5, 60).run(7, "다음 화면으로 가 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(result.pendingId()).isNull();
    assertThat(phone.methods()).contains("tap");
  }

  @Test
  void givenLoginIdField_whenBrainTypes_thenCodiTypesItWithoutWaiting() {
    // given: 신한카드 로그인 화면의 아이디 칸(원장 2026-12-16: 아이디는 코디가 넣고 비밀번호·인증번호만 원장님 차례)
    var phone = phone(7, stateIn("com.shcard.smartpay", "신한카드", field("아이디", "", 300, false)));
    moves.add(move("phone_type", "node", 1, "text", "owner"));
    moves.add(move("phone_done", "result", "완료: 아이디 입력"));

    // when
    var result = loop(5, 60).run(7, "신한카드 로그인 화면에 아이디 넣어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods()).contains("keyboard/input");
  }

  @Test
  void givenBrainWaitsForOwnerConsent_whenScreenMovesOn_thenContinuesSameTask() {
    // given
    var phone = phone(7, stateIn("com.kakao.talk", "카카오톡", text("개인정보 동의", 300), button("동의", 900)));
    moves.add(move("phone_wait_user", "what", "동의·본인인증"));
    moves.add(move("phone_done", "result", "완료"));
    int[] reads = {0};
    phone.answer("state", params -> ++reads[0] < 3
        ? stateIn("com.kakao.talk", "카카오톡", text("개인정보 동의", 300), button("동의", 900))
        : stateIn("com.kakao.talk", "AI 국민비서", text("AI에게 물어보세요", 2000)));

    // when
    var result = loop(5, 60).run(7, "국민비서에 물어봐");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods()).doesNotContain("tap");
  }

  @Test
  void givenLoginButton_whenBrainTaps_thenCodiPressesItWithoutApprovalCard() {
    // given: 홈페이지 첫 화면의 「로그인」 단추(원장 2026-12-16: 「사람이 하지 말고 에이전트가 승인하에」)
    var phone = phone(7, stateIn("com.android.chrome", "Chrome", button("로그인", 300)));
    moves.add(move("phone_tap", "node", 1));
    moves.add(move("phone_done", "result", "완료: 로그인 화면"));

    // when
    var result = loop(5, 60).run(7, "홈페이지 로그인까지 해 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(result.pendingId()).isNull();
    assertThat(phone.methods()).contains("tap");
  }

  @Test
  void givenOwnerNeverFinishes_whenWaitingForUser_thenHandsBackWithoutEndingInCodi() {
    // given
    var phone = phone(7, stateIn("com.kakao.talk", "카카오톡", text("본인인증", 300)));
    moves.add(move("phone_wait_user", "what", "본인인증"));

    // when
    var result = loop(5, 60).run(7, "증명서 발급해 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.HUMAN_INPUT);
    assertThat(result.summary()).contains("본인인증", "이어서");
    assertThat(phone.methods()).doesNotContain("tap");
  }

  @Test
  void givenChatTaskPausedAtSend_whenOwnerApproves_thenSameTaskContinuesFromCurrentScreen() throws Exception {
    // given: 대화에서 시킨 작업(late 있음)이 결제 앞에서 멈췄다
    var goals = new java.util.concurrent.CopyOnWriteArrayList<String>();
    var steps = new java.util.concurrent.ConcurrentLinkedDeque<PhoneBrain.Move>();
    steps.add(move("phone_tap", "node", 1));
    steps.add(move("phone_done", "result", "완료: 결제 뒤 화면"));
    PhoneBrain recording = (goal, observation, jpeg) -> {
      goals.add(goal);
      var next = steps.pollFirst();
      return next == null ? move("phone_done", "result", "완료") : next;
    };
    var loop = new PhoneTaskLoop(recording, connections, access, store, screenshots, clock, 5, 60, 0);
    var phone = phone(7, stateIn("com.coupang.mobile", "쿠팡", button("결제", 2000)));
    var late = new java.util.concurrent.CompletableFuture<PhoneTaskRunner.Result>();
    var paused = loop.start(7, 0L, "결제까지 해 줘", "turn-1", null, late::complete);

    // when
    var approved = loop.approve(7, paused.pendingId());
    var finished = approved.status() == Status.RUNNING ? late.get(5, java.util.concurrent.TimeUnit.SECONDS) : approved;

    // then
    assertThat(paused.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(finished.status()).isEqualTo(Status.DONE);
    assertThat(goals.getLast()).contains("[이어서 하기]", "「결제」을(를) 이미 눌렀습니다", "처음부터 다시 하지 말고");
    assertThat(phone.methods().stream().filter("tap"::equals).count()).isEqualTo(1);
  }

  @Test
  void givenApprovedButtonGoneThenBack_whenContinuing_thenTapsItOnceWithoutAskingAgain() throws Exception {
    // given: 승인 사이 화면이 바뀌어 「결제」가 없다가, 이어 가는 작업에서 다시 나타난다
    var steps = new java.util.concurrent.ConcurrentLinkedDeque<PhoneBrain.Move>();
    steps.add(move("phone_tap", "node", 1));
    steps.add(move("phone_tap", "node", 1));
    steps.add(move("phone_done", "result", "완료"));
    PhoneBrain recording = (goal, observation, jpeg) -> {
      var next = steps.pollFirst();
      return next == null ? move("phone_done", "result", "완료") : next;
    };
    var loop = new PhoneTaskLoop(recording, connections, access, store, screenshots, clock, 5, 60, 0);
    var phone = phone(7, stateIn("com.coupang.mobile", "쿠팡", button("결제", 2000)));
    var late = new java.util.concurrent.CompletableFuture<PhoneTaskRunner.Result>();
    var paused = loop.start(7, 0L, "결제까지 해 줘", "turn-1", null, late::complete);
    int[] reads = {0};
    phone.answer("state", params -> ++reads[0] <= 1
        ? stateIn("com.coupang.mobile", "쿠팡", text("불러오는 중", 900))
        : stateIn("com.coupang.mobile", "쿠팡", button("결제", 2000)));

    // when
    var approved = loop.approve(7, paused.pendingId());
    var finished = approved.status() == Status.RUNNING ? late.get(5, java.util.concurrent.TimeUnit.SECONDS) : approved;

    // then
    assertThat(finished.status()).isEqualTo(Status.DONE);
    assertThat(phone.methods().stream().filter("tap"::equals).count()).isEqualTo(1);
  }

  @Test
  void givenScreens_whenCheckingOwnerFinished_thenOnlyAfterSecretFieldsGoneAndNotInCodi() {
    // given
    var login = PhoneScreen.parse(PortalProtocol.JSON.readTree(
        stateIn("com.shcard.smartpay", "신한카드", field("아이디", "", 300, false))));
    var after = PhoneScreen.parse(PortalProtocol.JSON.readTree(
        stateIn("com.shcard.smartpay", "신한카드", text("이용내역", 300))));
    var codi = PhoneScreen.parse(PortalProtocol.JSON.readTree(
        stateIn(PhoneTaskLoop.CODI_APP, "코디", text("대화", 300))));

    // when / then
    assertThat(PhoneTaskLoop.userFinished(login, true, null)).isFalse();
    assertThat(PhoneTaskLoop.userFinished(after, true, null)).isTrue();
    assertThat(PhoneTaskLoop.userFinished(codi, true, null)).isFalse();
    assertThat(PhoneTaskLoop.userFinished(after, false, PhoneTaskLoop.seen(after))).isFalse();
  }

  @Test
  void givenApproval_whenBuildingContinueGoal_thenKeepsGoalAndForbidsStartingOver() {
    // when
    String pressed = PhoneTaskLoop.continueGoal("자료 모아 줘", "전송", true);
    String moved = PhoneTaskLoop.continueGoal("자료 모아 줘", "전송", false);

    // then
    assertThat(pressed).startsWith("자료 모아 줘").contains("이미 눌렀습니다", "처음부터 다시 하지 말고");
    assertThat(moved).contains("아직 누르지 않았습니다", "다시 묻지 않습니다");
  }

  // ---------- 그 앱 화면에서 묻고 답받기(원장 2026-12-16) ----------

  /** 사람이 답할 틈이 있게 기다림 간격을 둔 고리(400번 × 20ms ≈ 8초). */
  PhoneTaskLoop patientLoop() {
    return new PhoneTaskLoop(brain, connections, access, store, screenshots, clock, 5, 60, 20);
  }

  static String waitForQuestion(PhoneTaskLoop loop, long user) throws InterruptedException {
    for (int i = 0; i < 300; i++) {
      String asked = loop.asking(user);
      if (asked != null) return asked;
      Thread.sleep(10);
    }
    return null;
  }

  @Test
  void givenBodyTypedIntoTitleField_whenTitleMixUp_thenWarnsOnlyForLongTextInTitle() {
    // given: 블로그 2-③(2026-12-19) 하이쿠가 제목 칸에 본문을 넣음
    var title = new PhoneScreen.Node(1, "입력칸", "", "제목", "", 0, 100, 1000, 200, true, true, false, false, null);
    var body = new PhoneScreen.Node(2, "입력칸", "", "본문", "", 0, 300, 1000, 900, true, true, false, false, null);
    String longText = "정시에도 학생부를 본다.\n".repeat(10);

    // when / then
    assertThat(PhoneTaskLoop.titleMixUp(title, longText)).contains("제목 칸에 긴 글");
    assertThat(PhoneTaskLoop.titleMixUp(title, "[바뀌는 입시 2-③] 정시에도 학생부를 본다")).isNull();
    assertThat(PhoneTaskLoop.titleMixUp(body, longText)).isNull();
  }

  @Test
  void givenStrayAfterEnter_whenBrainPressesEnterAgain_thenRefusedAndReported() {
    // given: 엔터에서 「5」가 끼었는데 두뇌가 다시 엔터를 누르려 함(2-③ 「55」→「555」)
    var phone = phone(7, state("블로그", field("본문", "", 300, false)));
    phone.answer("keyboard/enter", params -> "\"typed:5\"");
    moves.add(move("phone_enter"));
    moves.add(move("phone_enter"));
    moves.add(move("phone_done", "result", "올렸어요"));

    // when
    var result = loop(10, 60).run(7, "블로그 글 써 줘");

    // then
    assertThat(phone.methods().stream().filter("keyboard/enter"::equals)).hasSize(1);
    assertThat(result.summary()).startsWith("확인 필요");
  }

  @Test
  void givenSendButtonGoneWhileAsking_whenWaitingOnScreen_thenStopsAskingAndDoesNotTap() throws Exception {
    // given: 「보내기」를 묻는 사이 질문이 이미 넘어가 단추가 사라짐(듀엣 방문 연습 2026-12-19 버드)
    var phone = phone(7, state("쇼핑", button("결제하기", 300)));
    moves.add(move("phone_tap", "node", 1));
    moves.add(move("phone_done", "result", "답을 읽었어요"));
    var loop = patientLoop();

    // when
    var running = java.util.concurrent.CompletableFuture.supplyAsync(() -> loop.run(7, "주문 마무리해 줘"));
    assertThat(waitForQuestion(loop, 7)).contains("결제하기");
    phone.answer("state", params -> state("쇼핑", text("주문이 접수됐어요", 300)));
    var result = running.get(10, java.util.concurrent.TimeUnit.SECONDS);

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(result.pendingId()).isNull();
    assertThat(taps(phone)).isEmpty();
    assertThat(loop.asking(7)).isNull();
  }

  @Test
  void givenScreens_whenCheckingButtonGone_thenOnlySameAppWithoutButtonCounts() throws Exception {
    // given
    var before = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("ai.bird", "버드", button("보내기", 300))));
    var node = before.nodes().stream().filter(PhoneScreen.Node::clickable).findFirst().orElseThrow();
    var sent = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("ai.bird", "버드", text("답변 중", 300))));
    var other = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn(PhoneTaskLoop.CODI_APP, "코디", text("대화", 300))));

    // when / then
    assertThat(PhoneTaskLoop.buttonGone(before, node, sent)).isTrue();
    assertThat(PhoneTaskLoop.buttonGone(before, node, before)).isFalse();
    assertThat(PhoneTaskLoop.buttonGone(before, node, other)).isFalse();
    assertThat(PhoneTaskLoop.buttonGone(before, node, null)).isFalse();
  }

  @Test
  void givenPaymentButton_whenOwnerSaysYesOnScreen_thenCodiTapsInThatAppWithoutCard() throws Exception {
    // given
    var phone = phone(7, state("쇼핑", button("결제하기", 300)));
    moves.add(move("phone_tap", "node", 1));
    moves.add(move("phone_done", "result", "결제했어요"));
    var loop = patientLoop();

    // when
    var running = java.util.concurrent.CompletableFuture.supplyAsync(() -> loop.run(7, "주문 마무리해 줘"));
    String asked = waitForQuestion(loop, 7);
    assertThat(PhoneTaskNowController.view(loop.snapshot(7))).containsEntry("ask", asked).containsEntry("askFree", false);
    assertThat(loop.answer(7, true)).isTrue();
    var result = running.get(10, java.util.concurrent.TimeUnit.SECONDS);

    // then
    assertThat(asked).contains("결제하기").endsWith("누를까요?");
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(result.pendingId()).isNull();
    assertThat(taps(phone)).isNotEmpty();
    assertThat(launches(phone)).isEmpty();
  }

  @Test
  void givenPaymentButton_whenOwnerSaysNoInChat_thenStopsWithoutTapping() throws Exception {
    // given
    var phone = phone(7, state("쇼핑", button("결제하기", 300)));
    moves.add(move("phone_tap", "node", 1));
    var loop = patientLoop();

    // when
    var running = java.util.concurrent.CompletableFuture.supplyAsync(() -> loop.run(7, "주문 마무리해 줘"));
    waitForQuestion(loop, 7);
    assertThat(loop.reply(7, "아니요")).isTrue();
    var result = running.get(10, java.util.concurrent.TimeUnit.SECONDS);

    // then
    assertThat(result.status()).isEqualTo(Status.CANCELLED);
    assertThat(result.summary()).contains("결제하기");
    assertThat(taps(phone)).isEmpty();
  }

  @Test
  void givenBrainAsksOwner_whenOwnerReplies_thenTaskContinuesWithAnswer() throws Exception {
    // given
    phone(7, state("카카오톡", text("채팅", 200)));
    moves.add(move("phone_ask_user", "question", "어느 방에 보낼까요?"));
    moves.add(move("phone_done", "result", "엄마 방에 보냈어요"));
    var loop = patientLoop();

    // when
    var running = java.util.concurrent.CompletableFuture.supplyAsync(() -> loop.run(7, "카톡 보내 줘"));
    String asked = waitForQuestion(loop, 7);
    assertThat(PhoneTaskNowController.view(loop.snapshot(7))).containsEntry("askFree", true);
    assertThat(loop.answer(7, true)).isFalse(); // 말로 답하는 질문은 예·아니요로 넘어가지 않는다
    assertThat(loop.reply(7, "엄마 방")).isTrue();
    var result = running.get(10, java.util.concurrent.TimeUnit.SECONDS);

    // then
    assertThat(asked).isEqualTo("어느 방에 보낼까요?");
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(loop.asking(7)).isNull();
    assertThat(loop.lastResult(7)).isEqualTo("엄마 방에 보냈어요");
  }

  @Test
  void givenNoQuestion_whenOwnerTypesInChat_thenNotConsumed() {
    // given
    var loop = loop(5, 60);

    // when / then: 묻는 중이 아니면 대화는 그대로 코디가 받는다
    assertThat(loop.reply(7, "네")).isFalse();
    assertThat(loop.answer(7, true)).isFalse();
    assertThat(loop.lastResult(7)).isNull();
  }

  @Test
  void givenShortAnswers_whenYesNo_thenOnlyClearAnswersCount() {
    // given / when / then
    assertThat(PhoneTaskLoop.yesNo("네")).isTrue();
    assertThat(PhoneTaskLoop.yesNo("눌러 줘!")).isTrue();
    assertThat(PhoneTaskLoop.yesNo("OK")).isTrue();
    assertThat(PhoneTaskLoop.yesNo("아니요")).isFalse();
    assertThat(PhoneTaskLoop.yesNo("보내지 마세요")).isFalse();
    assertThat(PhoneTaskLoop.yesNo("해외 송금 내역 보여줘")).isNull();
    assertThat(PhoneTaskLoop.yesNo("어디로 보내?")).isNull();
  }
  @Test
  void givenOwnerSaysRememberThisPost_whenBrainKeeps_thenScrapSavedWithScreenAndTaskDone() {
    // given
    phone(7, state("Instagram", text("수업 첫 3분은 질문으로 시작하세요", 200)));
    moves.add(move("phone_keep", "summary", "수업 첫 3분은 질문으로 시작", "title", "수업 아이디어"));
    moves.add(move("phone_done", "result", "완료 · 코디 스크랩에 남김: 수업 아이디어"));
    var kept = new java.util.ArrayList<String>();
    var loop = loop(5, 60);
    loop.setKeeper((user, academy, app, title, summary, image) -> kept.add(user + "|" + app + "|" + title + "|" + summary));
    // when
    var result = loop.run(7, "이 글 요약해서 기억해 둬");
    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(kept).containsExactly("7|Instagram|수업 아이디어|수업 첫 3분은 질문으로 시작");
  }

  @Test
  void givenPhoneProfile_whenTaskRuns_thenBrainGoalCarriesProfileAndResultKeepsPlainGoal() {
    // given: 「휴대폰 알아보기」로 알아 둔 요약이 있다
    var goals = new java.util.concurrent.CopyOnWriteArrayList<String>();
    PhoneBrain recording = (goal, observation, jpeg) -> {
      goals.add(goal);
      return move("phone_done", "result", "완료");
    };
    var loop = new PhoneTaskLoop(recording, connections, access, store, screenshots, clock, 5, 60, 0);
    loop.setProfile(user -> user == 7 ? "\n[이 휴대폰] 기종: samsung SM-F956N" : "");
    phone(7, state("설정", text("Galaxy AI", 200)));
    // when
    var result = loop.run(7, "설정 열어 줘");
    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(goals).isNotEmpty().allSatisfy(goal -> assertThat(goal).startsWith("설정 열어 줘").contains("[이 휴대폰] 기종: samsung SM-F956N"));
  }

  @Test
  void givenEmptySummary_whenBrainKeeps_thenNothingSavedAndLoopContinues() {
    // given
    phone(7, state("Threads", text("글", 200)));
    moves.add(move("phone_keep", "summary", " "));
    moves.add(move("phone_done", "result", "완료"));
    var kept = new java.util.ArrayList<String>();
    var loop = loop(5, 60);
    loop.setKeeper((user, academy, app, title, summary, image) -> kept.add(summary));
    // when
    var result = loop.run(7, "기억해 둬");
    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(kept).isEmpty();
  }

  @Test
  void givenOwnerTouchedAfterCodiActed_whenNextStep_thenCodiLetsGoAndAsksToContinue() {
    // given: 코디가 3초 전에 눌렀고 원장이 0.5초 전에 다른 앱을 눌렀다(상태를 읽을 때마다 10초가 흐른다)
    String touched = state("Instagram", text("글", 200)).replace("\"keyboardVisible\":false",
        "\"keyboardVisible\":false,\"userTouchMsAgo\":500,\"codiActionMsAgo\":3000");
    access.issue(7, true);
    var phone = new FakePortal().attach(connections, 7).answer("state", params -> { now = now.plusSeconds(10); return touched; })
        .answer("screenshot", params -> PNG);
    connections.open(7, phone);
    moves.add(move("phone_done", "result", "완료"));
    // when
    var result = loop(5, 600).run(7, "인스타 글 요약해서 기억해 둬");
    // then
    assertThat(result.status()).isEqualTo(Status.HUMAN_INPUT);
    assertThat(result.summary()).contains("손을 뗐어요", "이어서 해");
  }

  @Test
  void givenTouchTimes_whenTookOver_thenOnlyTouchAfterCodiActionAfterQuiet() {
    // given
    var json = new tools.jackson.databind.ObjectMapper();
    java.util.function.BiFunction<Long, Long, tools.jackson.databind.JsonNode> st = (user, codi) ->
        json.readTree("{\"phone_state\":{\"userTouchMsAgo\":" + user + ",\"codiActionMsAgo\":" + codi + "}}");
    // when / then
    assertThat(PhoneTaskLoop.tookOver(st.apply(500L, 3000L), 10_000)).isTrue();
    // 원장 차례가 끝나기 전 코디 동작(지난 작업 등)은 따지지 않는다
    assertThat(PhoneTaskLoop.tookOver(st.apply(500L, 3000L), 2_000)).isFalse();
    // 코디가 움직인 뒤에는 만지지 않았다
    assertThat(PhoneTaskLoop.tookOver(st.apply(5000L, 3000L), 10_000)).isFalse();
    // 기록 없음(바깥 도우미 앱)
    assertThat(PhoneTaskLoop.tookOver(st.apply(-1L, 3000L), 10_000)).isFalse();
    assertThat(PhoneTaskLoop.tookOver(json.readTree("{\"phone_state\":{}}"), 10_000)).isFalse();
  }

  @Test
  void givenSameScreenRepeats_whenReading_thenStopsAndWrapsUpWhatWasRead() {
    // given: 같은 블로그 화면만 되풀이(원장 실사용 2026-12-16)
    phone(7, state("블로그", button("네이버 버드 분석 글", 300)));
    for (int i = 0; i < PhoneTaskLoop.READ_STALE_STOP; i++) moves.add(move("phone_scroll", "dir", "down"));
    moves.add(move("phone_done", "result", "부분 완료 · 버드는 앱 안 브라우저로 네이버에 닿는다"));
    var loop = loop(30, 600);

    // when
    var result = loop.run(7, "이 블로그 읽고 정리해 줘");

    // then: 걸음 한도까지 가지 않고 멈추며, 읽은 글로 정리한 결과를 준다
    assertThat(result.status()).isEqualTo(Status.STEP_LIMIT);
    assertThat(result.summary()).contains("되풀이", "버드는 앱 안 브라우저");
    assertThat(result.steps()).isLessThan(30);
    assertThat(loop.readSoFar(7)).contains("네이버 버드 분석 글");
  }

  @Test
  void givenTaskStopped_whenAskingWhatWasRead_thenKeptForLater() {
    // given
    phone(7, state("블로그", button("첫 문단", 300)));
    var seen = new ArrayList<Object>();
    var loop = loopWithHook(self -> self.cancel(7), seen);

    // when: 작업 중 원장이 멈춤
    loop.run(7, "블로그 읽어 줘");

    // then: 멈춘 뒤에도 읽은 글을 꺼낼 수 있다
    assertThat(seen.getFirst()).isEqualTo(true);
    assertThat(loop.readSoFar(7)).contains("첫 문단");
    // when / then: 오래 지나면 버린다
    now = now.plus(PhoneTaskLoop.READ_KEPT).plusSeconds(1);
    assertThat(loop.readSoFar(7)).isNull();
  }

  @Test
  void givenNoClaudeKey_whenFailReason_thenOwnerSeesTheNotice() {
    // given
    var failed = new f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException(
        "서버에 Claude 키가 없어 하이쿠·소넷 눈을 쓸 수 없어요.");

    // when
    String why = PhoneTaskLoop.failReason(failed);

    // then
    assertThat(why).isEqualTo("서버에 Claude 키가 없어 하이쿠·소넷 눈을 쓸 수 없어요.");
  }

  @Test
  void givenUnknownError_whenFailReason_thenOnlyTypeIsShown() {
    // given
    var failed = new NullPointerException("secret body");

    // when
    String why = PhoneTaskLoop.failReason(failed);

    // then
    assertThat(why).startsWith("NullPointerException @PhoneTaskLoopTest.").doesNotContain("secret");
  }

  @Test
  void givenNoChosenEye_whenInitialEye_thenHaikuIsDefault() {
    // given
    String chosen = null;

    // when
    String eye = PhoneTaskLoop.initialEye(chosen);

    // then
    assertThat(eye).isEqualTo("haiku");
  }

  @Test
  void givenChosenEye_whenInitialEye_thenKept() {
    // given
    String chosen = "sonnet";

    // when
    String eye = PhoneTaskLoop.initialEye(chosen);

    // then
    assertThat(eye).isEqualTo("sonnet");
  }

  @Test
  void givenDefaultHaikuCircling_whenFallbackEye_thenTerra() {
    // given
    int staleSteps = 2;

    // when
    String eye = PhoneTaskLoop.fallbackEye(true, "haiku", staleSteps, 5);

    // then
    assertThat(eye).isEqualTo("terra");
  }

  @Test
  void givenBlogPostAtSeventeenSteps_whenFallbackEye_thenStaysHaiku() {
    // given: 블로그 한 편은 정상으로도 17걸음쯤
    int step = 17;

    // when
    String eye = PhoneTaskLoop.fallbackEye(true, "haiku", 0, step);

    // then
    assertThat(eye).isNull();
  }

  @Test
  void givenEachSwitchCause_whenFallbackReason_thenNamed() {
    // given / when / then
    assertThat(PhoneTaskLoop.fallbackReason(2, 3, false)).isEqualTo("stale");
    assertThat(PhoneTaskLoop.fallbackReason(0, PhoneTaskLoop.FALLBACK_AFTER_STEPS + 1, false)).isEqualTo("steps");
    assertThat(PhoneTaskLoop.fallbackReason(0, 3, true)).isEqualTo("picture");
  }

  @Test
  void givenHandsTypedFiveInsteadOfEnter_whenEnterStrayAndDoneText_thenDoneSaysCheckNeeded() {
    // given: 삼성 키보드에서 엔터 대신 5가 들어감(2026-12-19 2-①)
    var json = tools.jackson.databind.node.JsonNodeFactory.instance;

    // when
    String stray = PhoneTaskLoop.enterStray(json.textNode("typed:5"));
    String done = PhoneTaskLoop.doneText("완료, 링크 카드 확인", stray);

    // then: 「완료」만 보고하지 않는다
    assertThat(stray).isEqualTo("5");
    assertThat(PhoneTaskLoop.enterOutcome(json.textNode("typed:5"))).isEqualTo("typed");
    assertThat(done).startsWith("확인 필요: 엔터 대신 「5」").endsWith("완료, 링크 카드 확인");
    assertThat(PhoneTaskLoop.enterStray(json.textNode("ok:key"))).isNull();
    assertThat(PhoneTaskLoop.doneText("완료", null)).isEqualTo("완료");
  }

  @Test
  void givenHandsReplies_whenEnterOutcome_thenMethodNamed() {
    // given
    var json = tools.jackson.databind.node.JsonNodeFactory.instance;

    // when / then
    assertThat(PhoneTaskLoop.enterOutcome(json.textNode("ok:key"))).isEqualTo("ok_key");
    assertThat(PhoneTaskLoop.enterOutcome(json.objectNode().put("result", "ok:ime"))).isEqualTo("ok_ime");
    assertThat(PhoneTaskLoop.enterOutcome(json.textNode("ok"))).isEqualTo("ok");
    assertThat(PhoneTaskLoop.enterOutcome(null)).isEqualTo("ok");
  }

  @Test
  void givenDefaultHaikuTooManySteps_whenFallbackEye_thenTerra() {
    // given
    int step = PhoneTaskLoop.FALLBACK_AFTER_STEPS + 1;

    // when
    String eye = PhoneTaskLoop.fallbackEye(true, "haiku", 0, step);

    // then
    assertThat(eye).isEqualTo("terra");
  }

  @Test
  void givenChosenHaikuOrAlreadyTerra_whenFallbackEye_thenNoChange() {
    // given
    int staleSteps = 5;

    // when
    String chosenHaiku = PhoneTaskLoop.fallbackEye(false, "haiku", staleSteps, 30);
    String already = PhoneTaskLoop.fallbackEye(true, "terra", staleSteps, 30);

    // then
    assertThat(chosenHaiku).isNull();
    assertThat(already).isNull();
  }

  @Test
  void givenHaikuMovingFine_whenFallbackEye_thenStaysHaiku() {
    // given
    int staleSteps = 0;

    // when
    String eye = PhoneTaskLoop.fallbackEye(true, "haiku", staleSteps, 3);

    // then
    assertThat(eye).isNull();
  }

  /* ---------------- 홈 화면 정리: 길게 누르기·끌어 옮기기(원장 2026-12-18 폴드6) ---------------- */

  tools.jackson.databind.JsonNode sentOf(FakePortal phone, String method) {
    return phone.sent.stream().filter(n -> method.equals(n.path("method").asText())).findFirst().orElseThrow().path("params");
  }

  @Test
  void givenIconOnHomeScreen_whenDraggingToRightEdge_thenDragGoesFromIconCenterAndRestsLongAtEdge() {
    // given: 1번 아이콘(가운데 300,350)을 화면 오른쪽 끝으로 끌어 옆 페이지로
    var phone = phone(7, state("One UI 홈", button("카카오톡", 300)));
    moves.add(move("phone_drag", "from", 1, "from_x", 0, "from_y", 0, "to", 0, "to_x", 1000, "to_y", 500));
    moves.add(move("phone_done", "result", "완료"));

    // when
    var result = loop(5, 60).run(7, "카카오톡 아이콘을 다음 페이지로 옮겨 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    var drag = sentOf(phone, "drag");
    assertThat(drag.path("startX").asInt()).isEqualTo(300);
    assertThat(drag.path("startY").asInt()).isEqualTo(350);
    assertThat(drag.path("endX").asInt()).isEqualTo(1079);
    assertThat(drag.path("endY").asInt()).isEqualTo(1200);
    assertThat(drag.path("holdMs").asInt()).isEqualTo(PhoneTaskLoop.DRAG_HOLD_MS);
    assertThat(drag.path("endHoldMs").asInt()).isEqualTo(PhoneTaskLoop.EDGE_HOLD_MS);
  }

  @Test
  void givenTwoIcons_whenDraggingOneOntoOther_thenDropRestsShortToMakeFolder() {
    // given: 1번 아이콘을 2번 아이콘 위에 놓아 폴더 만들기
    var phone = phone(7, state("One UI 홈", button("카카오톡", 300), button("네이버", 900)));
    moves.add(move("phone_drag", "from", 1, "from_x", 0, "from_y", 0, "to", 2, "to_x", 0, "to_y", 0));
    moves.add(move("phone_done", "result", "완료"));

    // when
    loop(5, 60).run(7, "카카오톡이랑 네이버를 폴더로 묶어 줘");

    // then
    var drag = sentOf(phone, "drag");
    assertThat(drag.path("endX").asInt()).isEqualTo(300);
    assertThat(drag.path("endY").asInt()).isEqualTo(950);
    assertThat(drag.path("endHoldMs").asInt()).isEqualTo(PhoneTaskLoop.DROP_HOLD_MS);
  }

  @Test
  void givenDropFailed_whenIconStaysPut_thenBrainToldNotMoved() {
    // given: 끌어 놓았지만 아이콘이 제자리(2026-12-19 시험: 놓기 실패를 「바뀜」으로 알아 32걸음 헛돎)
    phone(7, state("One UI 홈", button("카카오톡", 300)));
    moves.add(move("phone_drag", "from", 1, "from_x", 0, "from_y", 0, "to", 0, "to_x", 500, "to_y", 800));
    moves.add(move("phone_done", "result", "안 옮겨짐"));

    // when
    loop(5, 60).run(7, "카카오톡 아이콘을 아래 빈칸으로 옮겨 줘");

    // then
    assertThat(observations.get(1)).contains("자리가 그대로임");
  }

  @Test
  void givenDropWorked_whenIconMoved_thenBrainToldMoved() {
    // given: 끌어 놓은 뒤 아이콘 자리가 바뀜
    var phone = phone(7, state("One UI 홈", button("카카오톡", 300)));
    phone.answer("drag", params -> {
      phone.answer("state", p -> state("One UI 홈", button("카카오톡", 1500)));
      return "\"ok\"";
    });
    moves.add(move("phone_drag", "from", 1, "from_x", 0, "from_y", 0, "to", 0, "to_x", 500, "to_y", 800));
    moves.add(move("phone_done", "result", "옮김"));

    // when
    loop(5, 60).run(7, "카카오톡 아이콘을 아래 빈칸으로 옮겨 줘");

    // then
    assertThat(observations.get(1)).contains("자리가 바뀌었음");
  }

  @Test
  void givenOldPhoneWithoutDrag_whenDragging_thenStopsWithUpdateNote() {
    // given: 옛 코디 앱은 drag를 모른다
    var phone = phone(7, state("One UI 홈", button("카카오톡", 300)));
    phone.answer("drag", params -> "!unknown_method drag");
    moves.add(move("phone_drag", "from", 1, "from_x", 0, "from_y", 0, "to", 0, "to_x", 500, "to_y", 500));

    // when
    var result = loop(5, 60).run(7, "카카오톡 아이콘 옮겨 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.FAILED);
    assertThat(result.summary()).isEqualTo(PhoneTaskLoop.DRAG_UNSUPPORTED).contains("업데이트");
  }

  @Test
  void givenEmptyHomeArea_whenLongPressing_thenLongPressAtSpot() {
    // given
    var phone = phone(7, state("One UI 홈", button("카카오톡", 300)));
    moves.add(move("phone_long_press", "node", 0, "x", 500, "y", 500));
    moves.add(move("phone_done", "result", "완료"));

    // when
    var result = loop(5, 60).run(7, "홈 화면 설정 열어 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    var press = sentOf(phone, "long_press");
    assertThat(press.path("x").asInt()).isEqualTo(540);
    assertThat(press.path("y").asInt()).isEqualTo(1200);
    assertThat(press.path("durationMs").asInt()).isEqualTo(PhoneTaskLoop.LONG_PRESS_MS);
  }

  @Test
  void givenOldPhoneWithoutLongPress_whenLongPressingIcon_thenSwipesInPlaceInstead() {
    // given: 옛 코디 앱은 long_press를 모르지만 같은 자리 swipe는 안다
    var phone = phone(7, state("One UI 홈", button("카카오톡", 300)));
    phone.answer("long_press", params -> "!unknown_method long_press");
    moves.add(move("phone_long_press", "node", 1, "x", 0, "y", 0));
    moves.add(move("phone_done", "result", "완료"));

    // when
    var result = loop(5, 60).run(7, "카카오톡 아이콘 길게 눌러 줘");

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    var swipe = sentOf(phone, "swipe");
    assertThat(swipe.path("startX").asInt()).isEqualTo(300).isEqualTo(swipe.path("endX").asInt());
    assertThat(swipe.path("startY").asInt()).isEqualTo(350).isEqualTo(swipe.path("endY").asInt());
    assertThat(swipe.path("duration").asInt()).isEqualTo(PhoneTaskLoop.LONG_PRESS_MS);
  }

  @Test
  void givenMissingNumber_whenLongPressing_thenNothingSentAndNoteRemembered() {
    // given
    var phone = phone(7, state("One UI 홈", button("카카오톡", 300)));
    moves.add(move("phone_long_press", "node", 9, "x", 0, "y", 0));
    moves.add(move("phone_done", "result", "완료"));

    // when
    loop(5, 60).run(7, "아이콘 길게 눌러 줘");

    // then
    assertThat(phone.methods()).doesNotContain("long_press", "swipe");
    assertThat(observations.get(1)).contains("길게 누를 곳을 찾지 못했음");
  }

  @Test
  void givenThinTextApp_whenPictureChanges_thenCountedAsMoved() {
    // given: 아래 메뉴 이름만 보이는 앱(이음큐브), 밀어 내려 사진이 바뀜
    var menu = List.of("홈", "[버튼] 일정", "[버튼] 발견", "[버튼] 공공", "[버튼] 마이");
    // when / then
    assertThat(PhoneTaskLoop.pictureMoved(menu, "AAA", "BBB")).isTrue();
    assertThat(PhoneTaskLoop.pictureMoved(menu, "AAA", "AAA")).isFalse();
    assertThat(PhoneTaskLoop.pictureMoved(menu, null, "BBB")).isFalse();
  }

  @Test
  void givenTextRichScreen_whenPictureChanges_thenTextDecides() {
    // given: 글이 충분한 화면은 글로 되풀이를 판단한다(시계·광고로 사진이 늘 바뀜)
    var article = List.of("가".repeat(200));
    // when / then
    assertThat(PhoneTaskLoop.pictureMoved(article, "AAA", "BBB")).isFalse();
  }

  @Test
  void givenPictureOnlyApp_whenSecondStep_thenCarefulEye() {
    // given: 아래 메뉴 이름만 글로 오는 앱(이음큐브)
    var menu = List.of("홈", "[버튼] 일정", "일정", "[버튼] 발견", "발견", "[버튼] 공공", "공공", "[버튼] 마이", "마이");
    // when
    boolean pictureOnly = PhoneTaskLoop.pictureOnly(menu);
    // then: 첫 걸음은 기본 눈, 둘째 걸음부터 꼼꼼한 눈
    assertThat(pictureOnly).isTrue();
    assertThat(PhoneTaskLoop.fallbackEye(true, "haiku", 0, 1, true)).isNull();
    assertThat(PhoneTaskLoop.fallbackEye(true, "haiku", 0, 2, true)).isEqualTo("terra");
  }

  @Test
  void givenHomeScreenLabels_whenChecked_thenNotPictureOnly() {
    // given: 홈 화면처럼 앱 이름이 글로 오는 화면
    var home = List.of("[버튼] 카메라", "[버튼] Muse", "[버튼] X", "[버튼] Play 스토어", "[버튼] OTP", "[버튼] 피클",
        "[버튼] Claude Duet", "[버튼] F2R", "[버튼] 코디", "[버튼] YouTube", "[버튼] AI 비서");
    // when / then
    assertThat(PhoneTaskLoop.pictureOnly(home)).isFalse();
    assertThat(PhoneTaskLoop.fallbackEye(true, "haiku", 0, 2, false)).isNull();
  }

  @Test
  void givenPictureOnlySwitch_whenNote_thenKeepGoingNotNewPath() {
    // given / when
    String picture = PhoneTaskLoop.fallbackNote(0, true);
    String stuck = PhoneTaskLoop.fallbackNote(2, true);
    // then: 사진 화면이라 바꾼 것은 하던 일을 잇고 다시 보내지 않게, 맴돌아 바꾼 것은 다른 길을 찾게
    assertThat(picture).contains("하던 일을 그대로").contains("같은 질문을 다시 보내지 말 것").doesNotContain("다른 길");
    assertThat(stuck).contains("다른 길을 찾을 것");
  }

  @Test
  void givenBlogEditor_whenHaikuSwapsTitleAndBody_thenServerPutsEachInRightField() {
    // given: 블로그 14-②(2026-12-19) 하이쿠가 본문 한 줄 요약을 제목 칸에, 제목을 본문 칸에 넣음
    var title = new PhoneScreen.Node(1, "입력칸", "", "제목", "", 0, 100, 1000, 200, true, true, false, false, null);
    var place = new PhoneScreen.Node(2, "버튼", "위치 추가", "", "", 0, 210, 1000, 280, true, false, false, false, null);
    var body = new PhoneScreen.Node(3, "입력칸", "", "", "", 0, 300, 1000, 900, true, true, false, false, null);
    var screen = new PhoneScreen("블로그", PhoneTaskLoop.BLOG_APP, true, 1080, 2400, List.of(title, place, body));
    String goal = "[레시피: 블로그 시리즈 발행]\n제목: [바뀌는 입시 14-②] 수시 원서 6장\n본문: 수시 원서는 여섯 장까지 쓴다.";

    // when
    var forTitle = PhoneTaskLoop.blogField(screen, body, "[바뀌는 입시 14-②] 수시 원서 6장", goal);
    var forBody = PhoneTaskLoop.blogField(screen, title, "수시 원서는 여섯 장까지 쓴다.", goal);
    var longBody = PhoneTaskLoop.blogField(screen, title, "여섯 장.\n".repeat(30), "블로그 글 올려");
    var unknown = PhoneTaskLoop.blogField(screen, body, "짧은 글", "블로그 글 올려");

    // then
    assertThat(forTitle).isSameAs(title);
    assertThat(forBody).isSameAs(body);
    assertThat(longBody).isSameAs(body);
    assertThat(unknown).isSameAs(body);
    // 한 줄 목표(「제목: A, 본문: B」)에서도 본문을 제목으로 보지 않는다
    assertThat(PhoneTaskLoop.blogField(screen, title, "수시 원서는 여섯 장", "제목: 수시 원서 6장, 본문: 수시 원서는 여섯 장")).isSameAs(body);
  }

  @Test
  void givenHomeOrSystemScreen_whenWorkApp_thenNotRemembered() {
    // given / when / then
    assertThat(PhoneTaskLoop.workApp(PhoneTaskLoop.BLOG_APP)).isTrue();
    assertThat(PhoneTaskLoop.workApp("com.sec.android.app.launcher")).isFalse();
    assertThat(PhoneTaskLoop.workApp("com.android.systemui")).isFalse();
    assertThat(PhoneTaskLoop.workApp(PhoneTaskLoop.CLAUDE_APP)).isFalse();
    assertThat(PhoneTaskLoop.workApp(null)).isFalse();
  }

  @Test
  void givenOtherApp_whenBlogField_thenChosenNodeKept() {
    // given: 블로그가 아닌 앱
    var a = new PhoneScreen.Node(1, "입력칸", "", "제목", "", 0, 100, 1000, 200, true, true, false, false, null);
    var screen = new PhoneScreen("메모", "com.samsung.android.app.notes", true, 1080, 2400, List.of(a));

    // when / then
    assertThat(PhoneTaskLoop.blogField(screen, a, "여섯 장.\n".repeat(30), "제목: x")).isSameAs(a);
  }

  @Test
  void givenRecipeTask_whenStaleGrows_thenTerraBeforeRepeatStop() {
    // given / when / then: 레시피 일도 되풀이 3번이면 눈을 바꾼다(멈춤 6번보다 먼저)
    assertThat(PhoneTaskLoop.trainedStale(true, 2)).isZero();
    assertThat(PhoneTaskLoop.trainedStale(true, PhoneTaskLoop.TRAINED_STALE)).isEqualTo(PhoneTaskLoop.TRAINED_STALE);
    assertThat(PhoneTaskLoop.TRAINED_STALE).isLessThan(PhoneTaskLoop.READ_STALE_STOP);
    assertThat(PhoneTaskLoop.fallbackEye(true, PhoneTaskLoop.DEFAULT_EYE, PhoneTaskLoop.trainedStale(true, 3), 10, false))
        .isEqualTo(PhoneTaskLoop.FALLBACK_EYE);
    assertThat(PhoneTaskLoop.trainedStale(false, 2)).isEqualTo(2);
  }

  @Test
  void givenClaudeAppComesToFrontMidTask_whenIntruded_thenReopensWorkApp() {
    // given: 블로그로 일하던 중 Claude 앱이 앞에 옴(14-②)
    var visited = new java.util.HashSet<>(Set.of(PhoneTaskLoop.BLOG_APP));

    // when / then
    assertThat(PhoneTaskLoop.intruded(PhoneTaskLoop.BLOG_APP, PhoneTaskLoop.CLAUDE_APP, visited, "블로그 글 올려", 0))
        .isEqualTo(PhoneTaskLoop.BLOG_APP);
    assertThat(PhoneTaskLoop.intruded(PhoneTaskLoop.BLOG_APP, PhoneTaskLoop.CODI_APP, visited, "블로그 글 올려", 0))
        .isEqualTo(PhoneTaskLoop.BLOG_APP);
    // 목표가 Claude 앱 일, 이미 쓴 앱, 다시 열기 한도, 하던 앱 없음은 그대로 둔다
    assertThat(PhoneTaskLoop.intruded(PhoneTaskLoop.BLOG_APP, PhoneTaskLoop.CLAUDE_APP, visited, "Claude 앱에 물어봐", 0)).isNull();
    visited.add(PhoneTaskLoop.CLAUDE_APP);
    assertThat(PhoneTaskLoop.intruded(PhoneTaskLoop.BLOG_APP, PhoneTaskLoop.CLAUDE_APP, visited, "블로그 글 올려", 0)).isNull();
    assertThat(PhoneTaskLoop.intruded(PhoneTaskLoop.BLOG_APP, PhoneTaskLoop.CODI_APP, Set.of(), "블로그", PhoneTaskLoop.REOPEN_LIMIT)).isNull();
    assertThat(PhoneTaskLoop.intruded(null, PhoneTaskLoop.CODI_APP, Set.of(), "블로그", 0)).isNull();
  }

  @Test
  @DisplayName("given 이름 없는 ↑ 전송 아이콘·마이크·화면 끝 떠 있는 동그라미 when 전송 아이콘을 찾으면 then 입력 상자 안 가장 오른쪽 ↑만 고른다")
  void sendIconNearPicksUnlabeledArrowInsideComposer() {
    // given (실사용 2026-12-20 챗지피티·피클 화면 모양)
    var field = new PhoneScreen.Node(1, "입력칸", "F2R 비서방 질문", "", "", 40, 540, 760, 1080, true, true, false, false, null);
    var plus = new PhoneScreen.Node(2, "버튼", "", "", "", 50, 1120, 120, 1190, true, false, false, false, null);
    var mic = new PhoneScreen.Node(3, "버튼", "마이크", "", "", 590, 1120, 650, 1190, true, false, false, false, null);
    var arrow = new PhoneScreen.Node(4, "버튼", "", "", "", 690, 1115, 765, 1195, true, false, false, false, null);
    var bubble = new PhoneScreen.Node(5, "버튼", "", "", "", 700, 1190, 800, 1280, true, false, false, false, null);
    var screen = new PhoneScreen("ChatGPT", "com.openai.chatgpt", true, 810, 2000, List.of(field, plus, mic, arrow, bubble));
    // when
    var send = PhoneTaskLoop.sendIconNear(screen, field);
    // then
    assertThat(send).isEqualTo(arrow);
  }

  @Test
  @DisplayName("given 입력칸 오른쪽에 결제 단추만 있을 때 when 전송 아이콘을 찾으면 then 고르지 않는다")
  void sendIconNearSkipsPaymentButton() {
    // given
    var field = new PhoneScreen.Node(1, "입력칸", "", "", "", 40, 540, 760, 1080, true, true, false, false, null);
    var pay = new PhoneScreen.Node(2, "버튼", "업그레이드", "", "", 600, 1110, 760, 1190, true, false, false, false, null);
    var screen = new PhoneScreen("앱", "x", true, 810, 2000, List.of(field, pay));
    // when
    var send = PhoneTaskLoop.sendIconNear(screen, field);
    // then
    assertThat(send).isNull();
  }

  @Test
  @DisplayName("given 제미나이 채팅 칸(채팅|태스크 고르기) when 태스크 단추를 찾으면 then 「태스크」를 고르고, 이미 태스크 칸이면 고르지 않는다")
  void taskModeTabPicksTaskOnlyInChatMode() {
    // given (원장 사진 2026-12-20)
    var chat = new PhoneScreen.Node(1, "버튼", "채팅", "", "", 230, 990, 375, 1055, true, false, false, false, null);
    var task = new PhoneScreen.Node(2, "버튼", "태스크", "", "", 395, 990, 585, 1055, true, false, false, false, null);
    var chatField = new PhoneScreen.Node(3, "입력칸", "", "Gemini에게 물어보기", "", 165, 1100, 560, 1190, true, true, false, false, null);
    var taskField = new PhoneScreen.Node(3, "입력칸", "", "태스크를 설명하세요", "", 165, 1100, 560, 1190, true, true, false, false, null);
    // when
    var inChat = PhoneTaskLoop.taskModeTab(new PhoneScreen("Gemini", "g", true, 810, 2000, List.of(chat, task, chatField)), chatField);
    var inTask = PhoneTaskLoop.taskModeTab(new PhoneScreen("Gemini", "g", true, 810, 2000, List.of(chat, task, taskField)), taskField);
    // then
    assertThat(inChat).isEqualTo(task);
    assertThat(inTask).isNull();
  }

  @Test
  void givenBrainNotesText_whenLaterSteps_thenNoteStaysUntilTaskEnds() {
    // given: 적은 뒤 다시 보기 두 번, 그다음 새 작업
    phone(7, state("메모", text("우유 2개, 달걀 30구", 200)));
    moves.add(move("phone_note", "name", "장보기", "text", "우유 2개, 달걀 30구"));
    moves.add(move("phone_screen"));
    moves.add(move("phone_done", "result", "완료"));
    moves.add(move("phone_done", "result", "완료"));
    var loop = loop(5, 60);
    // when
    var first = loop.run(7, "장보기 메모를 쇼핑 앱에 옮겨 줘");
    var second = loop.run(7, "메모 앱 열어 줘");
    // then
    assertThat(first.status()).isEqualTo(Status.DONE);
    assertThat(second.status()).isEqualTo(Status.DONE);
    assertThat(observations.get(0)).doesNotContain("\"notes\"");
    assertThat(observations.get(1)).contains("\"notes\":{\"장보기\":\"우유 2개, 달걀 30구\"}", "메모했음: 장보기");
    assertThat(observations.get(2)).contains("\"notes\":{\"장보기\":\"우유 2개, 달걀 30구\"}");
    assertThat(observations.get(3)).doesNotContain("\"notes\"");
  }

  @Test
  void givenNoteLimits_whenNoting_thenSameNameReplacesAndOverflowIsTold() {
    // given
    var notes = new java.util.LinkedHashMap<String, String>();
    // when
    for (int i = 0; i < PhoneTaskLoop.NOTES_MAX; i++) PhoneTaskLoop.note(notes, "메모" + i, "글");
    String over = PhoneTaskLoop.note(notes, "하나 더", "글");
    String replaced = PhoneTaskLoop.note(notes, "메모0", "바뀐 글");
    String longText = PhoneTaskLoop.note(notes, "메모1", "가".repeat(PhoneTaskLoop.NOTE_LIMIT + 1));
    String empty = PhoneTaskLoop.note(notes, " ", "글");
    String longName = PhoneTaskLoop.note(notes, "가".repeat(41), "글");
    // then
    assertThat(over).contains("더 적지 못했음");
    assertThat(notes).hasSize(PhoneTaskLoop.NOTES_MAX).doesNotContainKey("하나 더").containsEntry("메모0", "바뀐 글");
    assertThat(replaced).isEqualTo("메모했음: 메모0");
    assertThat(longText).contains("나머지는 다른 이름으로");
    assertThat(empty).contains("적지 않았음");
    assertThat(longName).contains("짧은 이름으로");
  }
}
