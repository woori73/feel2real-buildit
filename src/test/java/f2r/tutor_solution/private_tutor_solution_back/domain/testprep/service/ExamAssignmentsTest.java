package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExamAssignment;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpAttemptRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamAssignmentRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ExamAssignmentsTest {
  private static final AuthenticatedPrincipal TUTOR = new AuthenticatedPrincipal(9L, "owner", "TUTOR");

  @Mock EasyTutorAccessService access;
  @Mock TpExamAssignmentRepository assignments;
  @Mock TpAttemptRepository attempts;
  @Mock ExamVersions versions;
  @Mock TestPrepService testPrep;
  @Mock JdbcTemplate jdbc;
  @InjectMocks ExamAssignments service;

  @BeforeEach
  void ownedAssignment() {
    var now = LocalDateTime.now(ExamVersions.KST);
    when(assignments.findByAssignmentIdAndBusinessId(2L, 1L)).thenReturn(Optional.of(
        new TpExamAssignment(8L, 1L, null, "학생 묶음", now, null, TUTOR.userId(), now, null, null)));
  }

  @Test
  void givenStartedAttempt_whenRemovingWithoutAcknowledgment_thenNoRosterChange() {
    // given
    givenRosterAttempt("IN_PROGRESS");

    // when / then
    assertThatExceptionOfType(ResponseStatusException.class)
        .isThrownBy(() -> service.removeFromRoster(TUTOR, 1L, 2L, 7L, false, false))
        .satisfies(e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    verify(jdbc, never()).update(anyString(), org.mockito.ArgumentMatchers.<Object[]>any());
  }

  @Test
  void givenStartedAttempt_whenRemovalIsAcknowledged_thenSoftRemoveRosterAndKeepAttempt() {
    // given
    givenRosterAttempt("IN_PROGRESS");

    // when
    service.removeFromRoster(TUTOR, 1L, 2L, 7L, true, false);

    // then
    verify(jdbc).update(contains("set removed_at="), org.mockito.ArgumentMatchers.any(LocalDateTime.class), eq(2L), eq(7L));
    assertThat(attempts.findByAssignmentIdAndUserId(2L, -7L)).isPresent();
  }

  @Test
  void givenSubmittedAttempt_whenHidingStudent_thenOnlyVisibilityChanges() {
    // given
    givenRosterAttempt("SUBMITTED");

    // when
    service.removeFromRoster(TUTOR, 1L, 2L, 7L, false, true);

    // then
    verify(jdbc).update(contains("set hidden_at="), org.mockito.ArgumentMatchers.any(LocalDateTime.class), eq(2L), eq(7L));
    verify(jdbc, never()).update(contains("set removed_at="), org.mockito.ArgumentMatchers.any(LocalDateTime.class), eq(2L), eq(7L));
  }

  @Test
  void givenSubmittedScore_whenTeacherOverrides_thenAuditStoresBeforeAfterActorTimeAndReason() {
    // given
    var attempt = fakeAttempt("SUBMITTED");
    when(attempts.findForUpdate(3L)).thenReturn(Optional.of(attempt));
    var item = new ExamVersions.Question(11L, "EN", "SA", "발문", null, "NONE",
        List.of(), List.of(), null, false, "", 1, 10, null);
    when(versions.get(8L)).thenReturn(new ExamVersions.Version(null,
        new ExamVersions.Snapshot("EXAM", "반 시험", null, 900, List.of(item), Map.of())));
    when(testPrep.effectiveScore(attempt)).thenReturn(4);
    var before = LocalDateTime.now(ExamVersions.KST);

    // when
    var change = service.overrideScore(TUTOR, 1L, 2L, 3L, 8, " 부분점 재검토 ");

    // then
    assertThat(change.previousScore()).isEqualTo(4);
    assertThat(change.newScore()).isEqualTo(8);
    assertThat(change.changedAt()).isAfterOrEqualTo(before);
    assertThat(attempt.getTeacherScore()).isEqualTo(8);
    verify(jdbc).update(contains("insert into tp_attempt_score_changes"), eq(3L), eq(4), eq(8),
        eq(9L), eq(change.changedAt()), eq("부분점 재검토"));
  }

  private void givenRosterAttempt(String status) {
    when(jdbc.queryForList(contains("for update"), eq(Long.class), eq(2L), eq(7L))).thenReturn(List.of(7L));
    when(attempts.findByAssignmentIdAndUserId(2L, -7L)).thenReturn(Optional.of(fakeAttempt(status)));
  }

  private TpAttempt fakeAttempt(String status) {
    var attempt = new TpAttempt();
    attempt.setAssignmentId(2L);
    attempt.setExamVersionId(8L);
    attempt.setStatus(status);
    return attempt;
  }
}
