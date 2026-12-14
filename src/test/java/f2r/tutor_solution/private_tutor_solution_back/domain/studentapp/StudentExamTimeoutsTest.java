package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamTimeouts;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 학생부 디지털 모의고사 기록의 시간 초과 판정(무DB). */
class StudentExamTimeoutsTest {

  private final StudentExamResultRepository results = mock(StudentExamResultRepository.class);
  private final TpAttemptRepository attempts = mock(TpAttemptRepository.class);
  private final StudentExamTimeouts timeouts = new StudentExamTimeouts(results, attempts);

  private static StudentExamResult result(long attemptId, long gradingId) {
    return StudentExamResult.builder().businessId(1L).studentId(7L).attemptId(attemptId).gradingId(gradingId)
        .examCode("X").examTitle("t").attemptNo(1).durationSec(0).totalCount(0).correctCount(0).build();
  }

  private static TpAttempt attempt(long id, LocalDateTime deadline, LocalDateTime submitted) {
    TpAttempt a = new TpAttempt();
    ReflectionTestUtils.setField(a, "attemptId", id);
    a.setDeadlineAt(deadline);
    a.setSubmittedAt(submitted);
    return a;
  }

  @Test
  @DisplayName("given 마감 후 5일 뒤 제출된 응시와 마감 안 제출된 응시 when 시간 초과 판정 then 늦은 응시의 채점 기록만 고른다")
  void timedOut_picksOnlyLateSubmissions() {
    // given
    LocalDateTime deadline = LocalDateTime.of(2026, 12, 4, 16, 0);
    when(results.findByGradingIdIn(List.of(10L, 20L))).thenReturn(List.of(result(1L, 10L), result(2L, 20L)));
    when(attempts.findAllById(org.mockito.ArgumentMatchers.<Iterable<Long>>any())).thenReturn(List.of(
        attempt(1L, deadline, deadline.plusMinutes(7_500)), attempt(2L, deadline, deadline.minusMinutes(1))));

    // when
    var late = timeouts.timedOut(List.of(10L, 20L));

    // then
    assertThat(late).containsExactly(10L);
  }

  @Test
  @DisplayName("given 마감 유예(30초) 안·밖·시각 없음 when late then 유예를 넘긴 것만 시간 초과")
  void late_usesGrace() {
    // given
    LocalDateTime deadline = LocalDateTime.of(2026, 12, 4, 16, 0);

    // when & then
    assertThat(StudentExamTimeouts.late(deadline, deadline.plusSeconds(30))).isFalse();
    assertThat(StudentExamTimeouts.late(deadline, deadline.plusSeconds(31))).isTrue();
    assertThat(StudentExamTimeouts.late(deadline, null)).isFalse();
    assertThat(StudentExamTimeouts.late(null, deadline)).isFalse();
  }
}
