package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.*;
import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** 휴대폰 비서에게 사용법 묻기(phone_ask_device_assistant): 가짜 빅스비 화면으로 열기·글 입력·보내기·답 읽기·기억을 본다. */
class PhoneDeviceAssistantTest {
  static final long USER = 7;
  static final long ACADEMY = 12;
  static final String BIXBY = "com.samsung.android.bixby.agent";
  static final String CODI = "kr.co.feel2real.codi";
  static final String QUESTION = "이 휴대폰에서 화면 녹화를 시작하는 방법 알려 줘";

  final MemoryStore store = new MemoryStore();
  final Instant now = Instant.parse("2026-12-13T00:00:00Z");
  final InstantSource clock = () -> now;
  final PhonePortalConnections connections = new PhonePortalConnections(store, clock, 10, 1);
  final PhonePortalAccess access = new PhonePortalAccess(store, connections, clock, true);
  final PhoneScreenshots screenshots = new PhoneScreenshots(store, clock);
  final Deque<PhoneBrain.Move> moves = new ArrayDeque<>();
  final List<String> observations = new ArrayList<>();
  final PhoneBrain brain = (goal, observation, jpeg) -> {
    observations.add(observation);
    return moves.isEmpty() ? new PhoneBrain.Move("phone_done", Map.of("result", "끝")) : moves.removeFirst();
  };
  final MemoryHowTos howtos = new MemoryHowTos();

  /** 시험용 사용법 기억(DB 대신). */
  static final class MemoryHowTos implements PhoneHowToStore {
    final List<Object[]> rows = new ArrayList<>(); // id, user, device, feature, row
    final List<String> outcomes = new ArrayList<>();
    long next = 1;

    @Override public Optional<Row> find(long userId, String deviceKey, String featureKey) {
      return rows.stream().filter(r -> (long) r[1] == userId && r[2].equals(deviceKey) && r[3].equals(featureKey))
          .map(r -> (Row) r[4]).findFirst();
    }

    @Override public long save(long userId, String deviceKey, String featureKey, String question, List<String> steps,
        String answer, String source, Instant now) {
      rows.removeIf(r -> (long) r[1] == userId && r[2].equals(deviceKey) && r[3].equals(featureKey));
      long id = next++;
      rows.add(new Object[] {id, userId, deviceKey, featureKey, new Row(id, question, steps, answer, source, null, 0, 0, now)});
      return id;
    }

    @Override public void outcome(long userId, long id, boolean success, Instant now) {
      outcomes.add(userId + ":" + id + ":" + success);
    }

    void put(String feature, Boolean lastSuccess) {
      long id = next++;
      rows.add(new Object[] {id, USER, "family:samsung", PhoneHowTo.featureKey(feature, null),
          new Row(id, QUESTION, List.of("빠른 설정창 열기", "화면 녹화 누르기"), "1. 빠른 설정창 열기\n2. 화면 녹화 누르기", "bixby",
              lastSuccess, 1, 0, Instant.parse("2026-12-12T00:00:00Z"))});
    }
  }

  PhoneAiChannels channels() {
    PhoneAiChannelStore empty = new PhoneAiChannelStore() {
      @Override public List<Row> list(long userId, long academyId) { return List.of(); }
      @Override public long add(long userId, long academyId, String appPackage, String channelName, Instant now) { return 0; }
      @Override public boolean delete(long userId, long academyId, long id) { return false; }
    };
    return new PhoneAiChannels(empty, academy -> List.of("홍길동"), store, clock);
  }

  PhoneTaskLoop loop() {
    return new PhoneTaskLoop(brain, connections, access, store, screenshots, clock, 10, 60, 0, 0, channels(), howtos);
  }

  /** 가짜 빅스비: 코디 화면 → (앱 열기) 말하기 화면 → (키보드) 입력칸 → (글 넣기) 보내기 → (보내기) 질문 말풍선과 답. */
  static final class Bixby {
    String stage = "codi";
    String typed = "";
    boolean voiceOnly;
    final List<String> launched = new ArrayList<>();

    String state() {
      return switch (stage) {
        case "codi" -> stateIn(CODI, "코디", text("코디 대화", 300));
        case "voice" -> voiceOnly ? stateIn(BIXBY, "Bixby", text("듣고 있어요", 300))
            : stateIn(BIXBY, "Bixby", text("듣고 있어요", 300), node("android.widget.ImageButton", "", "", BIXBY + ":id/keyboard_button",
                2000, true, false, false));
        case "input" -> stateIn(BIXBY, "Bixby", node("android.widget.EditText", typed, "무엇이든 물어보세요", "", 2000, true, true, false),
            button("전송", 2100));
        case "answer" -> stateIn(BIXBY, "Bixby", text(QUESTION, 500), text("화면 녹화는 이렇게 시작해요.", 600),
            text("1. 화면 위에서 두 번 내려 빠른 설정창을 열어요.", 700), text("2. 화면 녹화를 눌러요.", 800),
            text("3. 소리 설정을 고르고 녹화 시작을 눌러요.", 900),
            node("android.widget.EditText", "", "무엇이든 물어보세요", "", 2000, true, true, false));
        case "quick" -> stateIn("com.android.systemui", "시스템 UI", button("화면 녹화", 400));
        default -> PhonePortalFakes.state("홈");
      };
    }

