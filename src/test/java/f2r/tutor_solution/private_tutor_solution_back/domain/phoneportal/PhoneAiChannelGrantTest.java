package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneAiChannelSendTest.move;
import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneAiChannelSendTest.taps;
import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.*;
import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.SendGrant;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 승인 카드로 미리 승인한 보내기(원장 결정 2026-12-15 「카드 승인으로 보내기」): 「비서들에게 묻기」 카드에서 승인한 앱·질문이면 허용 목록이
 * 비어 있어도 한 번 바로 보낸다. 다른 검사(패키지·대화방 제목·보내기 단추만·로그인 화면 아님·코디가 넣은 글 = 승인한 질문·개인정보)는 그대로다.
 * 시험용 앱 이름은 AI 앱 이름 목록에 걸리지 않는 가상의 이름을 써서 미리 승인한 보내기만 따로 본다.
 */
class PhoneAiChannelGrantTest {
  static final String PKG = "com.test.moduai";
  static final String APP = "모두앱";
  static final long USER = 7;
  static final long ACADEMY = 12;
  static final String QUESTION = "학원 겨울방학 특강 홍보 문구 한 줄";

  final MemoryStore store = new MemoryStore();
  final Instant now = Instant.parse("2026-12-15T00:00:00Z");
  final InstantSource clock = () -> now;
  final PhonePortalConnections connections = new PhonePortalConnections(store, clock, 10, 1);
  final PhonePortalAccess access = new PhonePortalAccess(store, connections, clock, true);
  final PhoneScreenshots screenshots = new PhoneScreenshots(store, clock);
  final Deque<PhoneBrain.Move> moves = new ArrayDeque<>();
  final PhoneBrain brain = (goal, observation, jpeg) ->
      moves.isEmpty() ? new PhoneBrain.Move("phone_done", Map.of("result", "끝")) : moves.removeFirst();
  /** 가짜 학원 명단(가상의 이름). */
  final List<String> roster = List.of("홍길동", "김가상");

  /** 허용 목록은 비어 있다(기본값). */
  PhoneTaskLoop loop() {
    var channels = new PhoneAiChannels(new PhoneAiChannelSendTest.MemoryChannels(),
        academy -> academy == ACADEMY ? roster : List.of(), store, clock);
    return new PhoneTaskLoop(brain, connections, access, store, screenshots, clock, 10, 60, 0, 0, channels);
  }

  /** 제목(100) + 입력칸(2000) + 「전송」(2100) 대화 화면. extra는 뒤에 붙는 요소. */
  static String chat(String pkg, String title, String typedText, String... extra) {
    var nodes = new java.util.ArrayList<String>(List.of(text(title, 100),
        node("android.widget.EditText", typedText, "", "", 2000, true, true, false), button("전송", 2100)));
    nodes.addAll(List.of(extra));
    return stateIn(pkg, APP, nodes.toArray(String[]::new));
  }

  FakePortal phone(String state) {
    access.issue(USER, true);
    var phone = new FakePortal().attach(connections, USER).answer("state", params -> state).answer("screenshot", params -> PNG)
        .answer("packages", params -> "[{\"packageName\":\"" + PKG + "\",\"label\":\"" + APP + "\"}]");
    connections.open(USER, phone);
    return phone;
  }

  void typeThenSend(String text) {
    moves.add(move("phone_type", "node", 2, "text", text));
    moves.add(move("phone_tap", "node", 3));
    moves.add(move("phone_done", "result", "답을 읽었어요"));
  }

  PhoneTaskRunner.Result send(String typed, SendGrant grant) {
    typeThenSend(typed);
    return loop().start(USER, ACADEMY, "모두앱에게 묻기", "codi-ask-1-x", null, null, grant);
  }

  @Test
  void givenGrantAndAllChecksPass_whenSending_thenSentWithoutApprovalAndRecorded() {
    // given
    var phone = phone(chat(PKG, APP, QUESTION));

    // when
    var result = send(QUESTION, new SendGrant(QUESTION, PKG, APP));

    // then: 입력칸(2050) 뒤 전송(2150)을 승인 없이 눌렀고, 기존 기록 표에 한 건(동작 기록에는 글 없음)
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(taps(phone)).containsExactly(2050, 2150);
    assertThat(store.aiSends).singleElement().satisfies(row -> {
      assertThat(row[1]).isEqualTo(PKG);
      assertThat(row[2]).isEqualTo(APP);
      assertThat(row[5]).isEqualTo(QUESTION);
    });
    assertThat(store.events).contains(USER + ":ai_channel_send:ok");
    assertThat(String.join(" ", store.events)).doesNotContain(QUESTION);
  }

