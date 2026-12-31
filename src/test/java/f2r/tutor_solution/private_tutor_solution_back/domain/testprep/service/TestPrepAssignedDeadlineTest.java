package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SaveAnswerRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SubmitRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttemptAnswer;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExamVersion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpQuestion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptAnswerRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class TestPrepAssignedDeadlineTest {
  private static final AuthenticatedPrincipal APP = new AuthenticatedPrincipal(-7L, "app:1", "STUDENT_APP");

  @Mock TpQuestionRepository questions;
  @Mock TpAttemptRepository attempts;
  @Mock TpAttemptAnswerRepository answers;
  @Mock ExamVersions versions;
  @Spy ObjectMapper json = new ObjectMapper();
  @InjectMocks TestPrepService service;

  @Test
  void givenExpiredAssignment_whenSavingAndSubmitting_thenRejectBeforeWritingOrLoadingSnapshot() {
    // given
    var attempt = expired("IN_PROGRESS");
    when(attempts.findForUpdate(3L)).thenReturn(Optional.of(attempt));
    var answer = new SaveAnswerRequest(11L, "11-A");

    // when / then
    assertThatExceptionOfType(ResponseStatusException.class)
        .isThrownBy(() -> service.saveAnswer(APP, 3L, answer))
        .satisfies(e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.GONE));
    assertThatExceptionOfType(ResponseStatusException.class)
        .isThrownBy(() -> service.submit(APP, 3L, new SubmitRequest(List.of(answer))))
        .satisfies(e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.GONE));
    assertThat(attempt.getStatus()).isEqualTo("IN_PROGRESS");
    assertThat(attempt.getSubmittedAt()).isNull();
    verifyNoInteractions(versions, questions, answers);
  }

  @Test
  void givenExpiredAssignmentWithSavedAnswer_whenFinalized_thenGradeOnceAtTheDeadline() {
    // given
    var attempt = expired("IN_PROGRESS");
    attempt.setAttemptId(3L);
    var row = new TpExamVersion(4L, 1, "cd".repeat(32), "{}", LocalDateTime.now());
    var question = new ExamVersions.Question(11L, "EN", "NAESIN_MC5", "발문", null, "NONE",
        List.of("가", "나"), List.of("11-A", "11-B"), "A", true, "", 1, 4, null);
    var version = new ExamVersions.Version(row, new ExamVersions.Snapshot("TEST", "반 시험", null, 900,
        List.of(question), Map.of()));
    var saved = new TpAttemptAnswer();
    saved.setQuestionId(11L);
    saved.setAnswerText("11-A");
    when(attempts.findForUpdate(3L)).thenReturn(Optional.of(attempt));
    when(versions.get(8L)).thenReturn(version);
    when(versions.questions(version)).thenReturn(List.of(question.asQuestion(4L, "[\"가\",\"나\"]")));
    when(answers.findByAttemptId(3L)).thenReturn(List.of(saved));

    // when
    service.finalizeExpiredAssignment(3L, attempt.getDeadlineAt());
    service.finalizeExpiredAssignment(3L, attempt.getDeadlineAt().plusSeconds(1));

    // then
    assertThat(attempt.getStatus()).isEqualTo("SUBMITTED");
    assertThat(attempt.getSubmittedAt()).isEqualTo(attempt.getDeadlineAt());
    assertThat(attempt.getOvertime()).isFalse();
    assertThat(saved.getAnswerText()).isEqualTo("11-A");
    assertThat(saved.getIsCorrect()).isTrue();
    assertThat(service.effectiveScore(attempt)).isEqualTo(4);
    verify(attempts).save(attempt);
    verify(answers).save(saved);
  }

  @Test
  void givenTimelySubmission_whenReceiptIsRetriedAfterDeadline_thenReturnOriginalReceipt() {
    // given
    var attempt = expired("SUBMITTED");
    attempt.setAttemptId(3L);
    attempt.setSubmittedAt(attempt.getDeadlineAt().minusSeconds(2));
    when(attempts.findForUpdate(3L)).thenReturn(Optional.of(attempt));
    var row = new TpExamVersion(4L, 1, "cd".repeat(32), "{}", LocalDateTime.now());
    when(versions.get(8L)).thenReturn(new ExamVersions.Version(row,
        new ExamVersions.Snapshot("EXAM", "반 시험", null, 900, List.of(), Map.of())));

    // when
    var scorecard = service.submit(APP, 3L, new SubmitRequest(List.of()));

    // then
    assertThat(scorecard.attemptId()).isEqualTo(3L);
    assertThat(scorecard.versionHash()).isEqualTo(row.getContentHash());
    verifyNoInteractions(answers);
  }

  @Test
  void givenUnassignedPractice_whenSavingPastTheTimer_thenKeepExistingPracticeBehavior() {
    // given
    var attempt = expired("IN_PROGRESS");
    attempt.setAssignmentId(null);
    attempt.setExamVersionId(null);
    when(attempts.findForUpdate(3L)).thenReturn(Optional.of(attempt));
    var question = TpQuestion.create(4L, "EN", "NAESIN_MC5", "발문", null, null, "A", "", 1, 4);
    question.setQuestionId(11L);
    when(questions.findByExamIdOrderByOrderNoAsc(4L)).thenReturn(List.of(question));

    // when
    service.saveAnswer(APP, 3L, new SaveAnswerRequest(11L, "A"));

    // then
    verify(answers).save(any(TpAttemptAnswer.class));
  }

  @Test
  void givenPilotExam_whenOpeningBeforeSubmit_thenNoKeyOrReviewAndNoOtherStudent() throws Exception {
    var attempt = expired("IN_PROGRESS");
    attempt.setAttemptId(3L);
    attempt.setStartedAt(LocalDateTime.now(ExamVersions.KST));
    attempt.setDeadlineAt(attempt.getStartedAt().plusMinutes(15));
    var question = new ExamVersions.Question(11L, "EN", "NAESIN_MC5", "English", null, "NONE",
        List.of("one", "two"), List.of("11-A", "11-B"), "A", true, "private explanation", 7, 4, null);
    var row = new TpExamVersion(4L, 1, "cd".repeat(32), "{}", LocalDateTime.now());
    var version = new ExamVersions.Version(row, new ExamVersions.Snapshot("TEST-EN", "English", null, 900,
        List.of(question), Map.of()));
    when(attempts.findById(3L)).thenReturn(Optional.of(attempt));
    when(versions.get(8L)).thenReturn(version);

    String body = json.writeValueAsString(service.resume(APP,3L));
    assertThat(body).contains("English").doesNotContain("answerKey","correctAnswer","explanation","private explanation");
    assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.review(APP,3L))
        .matches(e -> e.getStatusCode().equals(HttpStatus.BAD_REQUEST));
    var other = new AuthenticatedPrincipal(-8L, "app:2", "STUDENT_APP");
    assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.resume(other,3L))
        .matches(e -> e.getStatusCode().equals(HttpStatus.NOT_FOUND));
    attempt.setStatus("SUBMITTED");
    assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.review(other,3L))
        .matches(e -> e.getStatusCode().equals(HttpStatus.NOT_FOUND));
  }

  private TpAttempt expired(String status) {
    var attempt = new TpAttempt();
    attempt.setAssignmentId(2L);
    attempt.setExamVersionId(8L);
    attempt.setUserId(-7L);
    attempt.setExamId(4L);
    attempt.setStatus(status);
    attempt.setDeadlineAt(LocalDateTime.now(ExamVersions.KST).minusDays(1));
    return attempt;
  }
}
