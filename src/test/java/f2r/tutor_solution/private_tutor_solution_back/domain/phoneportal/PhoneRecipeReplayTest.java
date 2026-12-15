package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.*;
import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneRecipe.Kind;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneRecipe.Step;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.RecipeHint;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** 공용 앱 사용법: 성공한 길을 남기고, 다른 사용자가 두뇌 없이 따라 하고, 화면이 다르면 평소 고리로 넘기고, 안전 검사는 그대로. */
class PhoneRecipeReplayTest {
  static final String PKG = "com.test.aiapp";
  static final String CHANNEL = "테스트비서";
  static final String QUESTION = "방학 특강 시간표 추천해 줘";
  static final long FIRST = 7;
  static final long SECOND = 8;
  static final long ACADEMY = 12;

  final MemoryStore store = new MemoryStore();
  final Instant now = Instant.parse("2026-12-15T00:00:00Z");
  final InstantSource clock = () -> now;
  final PhonePortalConnections connections = new PhonePortalConnections(store, clock, 10, 1);
  final PhonePortalAccess access = new PhonePortalAccess(store, connections, clock, true);
  final PhoneScreenshots screenshots = new PhoneScreenshots(store, clock);
  final Deque<PhoneBrain.Move> moves = new ArrayDeque<>();
  final AtomicInteger thoughts = new AtomicInteger();
  final PhoneBrain brain = (goal, observation, jpeg) -> {
    thoughts.incrementAndGet();
    return moves.isEmpty() ? new PhoneBrain.Move("phone_done", Map.of("result", "답을 읽었어요")) : moves.removeFirst();
  };
  final PhoneAiChannelSendTest.MemoryChannels saved = new PhoneAiChannelSendTest.MemoryChannels();
  final MemoryRecipes recipes = new MemoryRecipes();

  /** 시험용 공용 사용법 저장소(DB 대신, 사용자 칸 없음). */
  static final class MemoryRecipes implements PhoneRecipeStore {
    final List<Object[]> rows = new ArrayList<>();
    final List<String> calls = new ArrayList<>();

    @Override public Optional<Row> find(String appPackage, String featureKey, String deviceFamily) {
      return rows.stream().filter(r -> (appPackage == null || appPackage.equals(r[1])) && featureKey.equals(r[2]))
          .map(r -> new Row((long) r[0], (String) r[1], (String) r[2], null, (String) r[3], (int) r[4], (int) r[5], null))
          .findFirst();
    }

    @Override public long saveSuccess(String appPackage, String featureKey, String deviceFamily, String appVersion,
        String stepsJson, Instant now) {
      calls.add("save");
      for (var r : rows)
        if (r[1].equals(appPackage) && r[2].equals(featureKey)) {
          r[3] = stepsJson;
          r[4] = (int) r[4] + 1;
          return (long) r[0];
        }
      rows.add(new Object[] {(long) rows.size() + 1, appPackage, featureKey, stepsJson, 1, 0});
      return rows.size();
    }

    @Override public void outcome(long id, boolean success, Instant now) {
      calls.add(success ? "success" : "fail");
      for (var r : rows) if ((long) r[0] == id) r[success ? 4 : 5] = (int) r[success ? 4 : 5] + 1;
    }

    void put(int success, int fail, Step... steps) {
      rows.add(new Object[] {(long) rows.size() + 1, PKG, "ask:test", PhoneRecipe.encode(List.of(steps)), success, fail});
    }

    Object[] only() {
      assertThat(rows).hasSize(1);
      return rows.getFirst();
    }
  }

  PhoneTaskLoop loop(boolean allowed) {
    if (allowed) for (long user : List.of(FIRST, SECOND)) saved.add(user, ACADEMY, PKG, CHANNEL, now);
    var channels = new PhoneAiChannels(saved, academy -> List.of("홍길동"), store, clock);
    return new PhoneTaskLoop(brain, connections, access, store, screenshots, clock, 10, 60, 0, 0, channels,
        PhoneHowToStore.NONE, recipes);
  }

  /** 그 사용자의 휴대폰: 앞 화면은 늘 AI 앱 대화방(제목 + 질문이 든 입력칸 2000 + extra 단추 2100). */
  FakePortal phone(long user, String sendLabel) {
    access.issue(user, true);
    String state = stateIn(PKG, "AI 앱", text(CHANNEL, 100),
        node("android.widget.EditText", QUESTION, "", "", 2000, true, true, false), button(sendLabel, 2100));
    var phone = new FakePortal().attach(connections, user).answer("state", params -> state).answer("screenshot", params -> PNG)
        .answer("packages", params -> "[{\"packageName\":\"" + PKG + "\",\"label\":\"AI 앱\",\"versionName\":\"3.1.0\"}]");
    connections.open(user, phone);
    return phone;
  }

  static PhoneBrain.Move move(String tool, Object... args) {
    var map = new LinkedHashMap<String, Object>();
    for (int i = 0; i < args.length; i += 2) map.put((String) args[i], args[i + 1]);
    return new PhoneBrain.Move(tool, map);
  }

  static RecipeHint hint(String pkg) {
    return new RecipeHint(pkg, "ask:test", QUESTION);
  }

  static List<Integer> taps(FakePortal phone) {
    return phone.sent.stream().filter(n -> "tap".equals(n.path("method").asText()))
        .map(n -> n.path("params").path("y").asInt()).toList();
  }

  void askMoves() {
    moves.add(move("phone_open_app", "name", "AI 앱"));
    moves.add(move("phone_type", "node", 2, "text", QUESTION));
    moves.add(move("phone_tap", "node", 3));
    moves.add(move("phone_done", "result", "답을 읽었어요"));
  }