    FakePortal attach(PhonePortalConnections connections) {
      var phone = new FakePortal().attach(connections, USER);
      phone.answer("state", p -> state()).answer("screenshot", p -> PNG)
          .answer("packages", p -> "[{\"packageName\":\"" + BIXBY + "\",\"label\":\"Bixby\"},{\"packageName\":\"" + CODI + "\",\"label\":\"코디\"}]")
          .answer("app", p -> {
            String pkg = p.path("package").asText();
            launched.add(pkg);
            stage = BIXBY.equals(pkg) ? "voice" : CODI.equals(pkg) ? "codi" : stage;
            return "\"ok\"";
          })
          .answer("tap", p -> {
            int y = p.path("y").asInt();
            if ("voice".equals(stage) && y == 2050) stage = "input";
            else if ("input".equals(stage) && y == 2150) stage = "answer";
            return "\"ok\"";
          })
          .answer("keyboard/input", p -> {
            typed = new String(java.util.Base64.getDecoder().decode(p.path("base64_text").asText()),
                java.nio.charset.StandardCharsets.UTF_8);
            return "\"ok\"";
          })
          .answer("global", p -> {
            if (p.path("action").asInt() == PortalProtocol.GLOBAL_QUICK_SETTINGS) stage = "quick";
            return "\"ok\"";
          });
      return phone;
    }
  }

  FakePortal connect(Bixby bixby) {
    access.issue(USER, true);
    var phone = bixby.attach(connections);
    connections.open(USER, phone);
    return phone;
  }

  @Test
  void givenNothingLearned_whenAskingDeviceAssistant_thenOpensBixbySwitchesToKeyboardTypesOnceSendsReadsStepsRemembersAndReturns() {
    // given
    var bixby = new Bixby();
    var phone = connect(bixby);

    // when
    var howTo = loop().askDeviceAssistant(USER, ACADEMY, QUESTION, "화면 녹화 시작", false, true);

    // then: 답과 단계, 출처, 단계별 시간
    assertThat(howTo.status()).isEqualTo(Status.DONE);
    assertThat(howTo.fromMemory()).isFalse();
    assertThat(howTo.source()).isEqualTo("bixby");
    assertThat(howTo.answer()).contains("빠른 설정창", "녹화 시작").doesNotContain(QUESTION);
    assertThat(howTo.steps()).containsExactly("화면 위에서 두 번 내려 빠른 설정창을 열어요.", "화면 녹화를 눌러요.",
        "소리 설정을 고르고 녹화 시작을 눌러요.");
    assertThat(howTo.timingsMs()).containsKeys("open", "ask", "answer", "read", "total");
    // 질문은 한 번에 넣고(글자마다 아님), 묻기 전 화면(코디)으로 돌아왔다
    assertThat(phone.methods().stream().filter("keyboard/input"::equals)).hasSize(1);
    assertThat(bixby.typed).isEqualTo(QUESTION);
    assertThat(bixby.launched).containsExactly(BIXBY, CODI);
    // 보내기 전 기록, 기억 한 줄, 시간 기록
    assertThat(store.aiSends).singleElement().satisfies(row -> assertThat(row[5]).isEqualTo(QUESTION));
    assertThat(howtos.find(USER, "family:samsung", "화면녹화시작")).get()
        .satisfies(row -> assertThat(row.steps()).hasSize(3));
    assertThat(store.events).anyMatch(e -> e.startsWith(USER + ":howto_open:ok_"))
        .anyMatch(e -> e.startsWith(USER + ":howto_answer:ok_")).anyMatch(e -> e.startsWith(USER + ":howto_task_end:done_"));
  }

  @Test
  void givenLearnedBefore_whenAskingAgain_thenAnswersFromMemoryWithoutMovingThePhone() {
    // given
    var bixby = new Bixby();
    var phone = connect(bixby);
    howtos.put("화면 녹화 시작", true);

    // when
    var howTo = loop().askDeviceAssistant(USER, ACADEMY, QUESTION, "화면 녹화 시작", false, true);

    // then
    assertThat(howTo.status()).isEqualTo(Status.DONE);
    assertThat(howTo.fromMemory()).isTrue();
    assertThat(howTo.lastWorked()).isTrue();
    assertThat(howTo.summary()).contains("기억에서", "빅스비");
    assertThat(howTo.steps()).containsExactly("빠른 설정창 열기", "화면 녹화 누르기");
    assertThat(howTo.timingsMs()).containsKey("memory").doesNotContainKey("open");
    assertThat(phone.methods()).doesNotContain("app", "keyboard/input", "tap");
    assertThat(store.aiSends).isEmpty();
  }

