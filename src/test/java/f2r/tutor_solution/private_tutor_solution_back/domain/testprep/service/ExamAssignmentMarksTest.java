package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExamAssignment;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;

@ExtendWith(MockitoExtension.class)
class ExamAssignmentMarksTest {
  private static final AuthenticatedPrincipal TUTOR = new AuthenticatedPrincipal(9L, "owner", "TUTOR");

  @Mock ExamAssignments assignments;
  @Mock ExamVersions versions;
  @Mock TpAttemptRepository attempts;
  @Mock JdbcTemplate jdbc;

  @ParameterizedTest
  @CsvSource(value = {"ALL_CORRECT,10,6", "ALL_WRONG,0,0", "RESET,null,null"}, nullValues = "null")
  void givenSubmittedObjectiveAndManualAnswers_whenBulkMarking_thenRecordChangedPointsAndEffectiveTotal(
      String operation, Integer expectedTotal, Integer expectedManual) throws Exception {
    // given: one correct objective answer and a teacher mark of two on a six-point manual question.
    var service = new ExamAssignmentMarks(assignments, versions, attempts, jdbc);
    var assignment = mock(TpExamAssignment.class);
    when(assignment.getVersionId()).thenReturn(8L);
    when(assignments.owned(TUTOR, 1L, 2L)).thenReturn(assignment);
    var attempt = new TpAttempt();
    attempt.setAssignmentId(2L);
    attempt.setExamVersionId(8L);
    attempt.setStatus("SUBMITTED");
    attempt.setTeacherScore(6);
    when(attempts.findForUpdate(3L)).thenReturn(Optional.of(attempt));
    var objective = new ExamVersions.Question(11L, "EN", "NAESIN_MC5", "객관식", null,
        "NONE", List.of("보기"), List.of("11-A"), "A", true, "", 1, 4, null);
    var manual = new ExamVersions.Question(12L, "EN", "SA", "서술형", null,
        "NONE", List.of(), List.of(), null, false, "", 2, 6, null);
    when(versions.get(8L)).thenReturn(new ExamVersions.Version(null,
        new ExamVersions.Snapshot("EXAM", "반 시험", null, 900, List.of(objective, manual), Map.of())));
    var original = resultRow(11, true, null, null);
    var overridden = resultRow(12, null, 6L, 2);
    doAnswer(call -> {
      RowCallbackHandler handler = call.getArgument(1);
      handler.processRow(original);
      handler.processRow(overridden);
      return null;
    }).when(jdbc).query(anyString(), org.mockito.ArgumentMatchers.<RowCallbackHandler>any(), eq(2L), eq(2L));

    // when
    service.mark(TUTOR, 1L, 2L, 3L, new ExamAssignmentMarks.Edit(null, null, operation, " 다시 채점 "));

    // then
    assertThat(attempt.getTeacherScore()).isEqualTo(expectedTotal);
    ArgumentCaptor<List<Object[]>> notes = ArgumentCaptor.captor();
    verify(jdbc).batchUpdate(anyString(), notes.capture());
    assertThat(notes.getValue()).hasSize("ALL_WRONG".equals(operation) ? 2 : 1);
    Object[] manualNote = notes.getValue().getLast();
    assertThat(manualNote).containsExactly(3L, 12L, 2, expectedManual, 9L, manualNote[5], "다시 채점");
    verify(jdbc).update(anyString(), eq(3L), eq(6), eq(expectedTotal == null ? 4 : expectedTotal),
        eq(9L), org.mockito.ArgumentMatchers.any(java.time.LocalDateTime.class), eq("다시 채점"));
  }

  private ResultSet resultRow(long questionId, Boolean correct, Long markId, Integer points) throws Exception {
    var row = mock(ResultSet.class);
    when(row.getLong(1)).thenReturn(3L);
    when(row.getLong(2)).thenReturn(questionId);
    when(row.getObject(3, Boolean.class)).thenReturn(correct);
    when(row.getObject(4, Long.class)).thenReturn(markId);
    when(row.getObject(5, Integer.class)).thenReturn(points);
    return row;
  }
}