  static final Step[] ASK = {Step.of(Kind.OPEN_APP, PKG), new Step(Kind.TYPE, "", "", "", PhoneRecipe.CHAT_FIELD),
      new Step(Kind.SEND, "", "전송", "", "")};

  @Test
  void givenNoRecipe_whenAskSucceeds_thenSharedRecipeSavedWithoutQuestionOrUser() {
    // given
    var loop = loop(true);
    phone(FIRST, "전송");
    askMoves();

    // when: 앱 패키지를 모르는 표지(처음 연 앱으로 정함)
    var result = loop.start(FIRST, ACADEMY, "테스트비서에게 질문", "turn", null, null, hint(null));

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    var row = recipes.only();
    assertThat(row[1]).isEqualTo(PKG);
    assertThat(row[4]).isEqualTo(1);
    assertThat(PhoneRecipe.decode((String) row[3])).containsExactly(ASK);
    assertThat((String) row[3]).doesNotContain("방학").doesNotContain(CHANNEL).doesNotContain(String.valueOf(FIRST));
  }

  @Test
  void givenRecipe_whenAnotherUserAsks_thenReplayedWithoutBrainUntilAnswerRead() {
    // given
    recipes.put(1, 0, ASK);
    var loop = loop(true);
    var phone = phone(SECOND, "전송");

    // when
    var result = loop.start(SECOND, ACADEMY, "테스트비서에게 질문", "turn", null, null, hint(PKG));

    // then: 두뇌는 답 읽기(phone_done) 한 번만, 입력칸(2050)·전송(2150)은 사용법대로, 보내기 기록과 성공이 하나씩
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(thoughts.get()).isEqualTo(1);
    assertThat(taps(phone)).containsExactly(2050, 2150);
    assertThat(store.aiSends).hasSize(1);
    assertThat(recipes.only()[4]).isEqualTo(2);
    assertThat(recipes.calls).containsExactly("success");
    assertThat(store.events).contains(SECOND + ":recipe:replayed", SECOND + ":ai_channel_send:ok");
  }

  @Test
  void givenRecipeAnchorMissing_whenReplaying_thenFailRecordedAndBrainContinuesAndNewPathSaved() {
    // given: 앱이 바뀌어 사라진 단추를 누르는 사용법
    recipes.put(1, 0, Step.of(Kind.OPEN_APP, PKG), new Step(Kind.TAP, "", "사라진 단추", "", ""));
    var loop = loop(true);
    phone(SECOND, "전송");
    moves.add(move("phone_type", "node", 2, "text", QUESTION));
    moves.add(move("phone_tap", "node", 3));
    moves.add(move("phone_done", "result", "답을 읽었어요"));

    // when
    var result = loop.start(SECOND, ACADEMY, "테스트비서에게 질문", "turn", null, null, hint(PKG));

    // then: 실패 하나 → 평소 고리로 끝냄 → 이번 길(앱 열기는 따라 한 것)을 새 사용법으로
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(thoughts.get()).isEqualTo(3);
    assertThat(recipes.calls).containsExactly("fail", "save");
    var row = recipes.only();
    assertThat(row[5]).isEqualTo(1);
    assertThat(PhoneRecipe.decode((String) row[3])).containsExactly(ASK);
    assertThat(store.events).contains(SECOND + ":recipe:miss_tap_anchor");
  }

  @Test
  void givenRecipeSendButChatNotAllowed_whenReplaying_thenStopsForApprovalWithoutSending() {
    // given: 허용 목록이 비어 있다(평소 고리와 같이 승인 카드)
    recipes.put(1, 0, ASK);
    var loop = loop(false);
    var phone = phone(SECOND, "전송");

    // when
    var result = loop.start(SECOND, ACADEMY, "테스트비서에게 질문", "turn", null, null, hint(PKG));

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(taps(phone)).containsExactly(2050);
    assertThat(store.aiSends).isEmpty();
    assertThat(thoughts.get()).isZero();
    assertThat(recipes.calls).isEmpty();
  }

  @Test
  void givenRecipeTapOnPayButton_whenReplaying_thenNotTappedAndHandedToBrain() {
    // given: 사용법에 누르기로 적힌 단추가 지금은 결제 단추
    recipes.put(1, 0, Step.of(Kind.OPEN_APP, PKG), new Step(Kind.TAP, "", "결제하기", "", ""));
    var loop = loop(true);
    var phone = phone(SECOND, "결제하기");
    moves.add(move("phone_done", "result", "여기서 멈춰요"));

    // when
    var result = loop.start(SECOND, ACADEMY, "테스트비서에게 질문", "turn", null, null, hint(PKG));

    // then
    assertThat(taps(phone)).isEmpty();
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(store.events).contains(SECOND + ":recipe:miss_tap_guarded");
    assertThat(recipes.calls).startsWith("fail");
  }

  @Test
  void givenNoHint_whenRunSucceeds_thenNoRecipeTouched() {
    // given
    var loop = loop(true);
    phone(FIRST, "전송");
    askMoves();

    // when
    var result = loop.start(FIRST, ACADEMY, "테스트비서에게 질문", "turn", null, null);

    // then
    assertThat(result.status()).isEqualTo(Status.DONE);
    assertThat(recipes.rows).isEmpty();
    assertThat(recipes.calls).isEmpty();
  }

  @Test
  void givenRunStoppedForApproval_whenRecording_thenNoRecipeSaved() {
    // given: 허용되지 않은 채널이라 전송에서 승인 대기
    var loop = loop(false);
    phone(FIRST, "전송");
    askMoves();

    // when
    var result = loop.start(FIRST, ACADEMY, "테스트비서에게 질문", "turn", null, null, hint(PKG));

    // then
    assertThat(result.status()).isEqualTo(Status.NEEDS_APPROVAL);
    assertThat(recipes.rows).isEmpty();
  }
}