  @Test
  void givenLearnedButLastAttemptFailed_whenAsking_thenAsksTheAssistantAgain() {
    // given
    var bixby = new Bixby();
    var phone = connect(bixby);
    howtos.put("화면 녹화 시작", false);

    // when
    var howTo = loop().askDeviceAssistant(USER, ACADEMY, QUESTION, "화면 녹화 시작", false, true);

    // then
    assertThat(howTo.fromMemory()).isFalse();
    assertThat(phone.methods()).contains("keyboard/input");
  }

  @Test
  void givenQuestionWithPhoneNumber_whenAsking_thenNothingIsOpenedOrSent() {
    // given
    var bixby = new Bixby();
    var phone = connect(bixby);

    // when
    var howTo = loop().askDeviceAssistant(USER, ACADEMY, "010-1234-5678 차단하는 방법 알려 줘", "번호 차단", false, true);

    // then
    assertThat(howTo.status()).isEqualTo(Status.FAILED);
    assertThat(howTo.summary()).contains("개인 정보");
    assertThat(phone.methods()).doesNotContain("app", "keyboard/input");
    assertThat(store.aiSends).isEmpty();
  }

  @Test
  void givenStudentNameInQuestion_whenAsking_thenOpenedButNotSent() {
    // given
    var bixby = new Bixby();
    connect(bixby);

    // when
    var howTo = loop().askDeviceAssistant(USER, ACADEMY, "홍길동 학생 사진 숨기는 방법 알려 줘", "사진 숨기기", false, true);

    // then: 보내기 직전 서버 검사(학생 이름)에서 멈춤, 기록·보내기 없음
    assertThat(howTo.status()).isEqualTo(Status.FAILED);
    assertThat(howTo.summary()).contains("개인 정보");
    assertThat(bixby.stage).isEqualTo("codi"); // 보내지 않고 코디로 돌아옴
    assertThat(store.aiSends).isEmpty();
  }

  @Test
  void givenVoiceOnlyAssistantScreen_whenAsking_thenFailsWithReasonAndReturns() {
    // given
    var bixby = new Bixby();
    bixby.voiceOnly = true;
    connect(bixby);

    // when
    var howTo = loop().askDeviceAssistant(USER, ACADEMY, QUESTION, "화면 녹화 시작", false, true);

    // then
    assertThat(howTo.status()).isEqualTo(Status.FAILED);
    assertThat(howTo.summary()).contains("말하기 화면만");
    assertThat(bixby.launched).containsExactly(BIXBY, CODI);
  }

  @Test
  void givenPhoneTask_whenPlannerAsksAssistantThenOpensQuickSettings_thenNoReturnToCodiAndLearnedHowToIsMarkedSuccess() {
    // given: 두뇌가 사용법을 묻고, 답의 단계대로 같은 작업에서 바로 빠른 설정창을 연다
    var bixby = new Bixby();
    connect(bixby);
    moves.add(new PhoneBrain.Move("phone_ask_device_assistant",
        Map.of("question", QUESTION, "feature", "화면 녹화 시작", "refresh", false)));
    moves.add(new PhoneBrain.Move("phone_open_panel", Map.of("which", "quick_settings")));
    moves.add(new PhoneBrain.Move("phone_done", Map.of("result", "화면 녹화 타일을 찾았어요", "stay", true)));

    // when
    var result = loop().start(USER, ACADEMY, "화면 녹화 시작해 줘", "turn", null, null);

    // then: 비서 답의 단계가 다음 걸음 관찰 자료에 들어갔고, 코디로 돌아가지 않고 바로 빠른 설정창으로 갔다
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(observations.get(1)).contains("휴대폰 비서의 사용법 답", "빅스비", "1) 화면 위에서 두 번 내려 빠른 설정창을 열어요.");
    assertThat(bixby.launched).containsExactly(BIXBY);
    assertThat(bixby.stage).isEqualTo("quick");
    assertThat(howtos.outcomes).containsExactly(USER + ":1:true");
    assertThat(store.events).anyMatch(e -> e.startsWith(USER + ":task_end:done_"));
  }

  @Test
  void givenRememberedHowToUsedAndTaskFailed_whenTaskEnds_thenMemoryIsMarkedFailure() {
    // given: 기억에서 꺼낸 뒤 두뇌가 알 수 없는 동작을 골라 작업이 실패한다
    var bixby = new Bixby();
    connect(bixby);
    howtos.put("화면 녹화 시작", true);
    moves.add(new PhoneBrain.Move("phone_ask_device_assistant",
        Map.of("question", QUESTION, "feature", "화면 녹화 시작", "refresh", false)));
    moves.add(new PhoneBrain.Move("phone_fly", Map.of()));

    // when
    var result = loop().start(USER, ACADEMY, "화면 녹화 시작해 줘", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.FAILED);
    assertThat(observations.get(1)).contains("기억에서");
    assertThat(howtos.outcomes).containsExactly(USER + ":1:false");
  }
}