  @Test
  void givenGrantWithoutPackage_whenSending_thenPackageFoundByAppNameAndSent() {
    // given: 카드에 패키지가 없는 비서(이름으로 설치 앱 목록에서 찾는다)
    var phone = phone(chat(PKG, APP, QUESTION));

    // when
    var result = send(QUESTION, new SendGrant(QUESTION, null, APP));

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(taps(phone)).containsExactly(2050, 2150);
    assertThat(store.aiSends).hasSize(1);
  }

  @Test
  void givenGrantAndOnlyWhitespaceDiffers_whenSending_thenSent() {
    // given
    String spaced = "학원  겨울방학 특강   홍보 문구 한 줄 ";
    phone(chat(PKG, APP, spaced));

    // when
    var result = send(spaced, new SendGrant(QUESTION, PKG, APP));

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
  }

  @Test
  void givenGrantButTypedTextDiffers_whenSending_thenStopsForApproval() {
    // given: 승인한 질문은 「한 줄」인데 코디가 다른 글을 넣었다
    String other = "학원 겨울방학 특강 홍보 문구를 3~5문장으로";
    var phone = phone(chat(PKG, APP, other));

    // when
    var result = send(other, new SendGrant(QUESTION, PKG, APP));

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:grant_text");
  }

  @Test
  void givenGrantButOtherAppInFront_whenSending_thenStopsForApproval() {
    // given: 승인한 앱이 아닌 다른 앱
    var phone = phone(chat("com.test.other", APP, QUESTION));

    // when
    var result = send(QUESTION, new SendGrant(QUESTION, PKG, APP));

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.events).contains(USER + ":ai_channel:grant_package");
  }

  @Test
  void givenGrantButStudentName_whenSending_thenStopsForApproval() {
    // given: 승인한 질문이어도 학생 이름이 들어 있으면 지금처럼 승인
    String question = "홍길동 학생 겨울방학 특강 홍보 문구 한 줄";
    phone(chat(PKG, APP, question));

    // when
    var result = send(question, new SendGrant(question, PKG, APP));

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:pii_student");
  }

  @Test
  void givenGrantButPhoneNumber_whenSending_thenStopsForApproval() {
    // given
    String question = "010-1234-5678로 상담 받는 특강 홍보 문구 한 줄";
    phone(chat(PKG, APP, question));

    // when
    var result = send(question, new SendGrant(question, PKG, APP));

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.events).contains(USER + ":ai_channel:pii_pattern");
  }

  @Test
  void givenGrantButLoginScreen_whenSending_thenStopsForApproval() {
    // given: 화면에 비밀번호 칸이 있다
    phone(chat(PKG, APP, QUESTION, field("비밀번호", "pw", 1500, true)));

    // when
    var result = send(QUESTION, new SendGrant(QUESTION, PKG, APP));

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:login_screen");
  }

  @Test
  void givenGrantAlreadyUsed_whenSendingAgainInSameTask_thenSecondSendStopsForApproval() {
    // given: 같은 작업에서 두 번째 보내기
    var phone = phone(chat(PKG, APP, QUESTION));
    moves.add(move("phone_type", "node", 2, "text", QUESTION));
    moves.add(move("phone_tap", "node", 3));
    moves.add(move("phone_type", "node", 2, "text", QUESTION));
    moves.add(move("phone_tap", "node", 3));

    // when
    var result = loop().start(USER, ACADEMY, "모두앱에게 묻기", "codi-ask-1-x", null, null, new SendGrant(QUESTION, PKG, APP));

    // then: 첫 번째만 보냈다
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050, 2150, 2050);
    assertThat(store.aiSends).hasSize(1);
  }

  @Test
  void givenKakaoGrantAndPersonRoom_whenSending_thenStopsForApproval() {
    // given: 카카오톡은 승인한 대화방 이름이 제목에 있어야 한다(가상의 방 이름)
    phone(chat("com.kakao.talk", "친구", QUESTION));

    // when
    var result = send(QUESTION, new SendGrant(QUESTION, "com.kakao.talk", "가상비서방"));

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.events).contains(USER + ":ai_channel:grant_title");
    assertThat(store.aiSends).isEmpty();
  }

  @Test
  void givenKakaoGrantAndApprovedRoom_whenSending_thenSent() {
    // given
    phone(chat("com.kakao.talk", "모두의 AI 가상비서방", QUESTION));

    // when
    var result = send(QUESTION, new SendGrant(QUESTION, "com.kakao.talk", "가상비서방"));

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(store.aiSends).singleElement().satisfies(row -> assertThat(row[2]).isEqualTo("가상비서방"));
  }

  @Test
  void givenNoGrant_whenSending_thenStopsForApprovalAsBefore() {
    // given
    var phone = phone(chat(PKG, APP, QUESTION));

    // when
    var result = send(QUESTION, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.aiSends).isEmpty();
  }

  @Test
  void givenGrantButAcademyUnknown_whenChecking_thenApproval() {
    // given
    var channels = PhoneAiChannels.none();
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(chat(PKG, APP, QUESTION)));

    // when
    var verdict = channels.checkGrant(USER, null, screen, screen.node(3), QUESTION, new SendGrant(QUESTION, PKG, APP), PKG);

    // then
    assertThat(verdict.auto()).isFalse();
    assertThat(verdict.reason()).isEqualTo("academy_unknown");
  }

  @Test
  void givenGrants_whenFindingPackage_thenCardPackageOrInstalledAppByName() {
    // given
    var apps = List.of(PortalProtocol.JSON.readTree("{\"packageName\":\"" + PKG + "\",\"label\":\"" + APP + "\"}"));

    // when / then
    assertThat(PhoneTaskLoop.grantPackage(new SendGrant(QUESTION, "com.kakao.talk", "방"), apps)).isEqualTo("com.kakao.talk");
    assertThat(PhoneTaskLoop.grantPackage(new SendGrant(QUESTION, null, APP), apps)).isEqualTo(PKG);
    assertThat(PhoneTaskLoop.grantPackage(new SendGrant(QUESTION, null, "없는앱"), apps)).isNull();
    assertThat(PhoneTaskLoop.grantPackage(new SendGrant(QUESTION, null, APP), null)).isNull();
    assertThat(PhoneTaskLoop.grantPackage(null, apps)).isNull();
  }

  @Test
  void givenScreenTitles_whenCheckingRoom_thenOnlyTopAreaCounts() {
    // given
    var top = PhoneScreen.parse(PortalProtocol.JSON.readTree(chat("com.kakao.talk", "모두의 AI 가상비서방", "")));
    var bottom = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.kakao.talk", "카카오톡", text("친구", 100),
        text("가상비서방 써 봤어?", 1500))));

    // when / then
    assertThat(PhoneAiChannels.titleHas(top, "가상비서방")).isTrue();
    assertThat(PhoneAiChannels.titleHas(bottom, "가상비서방")).isFalse();
    assertThat(PhoneAiChannels.titleHas(top, " ")).isFalse();
  }

  // ---------------------------------------------------------------- 단계 알림(원장 지시 2026-12-15: 찾음·보냄을 따로 확인)

  @Test
  void givenSentTextAppearsInChat_whenSendingWithGrant_thenReachedThenSentReported() {
    // given: 「전송」을 누르면 입력칸이 비고 대화에 보낸 글이 새로 보인다
    var phone = phone(chat(PKG, APP, QUESTION));
    phone.answer("state", params -> taps(phone).contains(2150)
        ? chat(PKG, APP, "", text(QUESTION, 1500)) : chat(PKG, APP, QUESTION));
    var stages = new java.util.ArrayList<PhoneTaskRunner.GrantStage>();

    // when
    var result = send(QUESTION, new SendGrant(QUESTION, PKG, APP, stages::add));

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(stages).containsExactly(PhoneTaskRunner.GrantStage.REACHED, PhoneTaskRunner.GrantStage.SENT);
  }

  @Test
  void givenSendPressedButTextNotInChat_whenSendingWithGrant_thenSentUnseenReported() {
    // given: 눌렀지만 대화에 보낸 글이 보이지 않는다(입력칸에 그대로)
    phone(chat(PKG, APP, QUESTION));
    var stages = new java.util.ArrayList<PhoneTaskRunner.GrantStage>();

    // when
    send(QUESTION, new SendGrant(QUESTION, PKG, APP, stages::add));

    // then: 누른 것만으로 「보냄」이라 하지 않는다
    assertThat(stages).containsExactly(PhoneTaskRunner.GrantStage.REACHED, PhoneTaskRunner.GrantStage.SENT_UNSEEN);
  }

  @Test
  void givenSameQuestionAlreadyInChat_whenCountingBubbles_thenOnlyNewBubbleCounts() {
    // given: 앞서 물은 같은 질문이 대화에 이미 하나 있다(다시 묻기)
    var before = PhoneScreen.parse(PortalProtocol.JSON.readTree(chat(PKG, APP, QUESTION, text(QUESTION, 900))));
    var after = PhoneScreen.parse(PortalProtocol.JSON.readTree(chat(PKG, APP, "", text(QUESTION, 900), text(QUESTION, 1500))));

    // when / then: 입력칸 글은 세지 않고, 대화 글만 센다
    assertThat(PhoneAiChannels.bubbles(before, QUESTION)).isEqualTo(1);
    assertThat(PhoneAiChannels.bubbles(after, QUESTION)).isEqualTo(2);
    assertThat(PhoneAiChannels.bubbles(after, "")).isZero();
  }

  @Test
  void givenOtherAppOrOtherKakaoRoom_whenCheckingReached_thenFalse() {
    // given
    var mine = PhoneScreen.parse(PortalProtocol.JSON.readTree(chat(PKG, APP, "")));
    var kakaoOther = PhoneScreen.parse(PortalProtocol.JSON.readTree(chat("com.kakao.talk", "다른 방", "")));
    var kakaoMine = PhoneScreen.parse(PortalProtocol.JSON.readTree(chat("com.kakao.talk", "톡톡박사", "")));

    // when / then
    assertThat(PhoneAiChannels.reached(mine, PKG, APP)).isTrue();
    assertThat(PhoneAiChannels.reached(mine, "com.other", APP)).isFalse();
    assertThat(PhoneAiChannels.reached(mine, null, APP)).isFalse();
    assertThat(PhoneAiChannels.reached(kakaoOther, "com.kakao.talk", "톡톡박사")).isFalse();
    assertThat(PhoneAiChannels.reached(kakaoMine, "com.kakao.talk", "톡톡박사")).isTrue();
  }

  @Test
  void givenGrant_whenBrainAsksApprovalForSendButton_thenStillSentOnceWithoutSecondApproval() {
    // given: 두뇌가 전송 단추에 phone_tap 대신 승인 요청을 골랐다
    var phone = phone(chat(PKG, APP, QUESTION));
    moves.add(move("phone_type", "node", 2, "text", QUESTION));
    moves.add(move("phone_ask_approval", "node", 3, "summary", "전송 버튼"));
    moves.add(move("phone_done", "result", "답을 읽었어요"));

    // when
    var result = loop().start(USER, ACADEMY, "모두앱에게 묻기", "codi-ask-1-x", null, null, new SendGrant(QUESTION, PKG, APP));

    // then: 카드 승인으로 바로 보냈다
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(taps(phone)).containsExactly(2050, 2150);
    assertThat(store.aiSends).hasSize(1);
  }

  @Test
  void givenNoGrant_whenBrainAsksApprovalForSendButton_thenStillPausesForHuman() {
    // given: 카드 승인도 허용 목록도 없다
    var phone = phone(chat(PKG, APP, QUESTION));
    moves.add(move("phone_type", "node", 2, "text", QUESTION));
    moves.add(move("phone_ask_approval", "node", 3, "summary", "전송 버튼"));

    // when
    var result = loop().start(USER, ACADEMY, "모두앱에게 묻기", "codi-ask-1-x", null, null, null);

    // then: 누르지 않고 사람 승인을 기다린다
    assertThat(result.status()).isNotEqualTo(Status.DONE);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.aiSends).isEmpty();
  }

  @Test
  void givenGrant_whenBrainAsksApprovalForNonFinalButton_thenPausesAsBefore() {
    // given: 마지막 단추가 아닌 곳(제목)에 승인 요청
    var phone = phone(chat(PKG, APP, QUESTION));
    moves.add(move("phone_ask_approval", "node", 1, "summary", "제목"));

    // when
    var result = loop().start(USER, ACADEMY, "모두앱에게 묻기", "codi-ask-1-x", null, null, new SendGrant(QUESTION, PKG, APP));

    // then
    assertThat(result.status()).isNotEqualTo(Status.DONE);
    assertThat(taps(phone)).isEmpty();
  }
}
