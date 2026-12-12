package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.*;
import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 미리 허용한 AI 비서 채널에는 질문을 승인 없이 보내고, 그 밖에는 지금처럼 승인 카드로 멈춘다(B안 2026-12-12). */
class PhoneAiChannelSendTest {
  static final String PKG = "com.test.messenger";
  static final String CHANNEL = "테스트비서";
  static final String ENTRY = PKG + "|" + CHANNEL;
  static final long USER = 7;
  static final long ACADEMY = 12;

  final MemoryStore store = new MemoryStore();
  final Instant now = Instant.parse("2026-12-12T00:00:00Z");
  final InstantSource clock = () -> now;
  final PhonePortalConnections connections = new PhonePortalConnections(store, clock, 10, 1);
  final PhonePortalAccess access = new PhonePortalAccess(store, connections, clock, true);
  final PhoneScreenshots screenshots = new PhoneScreenshots(store, clock);
  final Deque<PhoneBrain.Move> moves = new ArrayDeque<>();
  final PhoneBrain brain = (goal, observation, jpeg) ->
      moves.isEmpty() ? new PhoneBrain.Move("phone_done", Map.of("result", "끝")) : moves.removeFirst();
  /** 가짜 학원 명단(가상의 이름). */
  final List<String> roster = List.of("홍길동", "김가상");

  PhoneAiChannels channels(List<String> entries) {
    return new PhoneAiChannels(entries, academy -> academy == ACADEMY ? roster : List.of());
  }

  PhoneTaskLoop loop(PhoneAiChannels channels) {
    return new PhoneTaskLoop(brain, connections, access, store, screenshots, clock, 10, 60, 0, 0, channels);
  }

  /** 위쪽 제목(title) + 질문이 든 입력칸(2000) + 「전송」 단추(2100) 대화방 화면. */
  static String chat(String pkg, String title, String question) {
    return stateIn(pkg, "메신저", text(title, 100),
        node("android.widget.EditText", question, "", "", 2000, true, true, false), button("전송", 2100));
  }

  FakePortal phone(String state) {
    access.issue(USER, true);
    var phone = new FakePortal().attach(connections, USER).answer("state", params -> state).answer("screenshot", params -> PNG);
    connections.open(USER, phone);
    return phone;
  }

  static PhoneBrain.Move move(String tool, Object... args) {
    var map = new LinkedHashMap<String, Object>();
    for (int i = 0; i < args.length; i += 2) map.put((String) args[i], args[i + 1]);
    return new PhoneBrain.Move(tool, map);
  }

  /** 입력칸(2번)에 질문을 넣고 전송(3번)을 누른 뒤 끝낸다. */
  void typeThenSend(String question) {
    moves.add(move("phone_type", "node", 2, "text", question));
    moves.add(move("phone_tap", "node", 3));
    moves.add(move("phone_done", "result", "답을 읽었어요"));
  }

  static List<Integer> taps(FakePortal phone) {
    return phone.sent.stream().filter(n -> "tap".equals(n.path("method").asText()))
        .map(n -> n.path("params").path("y").asInt()).toList();
  }

  @Test
  void givenAllowedChannelAndCleanQuestion_whenSending_thenSentWithoutApprovalAndRecorded() {
    // given
    String question = "중학생 영어 단어 외우는 좋은 방법 알려 줘";
    var phone = phone(chat(PKG, CHANNEL, question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.of(ENTRY))).start(USER, ACADEMY, "테스트비서에게 질문해 줘", "turn", null, null);

    // then: 입력칸 누름(2050) 뒤 전송(2150)을 승인 없이 눌렀고, 질문 한 건이 기록됐다(글 원문은 기록 표에만, 동작 기록에는 없음)
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(taps(phone)).containsExactly(2050, 2150);
    assertThat(store.aiSends).singleElement().satisfies(row -> {
      assertThat(row[0]).isEqualTo(USER);
      assertThat(row[1]).isEqualTo(PKG);
      assertThat(row[2]).isEqualTo(CHANNEL);
      assertThat((String) row[3]).hasSize(64);
      assertThat(row[4]).isEqualTo(question.length());
      assertThat(row[5]).isEqualTo(question);
    });
    assertThat(store.events).contains(USER + ":ai_channel_send:ok");
    assertThat(String.join(" ", store.events)).doesNotContain(question);
  }

  @Test
  void givenAllowedChannelAndStudentName_whenSending_thenStopsForApproval() {
    // given
    String question = "홍길동 학생 영어 공부 방법 알려 줘";
    var phone = phone(chat(PKG, CHANNEL, question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.of(ENTRY))).start(USER, ACADEMY, "질문해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:pii_student");
  }

  @Test
  void givenAllowedChannelAndPhoneNumber_whenSending_thenStopsForApproval() {
    // given
    String question = "010-1234-5678 번호로 연락하는 방법 알려 줘";
    var phone = phone(chat(PKG, CHANNEL, question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.of(ENTRY))).start(USER, ACADEMY, "질문해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:pii_pattern");
  }

