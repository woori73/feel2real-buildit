package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttemptAnswer;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpQuestion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptAnswerRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 시간이 지난 개인 배정 응시 정리(closeExpiredUnversioned). 실제 사례를 그대로 옮긴다:
 * 90분 내신 시험을 시작하고 닫은 뒤 7543분(약 5일) 뒤 다시 열었다. 예전에는 빈 답안이 0점·「걸린 시간 7543분」으로 채점됐다.
 */
class TestPrepExpiredAttemptTest {

  private final TpExamRepository exams = mock(TpExamRepository.class);
  private final TpQuestionRepository questions = mock(TpQuestionRepository.class);
  private final TpAttemptRepository attempts = mock(TpAttemptRepository.class);
  private final TpAttemptAnswerRepository answers = mock(TpAttemptAnswerRepository.class);
  private final TestPrepService service = new TestPrepService(exams, questions, attempts, answers, new ObjectMapper(),
      mock(NaesinAccessService.class), mock(ExamVersions.class));

  /** 재원생 앱 학생(STUDENT_APP)은 쓰기 때 잠금 조회(findForUpdate)를 쓴다. */
  private final AuthenticatedPrincipal student = new AuthenticatedPrincipal(-7L, "app", "STUDENT_APP", null);

  private TpAttempt attempt(long id, LocalDateTime startedAt, int limitMin) {
    TpAttempt a = new TpAttempt();
    a.setAttemptId(id); a.setUserId(-7L); a.setExamId(11L); a.setStatus("IN_PROGRESS");
    a.setStartedAt(startedAt); a.setDeadlineAt(startedAt.plusMinutes(limitMin));
    when(attempts.findForUpdate(id)).thenReturn(Optional.of(a));
    when(attempts.save(any(TpAttempt.class))).thenAnswer(i -> i.getArgument(0));
    return a;
  }

  private static TpAttemptAnswer answer(long attemptId, long questionId, String text) {
    TpAttemptAnswer a = new TpAttemptAnswer();
    a.setAttemptId(attemptId); a.setQuestionId(questionId); a.setAnswerText(text);
    return a;
  }

  private void naesinExamWithTwoQuestions() {
    TpExam exam = mock(TpExam.class);
    when(exam.getKind()).thenReturn("NAESIN");
    when(exams.findById(11L)).thenReturn(Optional.of(exam));
    TpQuestion q1 = question(1L, "B");
    TpQuestion q2 = question(2L, "C");
    when(questions.findByExamIdOrderByOrderNoAsc(11L)).thenReturn(List.of(q1, q2));
  }

  private static TpQuestion question(long id, String key) {
    TpQuestion q = mock(TpQuestion.class);
    when(q.getQuestionId()).thenReturn(id);
    when(q.getSection()).thenReturn("S");
    when(q.getTaskType()).thenReturn("NAESIN_MC5");
    when(q.getAutoScore()).thenReturn(true);
    when(q.getAnswerKey()).thenReturn(key);
    when(q.getPoints()).thenReturn(3);
    return q;
  }

  @Test
  @DisplayName("given 7543분 전에 시작한 90분 응시에 저장된 답이 없음 when 정리하면 then ABANDONED로 끝나고 채점(제출 시각·점수)은 없다")
  void expiredWithoutAnswers_isAbandonedNotGraded() {
    // given
    TpAttempt a = attempt(70L, LocalDateTime.now().minusMinutes(7543), 90);
    when(answers.findByAttemptId(70L)).thenReturn(List.of(answer(70L, 1L, "  ")));
    // when
    String closed = service.closeExpiredUnversioned(student, 70L);
    // then
    assertThat(closed).isEqualTo(TestPrepService.CLOSED_ABANDONED);
    assertThat(a.getStatus()).isEqualTo("ABANDONED");
    assertThat(a.getSubmittedAt()).isNull();
    assertThat(a.getSectionScoresJson()).isNull();
    verify(answers, never()).save(any());
  }

  @Test
  @DisplayName("given 7543분 전에 시작한 90분 응시에 답 1개 저장 when 정리하면 then 마감 시각에 채점되어 걸린 시간은 90분이고 시간 초과가 아니다")
  void expiredWithAnswers_isGradedAtDeadline() {
    // given
    LocalDateTime started = LocalDateTime.now().minusMinutes(7543);
    TpAttempt a = attempt(71L, started, 90);
    when(answers.findByAttemptId(71L)).thenReturn(List.of(answer(71L, 1L, "B")));
    naesinExamWithTwoQuestions();
    // when
    String closed = service.closeExpiredUnversioned(student, 71L);
    // then
    assertThat(closed).isEqualTo(TestPrepService.CLOSED_GRADED);
    assertThat(a.getStatus()).isEqualTo("SUBMITTED");
    assertThat(a.getSubmittedAt()).isEqualTo(started.plusMinutes(90));
    assertThat(Duration.between(a.getStartedAt(), a.getSubmittedAt()).toMinutes()).isEqualTo(90);
    assertThat(a.getOvertime()).isFalse();
  }

  @Test
  @DisplayName("given 마감은 지났지만 30초 유예 안 when 정리하면 then 손대지 않는다(화면의 마지막 자동 제출을 그대로 받는다)")
  void withinGrace_untouched() {
    // given
    TpAttempt a = attempt(72L, LocalDateTime.now().minusMinutes(90).minusSeconds(10), 90);
    // when
    String closed = service.closeExpiredUnversioned(student, 72L);
    // then
    assertThat(closed).isNull();
    assertThat(a.getStatus()).isEqualTo("IN_PROGRESS");
  }

  @Test
  @DisplayName("given 아직 시간이 남은 응시 when 정리하면 then 손대지 않는다(이어 풀기)")
  void beforeDeadline_untouched() {
    // given
    TpAttempt a = attempt(73L, LocalDateTime.now().minusMinutes(30), 90);
    // when
    String closed = service.closeExpiredUnversioned(student, 73L);
    // then
    assertThat(closed).isNull();
    assertThat(a.getStatus()).isEqualTo("IN_PROGRESS");
  }

  @Test
  @DisplayName("given 이미 제출된 응시 when 정리하면 then 손대지 않는다(기존 기록 그대로)")
  void submitted_untouched() {
    // given
    TpAttempt a = attempt(74L, LocalDateTime.now().minusMinutes(7543), 90);
    a.setStatus("SUBMITTED");
    // when
    String closed = service.closeExpiredUnversioned(student, 74L);
    // then
    assertThat(closed).isNull();
    assertThat(a.getStatus()).isEqualTo("SUBMITTED");
    verify(answers, never()).findByAttemptId(any());
  }
}
