package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.*;
import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneRecipe.Kind;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneRecipe.Step;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 공용 앱 사용법의 판단 부품: 길 뽑기(글 새지 않음)·표지 찾기·따라 할지 정하기. */
class PhoneRecipeTest {
  static final String PKG = "com.test.aiapp";
  static final String QUESTION = "방학 특강 시간표 추천해 줘";
  static final List<String> NAMES = List.of("홍길동", "김가상");

  static PhoneScreen screen(String pkg, String... nodes) {
    return PhoneScreen.parse(PortalProtocol.JSON.readTree(stateIn(pkg, "AI 앱", nodes)));
  }

  /** 질문이 든 입력칸(1번, 2000) + 「전송」(2번, 2100). */
  static PhoneScreen chat(String pkg) {
    return screen(pkg, node("android.widget.EditText", QUESTION, "", "", 2000, true, true, false), button("전송", 2100));
  }

  static PhoneRecipeStore.Row row(int success, int fail, String json) {
    return new PhoneRecipeStore.Row(1, PKG, "ask:test", null, json, success, fail, Instant.EPOCH);
  }

  @Test
  void givenSuccessfulAskRun_whenRecording_thenOnlyUiPathKeptAndQuestionAbsent() {
    // given
    var recorder = new PhoneRecipe.Recorder(null, QUESTION, NAMES);
    var chat = chat(PKG);

    // when
    recorder.openApp(PKG, "3.1.0");
    recorder.type(chat, chat.node(1), QUESTION);
    recorder.send(chat, chat.node(2));
    recorder.waitScreen();
    String json = PhoneRecipe.encode(recorder.steps().orElseThrow());

    // then: 앱 열기 → 첫 대화 입력칸(자리 표시) → 「전송」, 끝의 기다림은 빠지고, 질문 글은 어디에도 없다
    assertThat(recorder.steps().orElseThrow()).extracting(Step::kind).containsExactly(Kind.OPEN_APP, Kind.TYPE, Kind.SEND);
    assertThat(recorder.steps().orElseThrow().get(1).arg()).isEqualTo(PhoneRecipe.CHAT_FIELD);
    assertThat(recorder.pkg()).isEqualTo(PKG);
    assertThat(recorder.version()).isEqualTo("3.1.0");
    assertThat(json).doesNotContain("방학").doesNotContain("특강").doesNotContain(QUESTION).contains("전송");
  }

  @Test
  void givenButtonLabelHoldsQuestionPiece_whenAnchoring_thenLabelDroppedAndResourceIdUsed() {
    // given: 이전 질문 줄을 누르는 단추(글에 질문 조각) — resource-id로만 남긴다
    var screen = screen(PKG, node("android.widget.Button", "방학 특강 시간표", "", "com.test.aiapp:id/history", 500, true, false, false));

    // when
    var step = PhoneRecipe.anchor(Kind.TAP, screen, screen.node(1), List.of(QUESTION), NAMES);

    // then
    assertThat(step).isNotNull();
    assertThat(step.label()).isEmpty();
    assertThat(step.resourceId()).isEqualTo("com.test.aiapp:id/history");
  }

  @Test
  void givenPersonalLabelsWithoutId_whenAnchoring_thenNoAnchor() {
    // given: 학생 이름·전화번호 글뿐인 단추(resource-id 없음)
    var screen = screen(PKG, button("홍길동", 500), button("010-1234-5678", 700));

    // when / then: 남길 표지가 없다 → 길을 남기지 않는다
    assertThat(PhoneRecipe.anchor(Kind.TAP, screen, screen.node(1), List.of(QUESTION), NAMES)).isNull();
    assertThat(PhoneRecipe.anchor(Kind.TAP, screen, screen.node(2), List.of(QUESTION), NAMES)).isNull();
  }

  @Test
  void givenUnknownRoster_whenCheckingLabel_thenNotSafe() {
    // given / when / then: 명단을 확인하지 못하면 글을 남기지 않는다
    assertThat(PhoneRecipe.safeText("전송", List.of(), null)).isFalse();
    assertThat(PhoneRecipe.safeText("전송", List.of(), List.of())).isTrue();
    assertThat(PhoneRecipe.safeText("주문번호 12345", List.of(), List.of())).isFalse();
    assertThat(PhoneRecipe.safeText("가".repeat(31), List.of(), List.of())).isFalse();
  }

  @Test
  void givenTwoSameButtons_whenFinding_thenAmbiguousIsNull() {
    // given
    var screen = screen(PKG, button("전송", 500), button("전송", 700));
    var step = new Step(Kind.TAP, "", "전송", "", "");

    // when / then
    assertThat(PhoneRecipe.find(screen, step)).isNull();
    assertThat(PhoneRecipe.anchor(Kind.TAP, screen, screen.node(1), List.of(), List.of())).isNull();
  }

