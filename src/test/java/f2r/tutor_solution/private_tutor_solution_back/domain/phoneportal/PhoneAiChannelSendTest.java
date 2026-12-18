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
  static final String[] ENTRY = {PKG, CHANNEL};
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

  final MemoryChannels saved = new MemoryChannels();

  /** 원장(USER)·학원(ACADEMY)의 허용 목록을 저장소에 넣고 그 저장소를 읽는 판단기를 만든다. */
  PhoneAiChannels channels(List<String[]> entries) {
    for (var entry : entries) saved.add(USER, ACADEMY, entry[0], entry[1], now);
    return new PhoneAiChannels(saved, academy -> academy == ACADEMY ? roster : List.of(), store, clock);
  }

  /** 시험용 허용 목록 저장소(DB 대신). */
  static final class MemoryChannels implements PhoneAiChannelStore {
    final java.util.List<Object[]> rows = new java.util.ArrayList<>();
    long next = 1;

    @Override public List<Row> list(long userId, long academyId) {
      return rows.stream().filter(r -> (long) r[1] == userId && (long) r[2] == academyId)
          .map(r -> new Row((long) r[0], (String) r[3], (String) r[4], now())).toList();
    }

    @Override public long add(long userId, long academyId, String appPackage, String channelName, Instant now) {
      if (list(userId, academyId).stream().anyMatch(r -> r.appPackage().equals(appPackage) && r.channelName().equals(channelName)))
        throw new IllegalStateException("이미 허용한 채널이에요.");
      rows.add(new Object[] {next, userId, academyId, appPackage, channelName});
      return next++;
    }

    @Override public boolean delete(long userId, long academyId, long id) {
      return rows.removeIf(r -> (long) r[0] == id && (long) r[1] == userId && (long) r[2] == academyId);
    }

    private static Instant now() {
      return Instant.parse("2026-12-12T00:00:00Z");
    }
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
    var result = loop(channels(List.<String[]>of(ENTRY))).start(USER, ACADEMY, "테스트비서에게 질문해 줘", "turn", null, null);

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
    var result = loop(channels(List.<String[]>of(ENTRY))).start(USER, ACADEMY, "질문해 줘", "turn", null, null);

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
    var result = loop(channels(List.<String[]>of(ENTRY))).start(USER, ACADEMY, "질문해 줘", "turn", null, null);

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
    // 원장이 「보내 줘」라고 하지 않은 경우(보내라고 하면 원장 결정 2026-12-17로 한 번 보낸다).
    typeThenSend(question);

    // when
    var result = loop(channels(List.<String[]>of(ENTRY))).start(USER, ACADEMY, "답장 써 줘", "turn", null, null);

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
    var result = loop(channels(List.<String[]>of())).start(USER, ACADEMY, "질문해 줘", "turn", null, null);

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
    var result = loop(channels(List.<String[]>of(ENTRY))).start(USER, "질문해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.events).contains(USER + ":ai_channel:academy_unknown");
  }

  @Test
  void givenAllowedChannelButRecordFails_whenSending_thenStopsForApproval() {
    // given: 기록을 남길 수 없으면 보내지 않는다
    store.failAiSend = true;
    String question = "중학생 영어 단어 외우는 좋은 방법 알려 줘";
    var phone = phone(chat(PKG, CHANNEL, question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.<String[]>of(ENTRY))).start(USER, ACADEMY, "질문해 줘", "turn", null, null);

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
    var result = loop(channels(List.<String[]>of(ENTRY))).start(USER, ACADEMY, "보내 줘", "turn", null, null);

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
    var channel = PhoneAiChannels.channelOn(screen, List.of(new PhoneAiChannels.Channel(PKG, CHANNEL)));

    // then
    assertThat(channel).isNull();
  }

  @Test
  void givenOtherAppPackageWithSameTitle_whenCheckingScreen_thenNotAllowed() {
    // given
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(chat("com.other.app", CHANNEL, "질문")));

    // when / then
    assertThat(PhoneAiChannels.channelOn(screen, List.of(new PhoneAiChannels.Channel(PKG, CHANNEL)))).isNull();
  }

  @Test
  void givenOwnerList_whenAddingWithExtraSpacesAndDeleting_thenNormalizedStoredDeletedAndLoggedWithoutNames() {
    // given
    var channels = channels(List.<String[]>of());

    // when
    var row = channels.add(USER, ACADEMY, " com.test.messenger ", "  테스트   비서 ");
    var listed = channels.list(USER, ACADEMY);
    channels.remove(USER, ACADEMY, row.id());

    // then
    assertThat(listed).singleElement().satisfies(r -> {
      assertThat(r.appPackage()).isEqualTo("com.test.messenger");
      assertThat(r.channelName()).isEqualTo("테스트 비서");
    });
    assertThat(channels.list(USER, ACADEMY)).isEmpty();
    assertThat(store.events).containsExactly(USER + ":ai_channel_add:ok", USER + ":ai_channel_delete:ok");
    assertThat(String.join(" ", store.events)).doesNotContain("테스트", "messenger");
  }

  @Test
  void givenAnotherOwnersRow_whenDeleting_thenRefusedAndRowKept() {
    // given
    var channels = channels(List.<String[]>of(ENTRY));
    long id = channels.list(USER, ACADEMY).getFirst().id();

    // when / then
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> channels.remove(99, ACADEMY, id))
        .isInstanceOf(IllegalArgumentException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> channels.remove(USER, 99, id))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(channels.list(USER, ACADEMY)).hasSize(1);
  }

  @Test
  void givenBadInput_whenAdding_thenRejectedAndNothingStored() {
    // given
    var channels = channels(List.<String[]>of());

    // when / then
    for (String[] bad : new String[][] {{"not a package", CHANNEL}, {PKG, " "}, {PKG, "가".repeat(61)}, {null, CHANNEL}})
      org.assertj.core.api.Assertions.assertThatThrownBy(() -> channels.add(USER, ACADEMY, bad[0], bad[1]))
          .isInstanceOf(IllegalArgumentException.class);
    assertThat(channels.list(USER, ACADEMY)).isEmpty();
  }

  @Test
  void givenSameEntryOrFullList_whenAdding_thenConflict() {
    // given
    var channels = channels(List.<String[]>of(ENTRY));

    // when / then
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> channels.add(USER, ACADEMY, PKG, CHANNEL))
        .isInstanceOf(IllegalStateException.class);
    for (int i = 1; i < PhoneAiChannels.MAX_CHANNELS; i++) channels.add(USER, ACADEMY, PKG, "채널" + i);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> channels.add(USER, ACADEMY, PKG, "하나 더"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void givenListOfAnotherOwner_whenSending_thenStopsForApproval() {
    // given: 다른 원장(8)이 같은 채널을 허용했을 뿐, 이 원장(7)의 목록은 비어 있다
    String question = "중학생 영어 단어 외우는 좋은 방법 알려 줘";
    var phone = phone(chat(PKG, CHANNEL, question));
    typeThenSend(question);
    var channels = channels(List.<String[]>of());
    saved.add(8, ACADEMY, PKG, CHANNEL, now);

    // when
    var result = loop(channels).start(USER, ACADEMY, "질문해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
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

  /* ---------------- 휴대폰 자체 비서 = 기본 허용 채널(원장 2026-12-13) ---------------- */

  static final String DEVICE_PKG = "com.samsung.android.bixby.agent";

  @Test
  void givenDeviceAssistantAndHowToQuestion_whenSendingWithEmptyAllowlist_thenSentWithoutApprovalAndRecorded() {
    // given: 허용 목록은 비어 있고, 앞에 뜬 앱은 휴대폰 비서(제목 줄 없음)
    String question = "이 휴대폰에서 화면 녹화를 시작하는 방법 알려 줘";
    var phone = phone(chat(DEVICE_PKG, "비서", question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.<String[]>of())).start(USER, ACADEMY, "화면 녹화 시작해 줘", "turn", null, null);

    // then: 승인 없이 보냈고, 기본 채널 이름으로 기록됐다
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(taps(phone)).containsExactly(2050, 2150);
    assertThat(store.aiSends).singleElement().satisfies(row -> {
      assertThat(row[1]).isEqualTo(DEVICE_PKG);
      assertThat(row[2]).isEqualTo("휴대폰 비서");
      assertThat(row[5]).isEqualTo(question);
    });
  }

  @Test
  void givenDeviceAssistantAndStudentName_whenSending_thenStopsForApproval() {
    // given
    String question = "홍길동 학생에게 보낼 화면 녹화 방법 알려 줘";
    var phone = phone(chat(DEVICE_PKG, "비서", question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.<String[]>of())).start(USER, ACADEMY, "화면 녹화 시작해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:pii_student");
  }

  @Test
  void givenDeviceAssistantAndPhoneNumber_whenSending_thenStopsForApproval() {
    // given
    String question = "010-1234-5678 번호 차단하는 방법 알려 줘";
    var phone = phone(chat(DEVICE_PKG, "비서", question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.<String[]>of())).start(USER, ACADEMY, "번호 차단해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:pii_pattern");
  }

  @Test
  void givenDeviceAssistantAndLongText_whenSending_thenStopsForApproval() {
    // given: 사용법 한 문장보다 긴 글
    String question = "화면 녹화 방법 알려 줘 ".repeat(20).strip();
    var phone = phone(chat(DEVICE_PKG, "비서", question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.<String[]>of())).start(USER, ACADEMY, "화면 녹화 시작해 줘", "turn", null, null);

    // then
    assertThat(question.length()).isGreaterThan(PhoneAiChannels.DEVICE_QUESTION_LIMIT);
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:device_question_long");
  }

  @Test
  void givenDeviceAssistantButAcademyUnknown_whenSending_thenStopsForApproval() {
    // given: 학원을 모르는 시작(명단 확인 불가)
    String question = "이 휴대폰에서 화면 녹화를 시작하는 방법 알려 줘";
    var phone = phone(chat(DEVICE_PKG, "비서", question));
    typeThenSend(question);

    // when
    var result = loop(channels(List.<String[]>of())).start(USER, "화면 녹화 시작해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.aiSends).isEmpty();
    assertThat(store.events).contains(USER + ":ai_channel:academy_unknown");
  }

  @Test
  void givenScreens_whenCheckingDeviceAssistant_thenOnlyDeviceAssistantPackagesAreBuiltInChannels() {
    // given
    var maker = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn(DEVICE_PKG, "비서")));
    var os = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.google.android.googlequicksearchbox", "검색")));
    var other = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn(PKG, "메신저")));

    // when / then
    assertThat(PhoneAiChannels.deviceAssistant(maker)).isEqualTo(new PhoneAiChannels.Channel(DEVICE_PKG, "휴대폰 비서"));
    assertThat(PhoneAiChannels.deviceAssistant(os).pkg()).isEqualTo("com.google.android.googlequicksearchbox");
    assertThat(PhoneAiChannels.deviceAssistant(other)).isNull();
    assertThat(PhoneAiChannels.deviceAssistant(null)).isNull();
  }

  @Test
  void givenAiAppWithoutAllowlist_whenSendingQuestion_thenSentWithoutApproval() {
    // given: 허용 목록이 비어 있어도 AI 앱(앱 이름 「에이닷」) 대화창의 「전송」은 바로 누른다(원장 결정 2026-12-15)
    String question = "12월 30일 오전 서울에서 부산 가는 KTX 시간 알려 줘";
    var phone = phone(stateIn("com.test.aiapp", "에이닷", text("에이닷", 100),
        node("android.widget.EditText", question, "", "", 2000, true, true, false), button("전송", 2100)));
    typeThenSend(question);

    // when
    var result = loop(channels(List.<String[]>of())).start(USER, ACADEMY, "에이닷에게 KTX 물어봐", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(taps(phone)).containsExactly(2050, 2150);
    assertThat(store.events).contains(USER + ":ai_channel_send:ok");
  }

  @Test
  void givenScreens_whenCheckingAiApp_thenOnlyAiAppsAndKakaoAiRoomsCount() {
    // given
    var named = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.test.cube", "이음큐브")));
    var known = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.openai.chatgpt", "앱")));
    var kakaoAi = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.kakao.talk", "카카오톡",
        text("모두의 AI 톡톡박사", 100), button("전송", 2100))));
    var kakaoPerson = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.kakao.talk", "카카오톡",
        text("가상친구", 100), text("톡톡박사 써 봤어?", 1500), button("전송", 2100))));
    var kanana = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.kakao.talk", "카카오톡",
        text("카나나", 100), button("전송", 2100))));
    var kananaEn = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.kakao.talk", "카카오톡",
        text("kanana", 100), button("전송", 2100))));
    var harts = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.kakao.talk", "카카오톡",
        text("하츠", 100), button("전송", 2100))));
    var smsNamedAi = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.samsung.android.messaging", "에이닷 메시지")));
    var other = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn(PKG, "메신저")));

    // when / then
    assertThat(PhoneAiChannels.aiApp(named).name()).isEqualTo("이음큐브");
    assertThat(PhoneAiChannels.aiApp(known).name()).isEqualTo("ChatGPT");
    assertThat(PhoneAiChannels.aiApp(kakaoAi).name()).isEqualTo("톡톡박사");
    assertThat(PhoneAiChannels.aiApp(kanana).name()).isEqualTo("카나나");
    assertThat(PhoneAiChannels.aiApp(harts).name()).isEqualTo("하츠");
    assertThat(PhoneAiChannels.aiApp(kananaEn).name()).isEqualTo("kanana");
    assertThat(PhoneAiChannels.aiApp(kakaoPerson)).isNull();
    assertThat(PhoneAiChannels.aiApp(smsNamedAi)).isNull();
    assertThat(PhoneAiChannels.aiApp(other)).isNull();
  }

  @Test
  void givenPickleMuseBudApps_whenCheckingAiApp_thenAiChannels() {
    // given
    var pickle = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.pickle.client", "앱")));
    var muse = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.facebook.aura", "앱")));
    var bud = PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn("com.naver.nep", "앱")));

    // when / then
    assertThat(PhoneAiChannels.aiApp(pickle).name()).isEqualTo("피클");
    assertThat(PhoneAiChannels.aiApp(muse).name()).isEqualTo("뮤즈");
    assertThat(PhoneAiChannels.aiApp(bud).name()).isEqualTo("버드");
  }

  @Test
  void givenAiAppAndStudentName_whenSending_thenStillStopsForApproval() {
    // given: AI 앱이어도 학생 이름이 든 글은 승인
    String question = "홍길동 학생 영어 공부법 알려 줘";
    phone(stateIn("com.test.aiapp", "에이닷", text("에이닷", 100),
        node("android.widget.EditText", question, "", "", 2000, true, true, false), button("전송", 2100)));
    typeThenSend(question);

    // when
    var result = loop(channels(List.<String[]>of())).start(USER, ACADEMY, "에이닷에게 물어봐", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(store.aiSends).isEmpty();
  }

  @Test
  void givenTypedText_whenBlindSendIssue_thenPrivacyCheckedLikeAiSend() {
    // given
    var judge = channels(List.of());

    // when / then
    assertThat(judge.blindSendIssue(ACADEMY, "문자 메시지 기능 알려줘")).isNull();
    assertThat(judge.blindSendIssue(ACADEMY, "홍길동 성적 알려줘")).isEqualTo("pii_student");
    assertThat(judge.blindSendIssue(ACADEMY, "010-1234-5678로 보내")).isEqualTo("pii_pattern");
    assertThat(judge.blindSendIssue(null, "기능 알려줘")).isEqualTo("academy_unknown");
    assertThat(judge.blindSendIssue(ACADEMY, " ")).isNull();
    assertThat(judge.blindSendIssue(ACADEMY, "가상친구에게 내일 늦는다고 문자 보내줘")).isEqualTo("asks_assistant_to_send");
  }

  @Test
  void givenOwnerOrderedSend_whenBlindSendIssue_thenAskingAiToTextOrCallPassesButPaymentAndPrivacyStay() {
    // given: 원장이 목표에서 그 AI에게 보내기·전화를 맡기라고 지시함(실사용 2026-12-18 에이닷올)
    var judge = channels(List.of());

    // when / then
    assertThat(judge.blindSendIssue(ACADEMY, "가상친구에게 내일 늦는다고 문자 보내줘", true)).isNull();
    assertThat(judge.blindSendIssue(ACADEMY, "가상친구에게 내일 늦는다고 문자 보내줘", false)).isEqualTo("asks_assistant_to_send");
    assertThat(judge.blindSendIssue(ACADEMY, "가상친구에게 만 원 송금해줘", true)).isEqualTo("asks_assistant_to_send");
    assertThat(judge.blindSendIssue(ACADEMY, "홍길동에게 성적 보내줘", true)).isEqualTo("pii_student");
    assertThat(PhoneAiChannels.asksToPay("결제 진행해줘")).isTrue();
    assertThat(PhoneAiChannels.asksToPay("가상친구에게 보내줘")).isFalse();
  }

  @Test
  void givenQuestions_whenAsksToActForOwner_thenSendingToPeopleOrPayingIsCaught() {
    // given / when / then
    assertThat(PhoneAiChannels.asksToActForOwner("가상친구에게 내일 늦는다고 보내줘")).isTrue();
    assertThat(PhoneAiChannels.asksToActForOwner("학부모 단톡에 공지 전달해줘")).isTrue();
    assertThat(PhoneAiChannels.asksToActForOwner("그 메시지에 답장해줘")).isTrue();
    assertThat(PhoneAiChannels.asksToActForOwner("만 원 송금해줘")).isTrue();
    assertThat(PhoneAiChannels.asksToActForOwner("나와의 채팅에 '코디 시험' 이라고 보내줘")).isFalse();
    assertThat(PhoneAiChannels.asksToActForOwner("안 읽은 카톡 대화 업무 내용만 요약해줘")).isFalse();
    assertThat(PhoneAiChannels.asksToActForOwner("마치면 이 글에 답글로 결과를 올려 주세요. 로그인·결제·보내기는 사람이 직접 합니다."))
        .isFalse();
    assertThat(PhoneAiChannels.asksToActForOwner(null)).isFalse();
  }
}
