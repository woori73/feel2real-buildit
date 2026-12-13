package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 응시 시각 화면 표시(2026-12-13 재원생 실증 리허설: 22:11 KST 제출이 13:11로 보임). */
class TestPrepKstDisplayTest {

  private static final ZoneId UTC = ZoneId.of("UTC");
  private final TimeZone original = TimeZone.getDefault();

  @AfterEach
  void restore() {
    TimeZone.setDefault(original);
  }

  @Test
  void shown_unassignedAttemptStoredInUtc_isShownInKst() {
    // given: 운영 EC2(UTC)가 재원생 앱 개인 배정 응시의 제출 시각을 13:11:44로 기록했다
    TpAttempt attempt = new TpAttempt();
    LocalDateTime stored = LocalDateTime.of(2026, 12, 13, 13, 11, 44);

    // when
    String text = TestPrepService.shown(attempt, stored, UTC);

    // then: 학생이 실제로 낸 한국 시간 22:11:44
    assertThat(text).isEqualTo("2026-12-13 22:11:44");
  }

  @Test
  void shown_classAssignedAttemptAlreadyInKst_isNotShiftedTwice() {
    // given: 반·학생 묶음 배정 응시는 이미 한국 시간으로 기록한다
    TpAttempt attempt = new TpAttempt();
    attempt.setAssignmentId(7L);
    LocalDateTime stored = LocalDateTime.of(2026, 12, 13, 22, 11, 44);

    // when
    String text = TestPrepService.shown(attempt, stored, UTC);

    // then
    assertThat(text).isEqualTo("2026-12-13 22:11:44");
  }

  @Test
  void shown_lateNightUtc_movesToNextKoreanDate() {
    // given: UTC 12월 13일 16:30 = 한국 12월 14일 01:30
    TpAttempt attempt = new TpAttempt();

    // when
    String text = TestPrepService.shown(attempt, LocalDateTime.of(2026, 12, 13, 16, 30, 0), UTC);

    // then
    assertThat(text).isEqualTo("2026-12-14 01:30:00");
  }

  @Test
  void shown_serverAlreadyInKst_keepsValue_andNullStaysNull() {
    // given: 서버 기본 시간대가 이미 한국 시간
    TpAttempt attempt = new TpAttempt();

    // when / then
    assertThat(TestPrepService.shown(attempt, LocalDateTime.of(2026, 12, 13, 22, 11, 44), ZoneId.of("Asia/Seoul")))
        .isEqualTo("2026-12-13 22:11:44");
    assertThat(TestPrepService.shown(attempt, null, UTC)).isNull();
  }

  @Test
  void shownServerTime_convertsServerDefaultZoneToKst() {
    // given: 서버 기본 시간대가 UTC이고 답 저장 시각이 13:11:44
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"));

    // when
    String text = TestPrepService.shownServerTime(LocalDateTime.of(2026, 12, 13, 13, 11, 44));

    // then
    assertThat(text).isEqualTo("2026-12-13 22:11:44");
    assertThat(TestPrepService.shownServerTime(null)).isNull();
  }
}
