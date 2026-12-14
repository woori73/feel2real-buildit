package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class CodiToolActivityTest {
  @Test
  void givenApprovedWork_whenRecordingOutcome_thenOnlyTheFourMetricsAreLogged() {
    // given
    Logger logger = (Logger) LoggerFactory.getLogger(CodiToolActivity.class);
    var capture = new ListAppender<ILoggingEvent>();
    capture.start();
    logger.addAppender(capture);
    var started = Instant.parse("2026-12-10T07:00:00Z");
    try {
      // when
      CodiToolActivity.record("Claude", CodiToolActivity.Outcome.APPROVED, 1, started, started.plusMillis(1250));
      CodiToolActivity.record("예상 밖의 모델 이름", CodiToolActivity.Outcome.CANCELLED, 1, started, started);
      // then
      assertThat(capture.list).extracting(ILoggingEvent::getFormattedMessage).containsExactly(
          "codi_work_result model=Claude outcome=APPROVED clicks=1 elapsed_ms=1250",
          "codi_work_result model=unknown outcome=CANCELLED clicks=1 elapsed_ms=0");
    } finally {
      logger.detachAppender(capture);
      capture.stop();
    }
  }

  @Test
  void givenReasoningSummaryText_whenMakingHeadline_thenLastBoldTitleOrFirstLineWithinLimit() {
    // given / when / then
    assertThat(CodiToolActivity.headline("**출결 확인**\n\n학생을 찾는다.\n\n**수납 정리**\n\n이번 달")).isEqualTo("수납 정리");
    assertThat(CodiToolActivity.headline("학생을 찾는다.\n다음 줄")).isEqualTo("학생을 찾는다.");
    assertThat(CodiToolActivity.headline(null)).isEmpty();
    assertThat(CodiToolActivity.headline("가".repeat(200))).hasSize(CodiToolActivity.HEADLINE_CHARS);
  }

  @Test
  void givenThinkingThenTool_whenTurnFinishes_thenThinkingEndsDoneAndOnlyToolStaysInRecord() {
    // given
    var shown = new java.util.ArrayList<CodiToolActivity.Step>();
    var activity = new CodiToolActivity(ignored -> {}, shown::add);
    activity.thinking("");
    activity.thinking("**학생 찾기**");
    activity.thinking("**학생 찾기**"); // 같은 제목은 다시 알리지 않는다
    activity.start("f2r", "mcp_1", "f2r_student_search");
    activity.result("mcp_1", false, "결과 1건을 확인했습니다.");
    // when
    activity.finish();
    // then
    assertThat(shown).extracting(CodiToolActivity.Step::summary)
        .containsExactly("", "학생 찾기", "", "결과 1건을 확인했습니다.", CodiToolActivity.THINKING_DONE);
    assertThat(shown.getLast().status()).isEqualTo("done");
    assertThat(activity.steps()).extracting(CodiToolActivity.Step::label).containsExactly("학생 찾기");
  }
}
