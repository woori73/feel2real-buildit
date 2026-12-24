package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyClass;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyClassMember;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassMemberRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.EventView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.RecordForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxCalendar;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class StudentCodiAttendanceTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
  private final AuthenticatedPrincipal student = new AuthenticatedPrincipal(-4L, "app:8", "STUDENT_APP", null);
  private final StudentCodiService codi = mock(StudentCodiService.class);
  private final StudentCodiUsage usage = mock(StudentCodiUsage.class);
  private final EasyAttendanceService attendance = mock(EasyAttendanceService.class);
  private final EasyClassMemberRepository members = mock(EasyClassMemberRepository.class);
  private final StudentCodiProfile profile = mock(StudentCodiProfile.class);
  private final StudentCodiAttendance api = new StudentCodiAttendance(codi, usage, attendance, members, new EasyTaxCalendar());

  @BeforeEach
  void signedInStudent() {
    var code = mock(StudentAppCode.class);
    when(code.getBusinessId()).thenReturn(3L);
    when(code.getStudentId()).thenReturn(4L);
    when(profile.consented()).thenReturn(true);
    when(codi.me(student)).thenReturn(new StudentCodiService.Me(code, null, profile));
    when(usage.todayKst()).thenReturn(TODAY);
    when(attendance.activeEventOn(any(), any(), any(), any())).thenReturn(Optional.empty());
  }

  private static EasyClassMember seat(long classId, long businessId) {
    var business = mock(EasyBusiness.class);
    when(business.getBusinessId()).thenReturn(businessId);
    var clazz = mock(EasyClass.class);
    when(clazz.getClassId()).thenReturn(classId);
    when(clazz.isActive()).thenReturn(true);
    when(clazz.getBusiness()).thenReturn(business);
    var member = mock(EasyClassMember.class);
    when(member.getEasyClass()).thenReturn(clazz);
    when(member.activeOn(TODAY)).thenReturn(true);
    return member;
  }

  @Test
  void givenStudentInOneClass_whenCheckingIn_thenOwnAttendanceIsRecordedNowInThatClass() {
    // given
    var seats = List.of(seat(7L, 3L), seat(9L, 99L));
    when(members.findAllByStudent_StudentIdAndReleasedOnIsNull(4L)).thenReturn(seats);
    when(attendance.activeEventOn(3L, 4L, "CHECK_IN", TODAY)).thenReturn(Optional.of(
        new EventView(1L, "CHECK_IN", "등원", LocalDateTime.of(2026, 12, 23, 16, 5), null, "MANUAL", null, null)));
    // when
    var body = api.mark(student, new StudentCodiAttendance.Mark("CHECK_IN")).getBody();
    // then
    verify(attendance).record(3L, new RecordForm(7L, 4L, "CHECK_IN", null, StudentCodiAttendance.NOTE));
    assertThat(body).containsEntry("checkIn", "16:05").containsEntry("checkOut", null);
  }

  @Test
  void givenAlreadyRecordedToday_whenPressedAgain_thenNothingIsAdded() {
    // given
    when(attendance.alreadyRecordedForApproval(3L, 4L, "CHECK_OUT", TODAY)).thenReturn(true);
    // when
    api.mark(student, new StudentCodiAttendance.Mark("CHECK_OUT"));
    // then
    verify(attendance, never()).record(any(), any());
  }

  @Test
  void givenSeveralClasses_whenCheckingIn_thenRecordedWithoutGuessingTheClass() {
    // given
    var seats = List.of(seat(7L, 3L), seat(8L, 3L));
    when(members.findAllByStudent_StudentIdAndReleasedOnIsNull(4L)).thenReturn(seats);
    // when
    api.mark(student, new StudentCodiAttendance.Mark("CHECK_IN"));
    // then
    verify(attendance).record(3L, new RecordForm(null, 4L, "CHECK_IN", null, StudentCodiAttendance.NOTE));
  }

  @Test
  void givenOtherTypeOrNoConsent_whenMarking_thenRejected() {
    // given / when / then
    assertThatThrownBy(() -> api.mark(student, new StudentCodiAttendance.Mark("ABSENT")))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("등원이나 하원");
    when(profile.consented()).thenReturn(false);
    assertThatThrownBy(() -> api.today(student)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("시작하기");
    verify(attendance, never()).record(any(), any());
  }

  private static EasyAttendanceService.StudentOverviewRow row(long studentId, List<String> weekdays) {
    return new EasyAttendanceService.StudentOverviewRow(studentId, "가명", null, null, List.of(), weekdays, null, 0, null);
  }

  @Test
  void givenWeekdays_whenReadingToday_thenTellsOnlyWhetherThisStudentHasClass() {
    // given: 2026-12-23은 수요일
    when(attendance.studentOverview(3L, TODAY)).thenReturn(List.of(row(9L, List.of("MON")), row(4L, List.of("WED", "FRI"))));
    // when / then
    assertThat(api.today(student).getBody()).containsEntry("classDay", true);
    when(attendance.studentOverview(3L, TODAY)).thenReturn(List.of(row(4L, List.of("TUE", "THU"))));
    assertThat(api.today(student).getBody()).containsEntry("classDay", false);
  }

  @Test
  void givenPublicHoliday_whenReadingToday_thenNotAClassDayEvenOnClassWeekdayOrUnknownWeekday() {
    // given: 2026-12-25는 금요일 성탄절
    var christmas = LocalDate.of(2026, 12, 25);
    when(usage.todayKst()).thenReturn(christmas);
    when(attendance.studentOverview(3L, christmas)).thenReturn(List.of(row(4L, List.of("FRI"))));
    // when / then
    assertThat(api.today(student).getBody()).containsEntry("classDay", false);
    when(attendance.studentOverview(3L, christmas)).thenReturn(List.of(row(4L, List.of())));
    assertThat(api.today(student).getBody()).containsEntry("classDay", false);
  }

  @Test
  void givenOrdinarySaturday_whenStudentHasSaturdayClass_thenStillAClassDay() {
    // given
    var saturday = LocalDate.of(2026, 12, 26);
    when(usage.todayKst()).thenReturn(saturday);
    when(attendance.studentOverview(3L, saturday)).thenReturn(List.of(row(4L, List.of("SAT"))));
    // when / then
    assertThat(api.today(student).getBody()).containsEntry("classDay", true);
  }

  @Test
  void givenNoKnownWeekday_whenReadingToday_thenClassDayIsUnknown() {
    // given
    when(attendance.studentOverview(3L, TODAY)).thenReturn(List.of(row(4L, List.of())));
    // when / then
    assertThat(api.today(student).getBody()).containsEntry("classDay", null);
  }
}
