package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAttendanceEvent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class CodiWorkReadsTest {
  final EasyTutorAccessService access = mock(EasyTutorAccessService.class);
  final CoordStudentIdentity identities = mock(CoordStudentIdentity.class);
  final EasyAttendanceEventRepository events = mock(EasyAttendanceEventRepository.class);
  final CoordRecordActions records = mock(CoordRecordActions.class);
  final CoordStudentActions classes = mock(CoordStudentActions.class);
  final CoordIdentityRepository roster = mock(CoordIdentityRepository.class);
  final DailyAttendance daily = mock(DailyAttendance.class);
  final CodiWorkReads service = new CodiWorkReads(access, identities, events, records, classes, roster, daily);
  final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(7L, "owner", "ADMIN").forCodiAcademy(12);
  final CoordStudentIdentity.Candidate selected = new CoordStudentIdentity.Candidate(46L, "김○우", 2, List.of(), "ref");
  final LocalDate friday = LocalDate.of(2026, 12, 4);

  EasyAttendanceEvent event(EasyAttendanceEvent.Type type) {
    return EasyAttendanceEvent.builder().student(EasyStudent.builder().name("김진우").build())
        .eventType(type).occurredAt(friday.atTime(14, 20)).build();
  }

  @Test void givenValidCheckIn_whenAskedLastDay_thenReturnMaskedWeekdayOrMissingRecord() {
    // given
    when(identities.requireCurrentSelection(8L, 46L, "ref", true)).thenReturn(selected);
    when(events.findFirstByBusiness_BusinessIdAndStudent_StudentIdAndEventTypeAndSupersededFalseOrderByOccurredAtDesc(
        8L, 46L, EasyAttendanceEvent.Type.CHECK_IN)).thenReturn(Optional.of(event(EasyAttendanceEvent.Type.CHECK_IN)), Optional.empty());
    var question = Map.<String, Object>of("period", "LAST_CHECK_IN");
    // when / then
    assertThat(service.read(owner, 8L, "f2r_attendance_check", 46L, "ref", question).answer())
        .isEqualTo("김○우 학생의 마지막 출석은 12월 4일(금요일)입니다.");
    assertThat(service.read(owner, 8L, "f2r_attendance_check", 46L, "ref", question).answer())
        .isEqualTo("김○우 학생의 출석 기록이 없습니다.");
  }

  @Test void givenExplicitAbsentAndCheckIn_whenAskingToday_thenOnlyReturnRecordedAbsences() {
    // given
    when(events.findByBusiness_BusinessIdAndOccurredOnAndSupersededFalseOrderByOccurredAtDesc(8L, friday))
        .thenReturn(List.of(event(EasyAttendanceEvent.Type.ABSENT), event(EasyAttendanceEvent.Type.CHECK_IN)));
    // when
    var result = service.attendance(8L, null, Map.of("period", "TODAY", "eventType", "ABSENT"), friday);
    // then
    assertThat(result.data()).containsEntry("total", 1);
    assertThat(result.data().toString()).contains("김○우", "결석", "14:20").doesNotContain("등원", "김진우");
  }

  @Test void givenWholeAcademyToday_whenNoEventType_thenReturnTheExpectedRosterNotOnlyRecordedEvents() {
    // given
    when(daily.read(8L, friday, null)).thenReturn(new DailyAttendance.Sheet(friday.toString(), null,
        List.of(new DailyAttendance.Group("금요반", 1, 0, 0, 1, List.of(
            new DailyAttendance.Student("김○우", "등원", "14:20"), new DailyAttendance.Student("이○나", "미기록", null)))),
        null));
    // when
    var result = service.attendance(8L, null, Map.of("period", "TODAY"), friday);
    // then
    assertThat(result.data()).containsEntry("date", "2026-12-04").doesNotContainKey("students");
    assertThat(result.data().toString()).contains("금요반", "김○우", "이○나", "미기록", "unrecorded=1");
    verifyNoInteractions(events);
  }

  @Test void givenSelectedStudent_whenReadingWeekAndDateRange_thenLimitQueryToThatStudentAndThoseDays() {
    // given / when
    var week = service.attendance(8L, selected, Map.of("period", "THIS_WEEK"), friday);
    var range = service.attendance(8L, selected, Map.of("period", "RANGE", "from", "2026-12-01", "to", "2026-12-03"), friday);
    // then
    assertThat(week.data()).containsEntry("from", "2026-11-30").containsEntry("to", "2026-12-04");
    assertThat(range.data()).containsEntry("from", "2026-12-01").containsEntry("to", "2026-12-03");
    verify(events).findByBusiness_BusinessIdAndStudent_StudentIdAndOccurredOnBetweenAndSupersededFalseOrderByOccurredAtDesc(
        8L, 46L, friday.minusDays(4), friday);
    verify(events).findByBusiness_BusinessIdAndStudent_StudentIdAndOccurredOnBetweenAndSupersededFalseOrderByOccurredAtDesc(
        8L, 46L, friday.minusDays(3), friday.minusDays(1));
    assertThatThrownBy(() -> service.attendance(8L, selected, Map.of("period", "RANGE", "from","2026-12-03","to","2026-12-01"), friday))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.attendance(8L, null, Map.of("period", "THIS_WEEK"), friday))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test void givenStudentBookWithPrivateNotes_whenReading_thenOnlyReturnRedactedLearningFields() {
    // given
    when(identities.requireCurrentSelection(8L, 46L, "ref", true)).thenReturn(selected);
    when(roster.linkedNames(8L)).thenReturn(List.of("김진우"));
    when(records.book(8L,46L)).thenReturn(Map.of("lessons", List.of(Map.of("lessonRange", "분수", "nextHomework",
        "김진우 연습 010-9999-0000", "teacherNote", "보호자 메모")), "gradings", List.of(Map.of("correctCount", 4)),
        "wrongTopics", List.of(Map.of("topic","나눗셈")), "weakness", Map.of("summary","통분 연습")));
    // when
    var book = service.read(owner, 8L, "f2r_student_book", 46L, "ref", Map.of()).data().toString();
    // then
    assertThat(book).contains("김○우","분수","연습","correctCount=4","나눗셈","통분")
        .doesNotContain("김진우","010-9999-0000","보호자 메모","teacherNote");
  }

  @Test void givenClassesMembersAndPending_whenReading_thenExposeOnlyRosterAndGradingSummary() {
    // given
    when(classes.classes(8L,null,false)).thenReturn(Map.of("classes", List.of(
        Map.of("classId", 5, "name", "오후반", "memberCount", 1, "teacherName", "비공개"))));
    when(classes.classes(8L,5L,false)).thenReturn(Map.of("members", List.of(Map.of("displayName", "김○우", "grade", 2))));
    when(records.pending(8L,null)).thenReturn(Map.of("pending", List.of(
        Map.of("displayName","김○우","subjectArea","영어","photos","비공개"))));
    // when / then
    assertThat(service.read(owner,8L,"f2r_class_list", null,null, Map.of()).data().toString()).contains("오후반","memberCount=1").doesNotContain("비공개");
    assertThat(service.read(owner,8L,"f2r_class_list", null,null, Map.of("classId",5)).data().toString()).contains("김○우","grade=2");
    assertThat(service.read(owner,8L,"f2r_grading_pending", null,null, Map.of()).data().toString()).contains("김○우","영어").doesNotContain("비공개","photos");
  }

  @Test void givenOtherBusinessOrInvalidRef_whenReading_thenDenyBeforeAccessingData() {
    // given
    when(access.requireAllowedBusiness(owner, 9L)).thenThrow(new AccessDeniedException("다른 학원"));
    when(identities.requireCurrentSelection(8L, 46L, "old", true)).thenThrow(new IllegalArgumentException("선택 만료"));
    // when / then
    assertThatThrownBy(() -> service.read(owner,9L,"f2r_grading_pending",null,null,Map.of())).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.read(owner,8L,"f2r_student_book",46L,"old",Map.of())).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(records, classes, events, roster);
  }
}