  @Test
  void givenTapOnOtherApp_whenRecording_thenTaintedAndNothingKept() {
    // given
    var recorder = new PhoneRecipe.Recorder(PKG, QUESTION, NAMES);
    var other = chat("com.other.app");

    // when
    recorder.openApp(PKG, null);
    recorder.send(other, other.node(2));

    // then
    assertThat(recorder.tainted()).isEqualTo("other_app");
    assertThat(recorder.steps()).isEmpty();
  }

  @Test
  void givenTypedTextOtherThanQuestion_whenRecording_thenTainted() {
    // given
    var recorder = new PhoneRecipe.Recorder(PKG, QUESTION, NAMES);
    var chat = chat(PKG);

    // when
    recorder.openApp(PKG, null);
    recorder.type(chat, chat.node(1), "다른 글");

    // then
    assertThat(recorder.tainted()).isEqualTo("typed_other");
    assertThat(recorder.steps()).isEmpty();
  }

  @Test
  void givenPathWithoutOpeningApp_whenRecording_thenNotKept() {
    // given: 이미 그 앱 안에서 시작한 작업(어디서 시작할지 모르는 길)
    var recorder = new PhoneRecipe.Recorder(PKG, QUESTION, NAMES);
    var chat = chat(PKG);

    // when
    recorder.send(chat, chat.node(2));

    // then
    assertThat(recorder.tainted()).isNull();
    assertThat(recorder.steps()).isEmpty();
  }

  @Test
  void givenStats_whenDecidingReplay_thenNeedsSuccessAtLeastFailures() {
    // given
    String json = PhoneRecipe.encode(List.of(Step.of(Kind.OPEN_APP, PKG), new Step(Kind.TAP, "", "전송", "", "")));

    // when / then
    assertThat(PhoneRecipe.replayable(row(1, 0, json))).isTrue();
    assertThat(PhoneRecipe.replayable(row(2, 2, json))).isTrue();
    assertThat(PhoneRecipe.replayable(row(1, 2, json))).isFalse();
    assertThat(PhoneRecipe.replayable(row(0, 0, json))).isFalse();
    assertThat(PhoneRecipe.replayable(row(3, 0, "not json"))).isFalse();
    assertThat(PhoneRecipe.replayable(null)).isFalse();
  }

  @Test
  void givenEncodedSteps_whenDecoding_thenSameSteps() {
    // given
    var steps = List.of(Step.of(Kind.OPEN_APP, PKG), new Step(Kind.TYPE, "", "", "", PhoneRecipe.CHAT_FIELD),
        new Step(Kind.SEND, "id/send", "전송", "", ""), Step.of(Kind.SCROLL, "down"));

    // when
    var decoded = PhoneRecipe.decode(PhoneRecipe.encode(steps));

    // then
    assertThat(decoded).isEqualTo(steps);
    assertThat(PhoneRecipe.decode("[{\"k\":\"NOPE\"}]")).isEmpty();
  }
  @Test
  void givenHints_whenCheckingUsable_thenNeedsFeatureKeyAndPayload() {
    // given / when / then
    assertThat(PhoneTaskLoop.usable(new PhoneTaskRunner.RecipeHint(null, "ask:x", QUESTION))).isTrue();
    assertThat(PhoneTaskLoop.usable(new PhoneTaskRunner.RecipeHint(PKG, " ", QUESTION))).isFalse();
    assertThat(PhoneTaskLoop.usable(new PhoneTaskRunner.RecipeHint(PKG, "ask:x", ""))).isFalse();
    assertThat(PhoneTaskLoop.usable(null)).isFalse();
  }

  @Test
  void givenAppsList_whenReadingVersion_thenVersionNameOrNull() {
    // given
    var apps = new java.util.ArrayList<tools.jackson.databind.JsonNode>();
    PortalProtocol.JSON.readTree("[{\"packageName\":\"" + PKG + "\",\"versionName\":\"3.1.0\"},{\"packageName\":\"b\"}]")
        .forEach(apps::add);

    // when / then
    assertThat(PhoneTaskLoop.version(apps, PKG)).isEqualTo("3.1.0");
    assertThat(PhoneTaskLoop.version(apps, "b")).isNull();
    assertThat(PhoneTaskLoop.version(null, PKG)).isNull();
  }

  @Test
  void givenAcademyKinds_whenReadingStudentNames_thenNullWhenUnknown() {
    // given
    var channels = new PhoneAiChannels(null, academy -> {
      if (academy == 99) throw new IllegalStateException("down");
      return NAMES;
    }, null, Instant::now);

    // when / then
    assertThat(channels.studentNames(null)).isNull();
    assertThat(channels.studentNames(0L)).isEmpty();
    assertThat(channels.studentNames(12L)).isEqualTo(NAMES);
    assertThat(channels.studentNames(99L)).isNull();
  }
}
