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

  @org.junit.jupiter.api.Test
  void givenDeviceTools_whenLabelled_thenOwnerSeesKoreanStepNames() {
    // given / when / then
    org.assertj.core.api.Assertions.assertThat(CodiToolActivity.knownLabel("f2r_device_list")).isEqualTo("학원 기기 목록 확인");
    org.assertj.core.api.Assertions.assertThat(CodiToolActivity.knownLabel("f2r_device_read")).isEqualTo("학원 기기 기록 확인");
    org.assertj.core.api.Assertions.assertThat(CodiToolActivity.knownLabel("f2r_device_ask")).isEqualTo("비서방 조사 요청 준비");
  }
}
