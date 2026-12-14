package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantTaskBoard;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkProgress;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CodiLiveCardsTest {
  static AssistantTaskBoard.TaskView task(String output) {
    return new AssistantTaskBoard.TaskView(5L, "a1b2c3", 1L, 10L, "Pickle", "내역 받아 줘", output, "DONE", 11L,
        "Pickle", "11월 내역 올렸어요", "", "", "");
  }

  @Test
  void givenDoneServerTask_whenCard_thenApprovalAskAndHideKeyAndMoreOnly() {
    // given
    var card = new CodiWorkProgress.Card("00000000-0000-4000-8000-000000000002", "SERVER_TASK", "LEDGER", "DONE",
        "세븐이 장부 입력·분개를 준비했어요. 승인하면 장부에 넣어요.", "분개 3건", List.of(), 3, false,
        List.of("이번 일 약 120원 · 이번 달 청구 예정 1,200원 (MVP 기간 무료)"));

    // when
    var alert = CodiLiveCards.work(card);

    // then
    assertThat(alert.hideKey()).isEqualTo("WORK_DONE:00000000-0000-4000-8000-000000000002");
    assertThat(CodiProactiveAlerts.KEY.matcher(alert.hideKey()).matches()).isTrue();
    assertThat(alert.actions()).extracting(CodiProactiveAlerts.Action::label).contains("승인할 것 보기", "확인했어요");
    assertThat(alert.title()).doesNotContain("원");
    assertThat(alert.more()).singleElement().asString().contains("MVP 기간 무료");
  }

  @Test
  void givenDisconnectedQueuedJob_whenCard_thenConnectButton() {
    // given
    var card = new CodiWorkProgress.Card("00000000-0000-4000-8000-000000000003", "PC_TASK", "WORKSHEET", "QUEUED",
        "세븐에게 「학습지」 맡겼어요.", "연결만 해 주시면 바로 시작해요.", List.of(), 0, true, List.of());

    // when
    var alert = CodiLiveCards.work(card);

    // then
    assertThat(alert.actions()).extracting(CodiProactiveAlerts.Action::label).containsExactly("연결");
    assertThat(alert.hideKey()).startsWith("WORK:");
  }

  @Test
  void givenDoneProductionWithFiles_whenCard_thenOpenButtons() {
    // given
    var card = new CodiWorkProgress.Card("00000000-0000-4000-8000-000000000004", "PC_TASK", "WORKSHEET", "DONE",
        "세븐이 「학습지」 끝냈어요.", "", List.of(Map.of("label", "PDF", "url", "/f/1")), 0, false, List.of());

    // when
    var alert = CodiLiveCards.work(card);

    // then
    assertThat(alert.actions().getFirst()).isEqualTo(new CodiProactiveAlerts.Action("OPEN", "PDF", "/f/1"));
  }

  @Test
  void givenAssistantResult_whenCard_thenCollectedWithoutNamingAssistantAndLedgerAction() {
    // given
    var done = new AssistantTaskBoard.Card("DONE", task("LEDGER_FILE"));

    // when
    var alert = CodiLiveCards.task(done);

    // then
    assertThat(alert.title()).contains("자료 수집 완료").doesNotContain("Pickle");
    assertThat(alert.actions()).extracting(CodiProactiveAlerts.Action::label).contains("장부에 넣기", "결과 정리해 줘");
    assertThat(alert.hideKey()).isEqualTo("ATASK:5");
  }

  @Test
  void givenTimedOutTask_whenCard_thenGentleReminder() {
    // given
    var late = new AssistantTaskBoard.Card("LATE", task("TEXT"));

    // when
    var alert = CodiLiveCards.task(late);

    // then
    assertThat(alert.hideKey()).isEqualTo("ATASK_LATE:5");
    assertThat(alert.actions()).extracting(CodiProactiveAlerts.Action::label).contains("다시 부탁하기");
  }
}
