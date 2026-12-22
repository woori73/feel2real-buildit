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

  @Mock f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassRepository classes;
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

  @Test
  void givenEnglishRoster_whenOpeningDirectly_thenOnlyVisibleAssignedStudentInThisAcademy() {
    var db = new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(
        "jdbc:h2:mem:" + java.util.UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1"));
    org.springframework.test.util.ReflectionTestUtils.setField(service,"jdbc",db);
    db.execute("create table tp_exams(exam_code varchar, status varchar, kind varchar)");
    db.execute("insert into tp_exams values ('TEST-EN','PUBLISHED','NAESIN')");
    db.execute("create table tp_exam_assignments(assignment_id bigint,business_id bigint)");
    db.execute("create table tp_exam_assignment_students(assignment_id bigint,student_id bigint,removed_at timestamp,hidden_at timestamp)");
    db.execute("create table tp_attempts(attempt_id bigint,assignment_id bigint,user_id bigint)");
    db.execute("insert into tp_exam_assignments values (2,1),(3,2)");
    db.execute("insert into tp_exam_assignment_students values (2,7,null,null),(3,8,null,null)");
    db.execute("insert into tp_attempts values (77,2,-7),(78,3,-8)");
    var foreign = org.mockito.Mockito.mock(
        f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyClass.class,org.mockito.Mockito.RETURNS_DEEP_STUBS);
    when(foreign.getBusiness().getBusinessId()).thenReturn(2L);
    when(classes.findById(99L)).thenReturn(Optional.of(foreign));
    var request = new ExamAssignments.Request(1L,"TEST-EN",99L,null,null,LocalDateTime.now(),null);
    assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.prepare(TUTOR,request))
        .matches(e -> e.getStatusCode().equals(HttpStatus.NOT_FOUND));
    assertThat(service.visibleToStudent(2L,1L,7L)).isTrue();
    assertThat(service.visibleToStudent(2L,2L,7L)).isFalse();
    assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.start(1L,8L,2L));
    assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.start(2L,7L,2L));
    assertThat(service.verifyAttemptBusiness(77L,-7L,1L)).isTrue();
    assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.verifyAttemptBusiness(78L,-8L,1L));
    for (String column : List.of("hidden_at","removed_at")) {
      db.update("update tp_exam_assignment_students set "+column+"=current_timestamp where assignment_id=2");
      assertThat(service.visibleToStudent(2L,1L,7L)).isFalse();
      assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> service.verifyAttemptBusiness(77L,-7L,1L));
      db.update("update tp_exam_assignment_students set "+column+"=null where assignment_id=2");
    }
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
