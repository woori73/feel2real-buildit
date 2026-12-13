package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import java.time.LocalDateTime;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 응시 기록(student_exam_results)은 서버 기본 시간대로 기록한다 → 학생 앱·원장 화면에는 한국 시간으로 보낸다(2026-12-13). */
class StudentExamResultKstTest {

  private final TimeZone original = TimeZone.getDefault();

  @AfterEach
  void restore() {
    TimeZone.setDefault(original);
  }

  private static StudentExamResult result(LocalDateTime submittedAt) {
    return StudentExamResult.builder().businessId(1L).studentId(2L).attemptId(3L).examCode("PREHIGH-P1-R01")
        .examTitle("예비고1 1부 1회").attemptNo(1).startedAt(submittedAt.minusMinutes(30)).submittedAt(submittedAt)
        .durationSec(1800).totalCount(21).correctCount(18).wrongItems("[]").createdAt(submittedAt).build();
  }

  @Test
  void appResult_submittedAtStoredInUtc_isSentInKst() {
    // given: 운영 서버(UTC)가 13:11:44로 기록한 응시 기록
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    StudentExamResult r = result(LocalDateTime.of(2026, 12, 13, 13, 11, 44));

    // when: 앱 「내 응시 기록」 한 줄을 만들면
    StudentExamAppService.AppResult row = StudentExamAppService.view(r, "PREHIGH");

    // then: 학생이 낸 한국 시간 22:11:44
    assertThat(row.submittedAt()).isEqualTo("2026-12-13T22:11:44");
  }

  @Test
  void myPreHighRecord_submittedAtStoredInUtc_isSentInKst() {
    // given
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    StudentExamResult r = result(LocalDateTime.of(2026, 12, 13, 13, 11, 44));

    // when: 회원 예비고1 「내 기록」 한 줄을 만들면
    PreHighExamRecordService.MyRecord row = PreHighExamRecordService.myRecord(r);

    // then
    assertThat(row.submittedAt()).isEqualTo("2026-12-13T22:11:44");
  }

  @Test
  void appResult_serverAlreadyInKst_isNotShifted() {
    // given: 서버 기본 시간대가 한국 시간이면 값을 바꾸지 않는다(두 번 더하지 않음)
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
    StudentExamResult r = result(LocalDateTime.of(2026, 12, 13, 22, 11, 44));

    // when
    StudentExamAppService.AppResult row = StudentExamAppService.view(r, "PREHIGH");

    // then
    assertThat(row.submittedAt()).isEqualTo("2026-12-13T22:11:44");
  }
}
