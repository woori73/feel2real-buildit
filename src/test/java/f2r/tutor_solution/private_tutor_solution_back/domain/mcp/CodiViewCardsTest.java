package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CodiViewCardsTest {
  final CodiViewCards cards = new CodiViewCards();
  final JsonMapper json = JsonMapper.builder().build();

  CodiViewCards.View result(String name, String payload) {
    cards.accept(name, json.readTree(payload), json);
    return cards.list().getLast();
  }

  @Test
  void givenAttendanceEvents_whenConverted_thenShowRecordedEventsWithoutGuessingMissingStudents() {
    var v =
        result(
            "f2r_attendance_check",
            """
{"date":"2026-12-08","studentId":46,"events":[{"eventType":"CHECK_IN"},{"eventType":"LATE"}]}
""");
    assertThat(v.type()).isEqualTo("ATTENDANCE_VIEW");
    assertThat(v.rows()).extracting(CodiViewCards.Row::value).containsExactly(1L, 1L);
  }

  @Test
  void givenTwoTuitionResults_whenSameToolRunsAgain_thenRetainOnlyLastReportedAmounts() {
    var tool = "f2r_tuition_status";
    result(tool, "{\"totalPaid\":5,\"totalBalance\":2,\"notFullyPaidCount\":1}");
    var v = result(tool, "{\"totalPaid\":7,\"totalBalance\":0,\"notFullyPaidCount\":0}");
    assertThat(cards.list()).hasSize(1);
    assertThat(v.rows()).extracting(CodiViewCards.Row::value).containsExactly(7L, 0L, 0L);
  }

  @Test
  void
      givenGradingDraftAndStudentBook_whenConverted_thenOnlyQuestionNumbersAndKnownTopicsLeaveServer() {
    var grade =
        json.readTree(
            """
{"totalCount":4,"correctCount":2,"wrongItems":[{"no":"2","topic":"문법"},{"no":"4","topic":"가명나래"}],
 "name":"가명나래","phone":"010-1234-1234","account":"123456789012","rrn":"000000-0000000",
 "feedback":"<img src='https://outside.invalid'>"}
""");
    var app =
        new McpCodiApps.Result(Map.of("secret", "redacted"), json.convertValue(grade, Map.class));
    cards.accept("f2r_grading_save", app, json);
    result(
        "f2r_student_book",
        "{\"gradings\":[" + grade + "],\"wrongTopics\":[{\"topic\":\"문법\",\"count\":1}]}");
    assertThat(cards.list()).hasSize(2);
    assertThat(json.writeValueAsString(cards.list()))
        .contains("2, 4", "문법 오답")
        .doesNotContain(
            "가명나래", "010-", "123456789012", "000000-", "https://outside", "img", "secret");
  }

  @Test
  void givenReviewResult_whenProjected_thenCountsEvidenceAndApprovalBoundaryRemainTogether() {
    var v = result("f2r_ledger_questions", """
        {"month":"2026-11","total":3,"needsCheck":1,"autoReady":2,"questions":[
          {"date":"2026-11-12","merchant":"거래처 · abcdef","amount":1200,
           "suggested":{"label":"학원 물품"},"reason":"지난 1번 학원 물품을 골랐어요."}]}
        """);
    assertThat(v.rows().getFirst().detail()).contains("자동 정리 2건","확인 필요 1건");
    assertThat(v.rows().get(1).detail()).contains("학원 물품","지난 1번");
    assertThat(v.rows().getLast().label()).isEqualTo("승인 전 저장 0건");
  }

  @Test
  void givenLedgerWithActualMonths_whenConverted_thenTotalsAndTrendUseDashboardBasis() {
    var v =
        result(
            "f2r_ledger_summary",
            """
{"expense":99,"dashboard":{"income":8,"expense":9,"profit":-1,"monthly":[{"month":"2026-12","profit":-1}]}}
""");
    assertThat(v.rows()).extracting(CodiViewCards.Row::value).containsExactly(8L, 9L, -1L);
    assertThat(v.series()).containsExactly(new CodiViewCards.Row("2026-12", -1L));
  }

  @Test
  void givenOfficialNotices_whenConverted_thenSortByDeadlineAndDropUntrustedLinks() {
    var v =
        result(
            "f2r_gov_support_list",
            """
{"items":[{"title":"나중 공고","applyEndDate":"2026-12-11","url":"https://outside.invalid/x"},
{"title":"먼저 공고","applyEndDate":"2026-12-09","target":"소상공인",
"url":"https://www.bizinfo.go.kr/web/lay1/bbs/S1T122C128/AS/74/view.do?pblancId=PBLN_00000000001"}]}
""");
    assertThat(v.rows()).extracting(CodiViewCards.Row::label).containsExactly("먼저 공고", "나중 공고");
    assertThat(v.rows().getFirst().url()).startsWith("https://www.bizinfo.go.kr/");
    assertThat(v.rows().getLast().url()).isNull();
  }

  @Test
  void givenLectureOrPcQueue_whenConverted_thenDisplayOnlyKnownStages() {
    assertThat(
            result("f2r_lecture_status", "{\"status\":\"approved\",\"title\":\"가명나래\"}")
                .rows()
                .getFirst()
                .detail())
        .isEqualTo("제작 대기");
    var v =
        result(
            "f2r_pc_task_list", "{\"open\":[{\"status\":\"running\"},{\"status\":\"running\"}]}");
    assertThat(v.rows()).containsExactly(new CodiViewCards.Row("제작 중", 2L));
  }

  @Test
  void givenFinishedAndFailedProduction_whenConverted_thenFailuresSayWhatAndWhyAndActionIsRetry() {
    // given: 완료 2건, 실패 1건(이유 기록), 진행 중 없음
    var payload =
        """
{"open":[],"done":[
 {"jobId":"a","status":"completed","type":"EXPECTED","exam":{"school":"가명중","grade":"2학년","semester":"2학기","exam":"기말"}},
 {"jobId":"b","status":"completed","type":"WORKSHEET","exam":{}},
 {"jobId":"c","status":"failed","type":"JIKBO","exam":{"school":"가명고","grade":"1학년","exam":"기말"},
  "error":"기출 자료를 찾지 못했습니다 010-1234-5678"}]}
""";
    // when
    var v = result("f2r_pc_task_list", payload);
    // then: 숫자와 함께 무엇이 왜 실패했는지 한 줄, 다음 일은 다시 맡기기(완성 알림은 없음)
    assertThat(v.rows())
        .contains(new CodiViewCards.Row("완료", 2L), new CodiViewCards.Row("실패", 1L))
        .contains(new CodiViewCards.Row(CodiViewCards.FAILED_JOB, null, "직보 · 가명고 1학년 기말 · 이유 기록 없음", null));
    assertThat(v.actions()).extracting(CodiViewCards.Action::label).containsExactly("실패한 작업 다시 맡기기");
  }

  @Test
  void givenFailedJobWithPlainReason_whenConverted_thenReasonIsShownClipped() {
    // given
    var payload =
        "{\"open\":[],\"done\":[{\"jobId\":\"c\",\"status\":\"failed\",\"type\":\"EXPECTED\",\"exam\":{\"school\":\"가명중\"},"
            + "\"error\":\"검수 통과 전에 시간이 끝났습니다\"}]}";
    // when
    var v = result("f2r_pc_task_list", payload);
    // then
    assertThat(v.rows().getLast().detail()).isEqualTo("예상문제 · 가명중 · 이유: 검수 통과 전에 시간이 끝났습니다");
  }

  @Test
  void givenAllProductionDone_whenConverted_thenNoActionButton() {
    // given / when
    var v = result("f2r_pc_task_list", "{\"open\":[],\"done\":[{\"jobId\":\"a\",\"status\":\"completed\"}]}");
    // then: 할 일이 없으면 단추도 없다(화면은 한 줄로 접는다)
    assertThat(v.rows()).containsExactly(new CodiViewCards.Row("완료", 1L));
    assertThat(v.actions()).isEmpty();
  }

  @Test
  void givenRunningProduction_whenConverted_thenCompletionNoticeActionStays() {
    // given / when
    var v = result("f2r_pc_task_list", "{\"open\":[{\"jobId\":\"a\",\"status\":\"running\"}]}");
    // then
    assertThat(v.actions()).extracting(CodiViewCards.Action::label).containsExactly("완성 알림");
  }

  @Test
  void givenMalformedReplacement_whenProjected_thenDropOnlyItsViewWithoutInterruptingResponse() {
    result("f2r_lecture_status", "{\"status\":\"queued\"}");
    result("f2r_tuition_status", "{\"totalPaid\":5,\"totalBalance\":2,\"notFullyPaidCount\":1}");
    assertThatCode(() -> cards.accept("f2r_tuition_status", Map.of("totalPaid", "bad"), json))
        .doesNotThrowAnyException();
    assertThat(cards.list()).extracting(CodiViewCards.View::type).containsExactly("LECTURE_STATUS");
  }
}