  @Test
  void givenPersonChatNotOnAllowlist_whenSending_thenStopsForApproval() {
    // given: 같은 앱이지만 다른 사람 대화방
    String question = "내일 몇 시에 만나?";
    var phone = phone(chat(PKG, "친구", question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.of(ENTRY))).start(USER, ACADEMY, "보내 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:not_allowed_chat");
  }

  @Test
  void givenEmptyAllowlist_whenSendingToAnyChat_thenStopsForApprovalAsBefore() {
    // given
    String question = "중학생 영어 단어 외우는 좋은 방법 알려 줘";
    var phone = phone(chat(PKG, CHANNEL, question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.of())).start(USER, ACADEMY, "질문해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.aiSends).isEmpty();
  }

  @Test
  void givenAllowedChannelButAcademyUnknown_whenSending_thenStopsForApproval() {
    // given: 학원을 모르는 시작(명단 확인 불가)
    String question = "중학생 영어 단어 외우는 좋은 방법 알려 줘";
    var phone = phone(chat(PKG, CHANNEL, question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.of(ENTRY))).start(USER, "질문해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.events).contains(USER + ":ai_channel:roster_unknown");
  }

  @Test
  void givenAllowedChannelButRecordFails_whenSending_thenStopsForApproval() {
    // given: 기록을 남길 수 없으면 보내지 않는다
    store.failAiSend = true;
    String question = "중학생 영어 단어 외우는 좋은 방법 알려 줘";
    var phone = phone(chat(PKG, CHANNEL, question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.of(ENTRY))).start(USER, ACADEMY, "질문해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
  }

  @Test
  void givenAllowedChannelButTextNotTypedByCodi_whenSending_thenStopsForApproval() {
    // given: 입력칸에 이미 들어 있던 글(코디가 넣지 않음)
    var phone = phone(chat(PKG, CHANNEL, "중학생 영어 공부법"));
    moves.add(move("phone_tap", "node", 3));

    // when
    var result = loop(channels(List.of(ENTRY))).start(USER, ACADEMY, "보내 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:no_typed_text");
  }

  @Test
  void givenChannelNameOnlyInMessageArea_whenCheckingScreen_thenNotTreatedAsTitle() {
    // given: 채널 이름이 화면 아래쪽(대화 글)에만 있다
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn(PKG, "메신저", text("친구", 100),
        text(CHANNEL, 1500), node("android.widget.EditText", "질문", "", "", 2000, true, true, false), button("전송", 2100))));

    // when
    var channel = channels(List.of(ENTRY)).channelOn(screen);

    // then
    assertThat(channel).isNull();
  }

  @Test
  void givenOtherAppPackageWithSameTitle_whenCheckingScreen_thenNotAllowed() {
    // given
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(chat("com.other.app", CHANNEL, "질문")));

    // when / then
    assertThat(channels(List.of(ENTRY)).channelOn(screen)).isNull();
  }

  @Test
  void givenEntriesWithExtraSpaces_whenParsing_thenWhitespaceNormalizedAndBrokenEntriesSkipped() {
    // given
    var entries = List.of(" com.test.messenger |  테스트   비서 ", "no-bar", "|빈패키지", "com.x|  ");

    // when
    var parsed = PhoneAiChannels.parse(entries);

    // then
    assertThat(parsed).containsExactly(new PhoneAiChannels.Channel("com.test.messenger", "테스트 비서"));
  }

  @Test
  void givenTexts_whenCheckingPersonalPatterns_thenContactsAndScoresCaught() {
    // given / when / then
    assertThat(PhoneAiChannels.personal("메일은 test@example.com 이에요")).isTrue();
    assertThat(PhoneAiChannels.personal("02-123-4567로 전화")).isTrue();
    assertThat(PhoneAiChannels.personal("이번 시험 85점 받았어")).isTrue();
    assertThat(PhoneAiChannels.personal("수학 2등급이야")).isTrue();
    assertThat(PhoneAiChannels.personal("중학생 영어 단어 외우는 방법")).isFalse();
  }

  @Test
  void givenRosterNames_whenCheckingMentions_thenFullAndGivenNameCaughtButOrdinaryWordsNot() {
    // given
    var names = List.of("홍길동", "김가상");

    // when / then
    assertThat(PhoneAiChannels.mentionsStudent("홍 길 동 숙제 봐 줘", names)).isTrue();
    assertThat(PhoneAiChannels.mentionsStudent("길동이가 숙제를 안 했어", names)).isTrue();
    assertThat(PhoneAiChannels.mentionsStudent("가상 학생 상담 문구", names)).isTrue();
    assertThat(PhoneAiChannels.mentionsStudent("가상현실 수업 아이디어", names)).isFalse();
  }

  @Test
  void givenSendButtonMixedWithPayment_whenCheckingSendOnly_thenFalse() {
    // given
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn(PKG, "메신저", button("전송", 100), button("결제 후 전송", 300))));

    // when / then
    assertThat(PhoneAiChannels.sendOnly(screen.node(1))).isTrue();
    assertThat(PhoneAiChannels.sendOnly(screen.node(2))).isFalse();
  }
}
