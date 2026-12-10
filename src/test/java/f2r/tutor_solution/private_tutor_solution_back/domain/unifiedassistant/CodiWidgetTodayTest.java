package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.ClassView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.assertj.core.api.Assertions;

class CodiWidgetTodayTest {
  private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);

  private static ClassView cls(String name, String start, String... days) {
    return new ClassView(1L, name, null, null, List.of(days), start, null, null, null, "ACTIVE", 3);
  }

  @Test void givenTwoClassesTodayAndPendingGrading_whenBuildingLines_thenEarliestClassAttendanceAndGradingInThreeLines() {
    // given
    var classes = List.of(cls("중2 영어", "17:00", "MON", "WED"), cls("고1 수학", "15:00", "MON"), cls("주말반", "10:00", "SAT"));
    // when
    var lines = CodiWidgetToday.lines(MONDAY, classes, 2, 0);
    // then
    assertThat(lines).containsExactly("오늘 수업 2개 · 첫 수업 15:00 고1 수학", "출결 기록 아직 없음", "채점 기다리는 답지 2건");
  }

  @Test void givenClassesTodayWithAttendance_whenBuildingLines_thenAttendanceCountShown() {
    // given
    var classes = List.of(cls("중2 영어", null, "MON"));
    // when
    var lines = CodiWidgetToday.lines(MONDAY, classes, 0, 4);
    // then
    assertThat(lines).containsExactly("오늘 수업 1개 · 첫 수업 중2 영어", "출결 기록 4건");
  }

  @Test void givenNothingToday_whenBuildingLines_thenSingleInviteLine() {
    // given
    var classes = List.of(cls("주말반", "10:00", "SAT"));
    // when
    var lines = CodiWidgetToday.lines(MONDAY, classes, 0, 0);
    // then
    assertThat(lines).containsExactly(CodiWidgetToday.EMPTY);
  }

  @Test void givenOwnerWithoutBusiness_whenReading_thenEmptyLineWithoutTouchingRecords() {
    // given
    var access = mock(EasyTutorAccessService.class);
    var attendance = mock(EasyAttendanceService.class);
    var records = mock(EasyLessonRecordService.class);
    var events = mock(EasyAttendanceEventRepository.class);
    when(access.allowedBusinesses(any())).thenReturn(List.of());
    var service = new CodiWidgetToday(access, attendance, records, events);
    // when
    var today = service.read(new AuthenticatedPrincipal(54L, "owner", "TUTOR"));
    // then
    assertThat(today.lines()).containsExactly(CodiWidgetToday.EMPTY);
    verifyNoInteractions(attendance, records, events);
  }

  @Test void givenAcademyNotEnabled_whenCallingWidgetApi_thenDeniedAndNoRead() {
    // given
    var access = mock(CodiAppAccess.class);
    var today = mock(CodiWidgetToday.class);
    var tutor = new AuthenticatedPrincipal(54L, "owner", "TUTOR");
    when(access.requireWorkspace(tutor)).thenThrow(new CodiAppAccess.NotReady());
    var api = new CodiWidgetApi(access, today);
    // when / then
    Assertions.assertThatThrownBy(() -> api.today(tutor, new MockHttpServletResponse())).isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(today);
  }

  @Test void givenEnabledAcademy_whenCallingWidgetApi_thenNoStoreAndScopedPrincipal() {
    // given
    var access = mock(CodiAppAccess.class);
    var today = mock(CodiWidgetToday.class);
    var tutor = new AuthenticatedPrincipal(54L, "owner", "TUTOR");
    when(access.requireWorkspace(tutor)).thenReturn(12L);
    when(today.read(any())).thenReturn(new CodiWidgetToday.Today(MONDAY, List.of("출결 기록 1건")));
    var response = new MockHttpServletResponse();
    // when
    var result = new CodiWidgetApi(access, today).today(tutor, response);
    // then
    assertThat(result.lines()).containsExactly("출결 기록 1건");
    assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    verify(today).read(argThat(p -> Long.valueOf(12L).equals(p.codiAcademyId())));
  }

  @Test void givenPersonalUser_whenCallingWidgetApi_thenPersonalLineWithoutAcademyRead() {
    // given: 학원이 없는 개인 코디 사용자
    var access = mock(CodiAppAccess.class);
    var today = mock(CodiWidgetToday.class);
    var student = new AuthenticatedPrincipal(70L, "member", "STUDENT");
    when(access.requireWorkspace(student)).thenReturn(CodiAppAccess.PERSONAL);
    when(today.personal()).thenReturn(new CodiWidgetToday.Today(MONDAY, List.of(CodiWidgetToday.EMPTY)));
    // when
    var result = new CodiWidgetApi(access, today).today(student, new MockHttpServletResponse());
    // then
    assertThat(result.lines()).containsExactly(CodiWidgetToday.EMPTY);
    verify(today, never()).read(any());
  }
}
