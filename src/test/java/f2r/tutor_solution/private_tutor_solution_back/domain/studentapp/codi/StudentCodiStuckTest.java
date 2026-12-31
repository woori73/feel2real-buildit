package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxCalendar;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentLearningRecord;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class StudentCodiStuckTest {
  private final AuthenticatedPrincipal student = new AuthenticatedPrincipal(-4L, "app:8", "STUDENT_APP", null);
  private final StudentCodiService codi = mock(StudentCodiService.class);
  private final StudentCodiMessageRepository repository = mock(StudentCodiMessageRepository.class);
  private final StudentCodiMessages messages = mock(StudentCodiMessages.class);
  private final StudentLearningRecord records = mock(StudentLearningRecord.class);
  private final EasyAttendanceService attendance = mock(EasyAttendanceService.class);
  private final EasyTaxCalendar calendar = mock(EasyTaxCalendar.class);
  private final StudentCodiStuck stuck = new StudentCodiStuck(codi, repository, messages, records, attendance, calendar,
      Clock.fixed(Instant.parse("2026-12-29T18:00:00+09:00"), ZoneId.of("Asia/Seoul")));

  @BeforeEach
  void signedIn() {
    var code = mock(StudentAppCode.class);
    when(code.getBusinessId()).thenReturn(3L);
    when(code.getStudentId()).thenReturn(4L);
    when(codi.consentedMe(student)).thenReturn(new StudentCodiService.Me(code, null, null));
  }

  private static StudentCodiMessage left(String text) {
    var m = mock(StudentCodiMessage.class);
    when(m.getMessageId()).thenReturn(7L);
    when(m.getBody()).thenReturn(StudentCodiStuck.LEAD + text);
    return m;
  }

  private void open(StudentCodiMessage... list) {
    when(repository.findTop20ByBusinessIdAndStudentIdAndTaskKindAndTaskResultIsNullOrderByMessageIdAsc(3L, 4L, "STUCK")).thenReturn(List.of(list));
  }

  @Test
  void givenStuckProblem_whenAsked_thenOneMarkedLetterIsLeft() {
    // given
    var letter = new StudentCodiMessage(3L, 4L, false, "x", LocalDateTime.parse("2026-12-29T18:00:00"));
    when(messages.write(3L, 4L, false, StudentCodiStuck.LEAD + "워크북 40쪽 · 관계대명사")).thenReturn(letter);
    // when
    stuck.ask(student, new StudentCodiStuck.Stuck(" 워크북 40쪽 ·\n관계대명사 "));
    // then
    assertThat(letter.getTaskKind()).isEqualTo("STUCK");
    assertThat(letter.getTaskResult()).isNull();
  }

  @Test
  void givenSameProblemAlreadyLeft_whenPressedAgain_thenNoSecondLetter() {
    // given
    var before = left("워크북 40쪽");
    open(before);
    // when
    stuck.ask(student, new StudentCodiStuck.Stuck("워크북 40쪽"));
    // then
    verify(messages, never()).write(any(), any(), anyBoolean(), anyString());
  }

  @Test
  void givenNoText_whenPressed_thenRefused() {
    // given / when / then
    assertThatThrownBy(() -> stuck.ask(student, new StudentCodiStuck.Stuck(" "))).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenLetter_whenTeacherSawIt_thenOnlyStuckLettersAreClosed() {
    // given
    var mine = new StudentCodiMessage(3L, 4L, false, "x", LocalDateTime.now()).about("STUCK", null);
    var homework = new StudentCodiMessage(3L, 4L, false, "x", LocalDateTime.now()).about("HOMEWORK", 1L);
    when(repository.findByMessageIdAndBusinessIdAndStudentId(7L, 3L, 4L)).thenReturn(Optional.of(mine));
    when(repository.findByMessageIdAndBusinessIdAndStudentId(8L, 3L, 4L)).thenReturn(Optional.of(homework));
    // when
    stuck.seen(3L, 4L, 7L);
    // then
    assertThat(mine.getTaskResult()).isEqualTo("DONE");
    assertThatThrownBy(() -> stuck.seen(3L, 4L, 8L)).isInstanceOf(ResponseStatusException.class);
    assertThat(homework.getTaskResult()).isNull();
  }

  @Test
  void givenRecords_whenPreparingNextClass_thenStuckRecentBlanksAndOpenExamsAreShown() {
    // given
    var before = left("워크북 40쪽");
    open(before);
    var blank = Map.<String, Object>of("no", "15", "outcome", "UNANSWERED");
    var wrong = Map.<String, Object>of("no", "3", "outcome", "WRONG");
    when(records.build(3L, 4L, false)).thenReturn(Map.of(
        "attempts", List.of(Map.of("title", "2과", "submittedAt", "2026-12-28T10:00:00", "wrongItems", List.of(wrong, blank)),
            Map.of("title", "옛 시험", "submittedAt", "2026-12-01T10:00:00", "wrongItems", List.of(blank))),
        "assignedUnfinished", List.of(Map.of("title", "마감 지남", "status", "NOT_STARTED", "closesAt", "2026-12-28T10:00:00"),
            Map.of("title", "새 시험", "status", "NOT_STARTED", "closesAt", "2026-12-30T10:00:00"),
            Map.of("title", "푸는 중", "status", "IN_PROGRESS", "answered", 12, "total", 20))));
    var row = mock(EasyAttendanceService.StudentOverviewRow.class);
    when(row.studentId()).thenReturn(4L);
    when(row.weekdays()).thenReturn(List.of("FRI", "MON"));
    when(attendance.studentOverview(3L, LocalDate.parse("2026-12-29"))).thenReturn(List.of(row));
    when(calendar.isHoliday(LocalDate.parse("2027-01-01"))).thenReturn(true);
    // when
    var prep = stuck.prep(3L, 4L);
    // then
    assertThat(prep.get("nextClass")).isEqualTo("2027-01-04"); // 금요일은 공휴일이라 월요일
    assertThat(prep.get("stuck")).isEqualTo(List.of(Map.of("id", 7L, "text", "워크북 40쪽")));
    assertThat(prep.get("blanks")).isEqualTo(List.of(Map.of("title", "2과", "nos", List.of("15"))));
    assertThat(((List<?>) prep.get("exams")).stream().map(e -> ((Map<?, ?>) e).get("title")).toList()).asList().containsExactly("푸는 중", "새 시험");
  }
}
