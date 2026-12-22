package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.DirectStep;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.ScreenRead;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Status;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.TapTarget;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class CodiPhoneBatchTest {
  private final List<String> sent = new ArrayList<>();
  private final ArrayDeque<DirectStep> replies = new ArrayDeque<>();
  private DirectStep showing;
  private final CodiPhoneBatch batch = new CodiPhoneBatch(phone(), Clock.systemUTC(), () -> { });

  private PhoneTaskRunner phone() {
    var phone = mock(PhoneTaskRunner.class);
    when(phone.directStep(anyLong(), any(), any(), any(), any(), any(), anyBoolean())).thenAnswer(call -> {
      String action = call.getArgument(4);
      if (!"screen".equals(action)) sent.add(action + ":" + call.getArgument(3) + ":" + call.getArgument(5));
      if (!replies.isEmpty()) showing = replies.poll();
      return "screen".equals(action) ? as(showing, "READY") : showing;
    });
    return phone;
  }

  private static DirectStep as(DirectStep step, String outcome) {
    return new DirectStep(step.screen(), outcome, step.screenId() == null ? "again" : step.screenId(), step.targets());
  }

  private static DirectStep screen(String outcome, String app, String title, List<String> lines, TapTarget... targets) {
    return new DirectStep(new ScreenRead(Status.DONE, "", false, app, app, title, lines, null), outcome, "id", List.of(targets));
  }

  private static TapTarget typed(String text) {
    return new TapTarget(2, text, true, true, false);
  }

  private static List<CodiPhoneBatch.Step> steps(String json) {
    return CodiPhoneBatch.parse(new ObjectMapper().readTree("{\"steps\":" + json + "}"));
  }

  @Test
  void givenKnownPath_whenRunning_thenEachStepFindsItsButtonByNameAndTextIsConfirmed() {
    // given: 홈 → 지도(열리는 중 한 번) → 검색칸 → 글
    var field = new TapTarget(2, "장소 검색", true, true, false);
    replies.add(screen("READY", "home", "홈", List.of()));
    replies.add(screen("ACTED", "map", "", List.of()));
    replies.add(screen("READY", "map", "지도", List.of("장소 검색"), new TapTarget(9, "장소 검색", false)));
    replies.add(screen("TAPPED", "map", "검색", List.of("[입력칸] (장소 검색)"), field));
    replies.add(screen("ACTED", "map", "서울숲역 서울숲 맛집", List.of("[입력칸] 서울숲"), typed("서울숲")));

    // when
    var ran = batch.run(7, "muse", steps("""
        [{"action":"open_app","value":"네이버지도"},{"action":"tap","label":"장소  검색"},{"action":"type","value":"서울숲"}]"""));

    // then
    assertThat(ran.stopped()).isNull();
    assertThat(sent).containsExactly("open_app:null:네이버지도", "tap:9:", "type:null:서울숲");
    assertThat(ran.steps()).extracting(step -> step.get("outcome")).containsExactly("DONE", "DONE", "DONE");
  }

  @Test
  void givenButtonDidNothing_whenMoreStepsRemain_thenStopsInsteadOfClaimingDone() {
    // given: 계산기에 앞 계산이 남아 있고 C가 듣지 않는다
    var c = new TapTarget(1, "C", false);
    var three = new TapTarget(2, "3", false);
    showing = screen("TAPPED", "calc", "계산기", List.of("12+34"), c, three);
    replies.add(showing);
    replies.add(screen("TAPPED", "calc", "계산기", List.of("12+34"), new TapTarget(5, "C", false), new TapTarget(6, "3", false))); // 번호만 바뀜
    // when
    var ran = batch.run(7, "gemini", steps("[{\"action\":\"tap\",\"label\":\"C\"},{\"action\":\"tap\",\"label\":\"3\"}]"));
    // then
    assertThat(ran.stopped()).isEqualTo("NO_CHANGE");
    assertThat(sent).containsExactly("tap:1:");
  }

  @Test
  void givenMissingAmbiguousOrSendButton_whenRunning_thenStopsWithoutTapping() {
    // given / when / then
    var send = new TapTarget(3, "전송", false, false, true);
    var cases = java.util.Map.of("LABEL_NOT_FOUND", new TapTarget[] {new TapTarget(1, "홈", false)},
        "LABEL_NOT_UNIQUE", new TapTarget[] {new TapTarget(1, "전송", false), new TapTarget(2, "전송", false)},
        "SEND_SEPARATELY", new TapTarget[] {send});
    for (var entry : cases.entrySet()) {
      showing = screen("READY", "chat", "방", List.of(), entry.getValue());
      var ran = batch.run(7, "muse", steps("[{\"action\":\"tap\",\"label\":\"전송\"},{\"action\":\"home\"}]"));
      assertThat(ran.stopped()).isEqualTo(entry.getKey());
      assertThat(ran.steps()).hasSize(1);
    }
    assertThat(sent).isEmpty();
  }

  @Test
  void givenKeyboardStillRising_whenTyping_thenTriesAgainOnlyInTheSameRoom() {
    // given
    replies.add(screen("READY", "chat", "김 선생님", List.of()));
    replies.add(screen("keyboard_not_open", "chat", "김 선생님", List.of()));
    replies.add(screen("ACTED", "chat", "김 선생님", List.of("[입력칸] 안녕"), typed("안녕")));
    // when
    var typed = batch.run(7, "muse", steps("[{\"action\":\"type\",\"value\":\"안녕\"}]"));
    int first = sent.size();
    replies.add(screen("READY", "chat", "김 선생님", List.of()));
    replies.add(screen("STALE", "chat", "박 선생님", List.of()));
    var moved = batch.run(7, "muse", steps("[{\"action\":\"type\",\"value\":\"안녕\"}]"));
    // then
    assertThat(typed.stopped()).isNull();
    assertThat(first).isEqualTo(2);
    assertThat(moved.stopped()).isEqualTo("STALE");
    assertThat(sent).hasSize(3);
  }

  @Test
  void givenTwoFields_whenTyping_thenUsesOnlyTheOneWithTheCursor() {
    // given: 카카오톡 검색처럼 입력칸이 둘이고, 커서는 조금 늦게 뜬다
    var idle = new TapTarget(27, "입력칸", true, false, false);
    replies.add(screen("READY", "chat", "검색", List.of(), new TapTarget(3, "입력칸", true, false, false), idle));
    replies.add(screen("node_required", "chat", "검색", List.of(), new TapTarget(3, "입력칸", true, true, false), idle));
    replies.add(screen("ACTED", "chat", "검색", List.of("[입력칸] 톡톡박사"), typed("톡톡박사"), idle));
    // when
    var ran = batch.run(7, "muse", steps("[{\"action\":\"type\",\"value\":\"톡톡박사\"}]"));
    // then
    assertThat(ran.stopped()).isNull();
    assertThat(sent).containsExactly("type:null:톡톡박사", "type:3:톡톡박사");
  }

  @Test
  void givenNoteFromOneApp_whenTypingInAnother_thenExactTextAndOnlyForThatConnection() {
    // given
    replies.add(screen("READY", "memo", "메모", List.of("[버튼] 품명 A4 복사용지 80g", "품명 A4 복사용지 80g", "수량 3")));
    replies.add(screen("ACTED", "shop", "쇼핑", List.of("[입력칸] (검색)")));
    replies.add(screen("ACTED", "shop", "쇼핑", List.of(), typed("품명 A4 복사용지 80g")));
    // when
    var ran = batch.run(7, "muse", steps("""
        [{"action":"note","label":"품명","value":"물건"},{"action":"open_app","value":"쇼핑"},{"action":"type","value":"{{물건}}"}]"""));
    var other = batch.run(7, "pickle", steps("[{\"action\":\"type\",\"value\":\"{{물건}}\"}]"));
    // then
    assertThat(ran.stopped()).isNull();
    assertThat(sent).containsExactly("open_app:null:쇼핑", "type:null:품명 A4 복사용지 80g");
    assertThat(other.stopped()).isEqualTo("NOTE_MISSING");
  }

  @Test
  void givenTypedTextNeverAppears_whenRunning_thenStopsInsteadOfClaimingDone() {
    // given
    showing = screen("ACTED", "chat", "방", List.of("시험", "[입력칸] (본문)"), typed("본문"), new TapTarget(8, "시험", true)); // 「시험」은 이미 있던 말
    // when
    var ran = batch.run(7, "muse", steps("[{\"action\":\"type\",\"value\":\"시험\"},{\"action\":\"home\"}]"));
    // then
    assertThat(ran.stopped()).isEqualTo("TEXT_NOT_SHOWN");
    assertThat(sent).containsExactly("type:2:시험");
  }

  @Test
  void givenOnlySimilarNameOrUserMovedAway_whenTapping_thenStopsWithoutTapping() {
    // given: 「김민수」 방은 없고 「김민수 학부모」 방만 있다
    showing = screen("READY", "chat", "대화 목록", List.of(), new TapTarget(1, "김민수 학부모", false));
    var similar = batch.run(7, "muse", steps("[{\"action\":\"tap\",\"label\":\"김민수\"}]"));
    // 단추를 기다리는 사이 다른 방으로 바뀐다
    replies.add(screen("READY", "chat", "김 선생님", List.of()));
    replies.add(screen("READY", "chat", "박 선생님", List.of(), new TapTarget(2, "사진", false)));
    var moved = batch.run(7, "muse", steps("[{\"action\":\"tap\",\"label\":\"사진\"}]"));
    // 누르는 순간 다른 방이 되어 STALE이면 다시 누르지 않는다
    replies.add(screen("READY", "chat", "김 선생님", List.of(), new TapTarget(2, "사진", false)));
    replies.add(screen("STALE", "chat", "박 선생님", List.of(), new TapTarget(2, "사진", false)));
    var stale = batch.run(7, "muse", steps("[{\"action\":\"tap\",\"label\":\"사진\"}]"));
    // then
    assertThat(similar.stopped()).isEqualTo("LABEL_NOT_FOUND");
    assertThat(moved.stopped()).isEqualTo("SCREEN_CHANGED");
    assertThat(stale.stopped()).isEqualTo("STALE");
    assertThat(sent).containsExactly("tap:2:");
  }

  @Test
  void givenSearchFieldShowsSuggestions_whenMoreStepsRemain_thenContinues() {
    // given: 글을 넣자 추천 목록이 제목이 되고, 고를 항목은 조금 뒤에 나온다. 전송 단추는 없다
    var pick = new TapTarget(5, "서울숲 카페", false);
    replies.add(screen("READY", "map", "검색", List.of(), new TapTarget(2, "주소 검색", true, true, false)));
    replies.add(screen("ACTED", "map", "서울숲역", List.of(), typed("서울숲")));
    replies.add(screen("READY", "map", "서울숲역 서울숲 카페", List.of(), typed("서울숲"), pick));
    replies.add(screen("TAPPED", "map", "카페 목록", List.of()));

    // when
    var ran = batch.run(7, "muse", steps("[{\"action\":\"type\",\"value\":\"서울숲\"},{\"action\":\"tap\",\"label\":\"서울숲 카페\"}]"));

    // then
    assertThat(ran.stopped()).isNull();
    assertThat(sent).containsExactly("type:null:서울숲", "tap:5:");
  }

  @Test
  void givenSearchThenChatOpensWhileWaiting_whenNextButtonAppears_thenStops() {
    // given: 추천 목록을 기다리는 사이 같은 글이 든 대화방(전송 단추 있음)으로 바뀐다
    replies.add(screen("READY", "chat", "검색", List.of(), new TapTarget(2, "검색", true, true, false)));
    replies.add(screen("ACTED", "chat", "검색", List.of(), typed("안녕")));
    replies.add(screen("READY", "chat", "박 선생님", List.of(), typed("안녕"), new TapTarget(5, "사진", false), new TapTarget(6, "전송", false, false, true)));

    // when
    var ran = batch.run(7, "muse", steps("[{\"action\":\"type\",\"value\":\"안녕\"},{\"action\":\"tap\",\"label\":\"사진\"}]"));

    // then
    assertThat(ran.stopped()).isEqualTo("SCREEN_CHANGED");
    assertThat(sent).containsExactly("type:null:안녕");
  }

  @Test
  void givenRoomChangesAfterFieldTapOrTyping_whenMoreStepsRemain_thenStops() {
    // given: 입력칸을 누른 것은 화면 이동이 아니다
    var field = new TapTarget(2, "메시지", true, true, false);
    var photo = new TapTarget(5, "사진", false);
    replies.add(screen("READY", "chat", "김 선생님", List.of(), field));
    replies.add(screen("TAPPED", "chat", "김 선생님", List.of(), field));
    replies.add(screen("READY", "chat", "박 선생님", List.of(), field, photo));
    var tapped = batch.run(7, "muse", steps("[{\"action\":\"tap\",\"label\":\"메시지\"},{\"action\":\"tap\",\"label\":\"사진\"}]"));
    // 칸을 누른 결과가 이미 다른 방
    replies.add(screen("READY", "chat", "김 선생님", List.of(), field));
    replies.add(screen("TAPPED", "chat", "박 선생님", List.of(), field));
    var jumped = batch.run(7, "muse", steps("[{\"action\":\"tap\",\"label\":\"메시지\"},{\"action\":\"type\",\"value\":\"비밀\"}]"));
    assertThat(jumped.stopped()).isEqualTo("SCREEN_CHANGED");
    // 글을 넣은 뒤 제목이 달라짐
    replies.add(screen("READY", "chat", "김 선생님", List.of(), field));
    replies.add(screen("ACTED", "chat", "박 선생님", List.of(), typed("안녕"), photo, new TapTarget(6, "전송", false, false, true)));
    var wrote = batch.run(7, "muse", steps("[{\"action\":\"type\",\"value\":\"안녕\"},{\"action\":\"tap\",\"label\":\"사진\"}]"));
    // then
    assertThat(tapped.stopped()).isEqualTo("SCREEN_CHANGED");
    assertThat(wrote.stopped()).isEqualTo("SCREEN_CHANGED");
    assertThat(wrote.steps()).hasSize(1);
    assertThat(sent).containsExactly("tap:2:", "tap:2:", "type:null:안녕");
  }

  @Test
  void givenSharingPausedWhileWaiting_whenRunning_thenReportsPause() {
    // given
    var phone = mock(PhoneTaskRunner.class);
    when(phone.directStep(anyLong(), any(), any(), any(), any(), any(), anyBoolean()))
        .thenReturn(screen("READY", "home", "홈", List.of()),
            new DirectStep(ScreenRead.unavailable(Status.FAILED, "", false), "SHARE_PAUSED", null, List.of()));
    // when
    var ran = new CodiPhoneBatch(phone, Clock.systemUTC(), () -> { })
        .run(7, "muse", steps("[{\"action\":\"tap\",\"label\":\"검색\"}]"));
    // then
    assertThat(ran.stopped()).isEqualTo("SHARE_PAUSED");
  }

  @Test
  void givenBadSteps_whenParsing_thenWholeBatchIsRefused() {
    // given / when / then
    for (String bad : List.of("[]", "[{\"action\":\"tap\"}]", "[{\"action\":\"focus_spot\",\"value\":\"1,2\"}]",
        "[{\"action\":\"long_press\",\"label\":\"글\"}]", "[{\"action\":\"open_link\",\"value\":\"http://a.com\"}]",
        "[{\"action\":\"scroll\",\"value\":\"옆\"}]", "[{\"action\":\"home\"},{\"action\":\"type\",\"value\":3}]",
        "[" + "{\"action\":\"home\"},".repeat(6) + "{\"action\":\"home\"}]"))
      assertThat(steps(bad)).as(bad).isNull();
    assertThat(steps("[{\"action\":\"home\"},{\"action\":\"scroll\",\"value\":\"down\"}]")).hasSize(2);
  }
}
