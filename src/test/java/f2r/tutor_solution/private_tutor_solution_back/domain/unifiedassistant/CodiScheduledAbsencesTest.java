package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

class CodiScheduledAbsencesTest {
  private final CodiAppAccess access = mock();
  private final UserRepository users = mock();
  private final EasyTutorAccessService businesses = mock();
  private final EasyAttendanceEventRepository events = mock();
  private final CodiAbsenceScheduleRepository rows = mock();
  private final LocalDateTime now = LocalDateTime.parse("2026-12-07T09:00");
  private final AuthenticatedPrincipal owner = new AuthenticatedPrincipal(46L, "demo", "TUTOR");
  private final CodiScheduledAbsences schedules = new CodiScheduledAbsences(access, users, businesses, events, rows,
      Clock.fixed(Instant.parse("2026-12-07T00:00:00Z"), ZoneOffset.UTC));
  private final JsonMapper json = JsonMapper.builder().build();

  CodiScheduledAbsencesTest() { setField(schedules, "demoAcademy", 12L); }

  @Test void givenTimeInKorea_whenApproved_thenStoreOneOwnersDailyScheduleOrStopIt() {
    when(access.requireAcademy(owner)).thenReturn(12L);
    var set = json.createObjectNode().put("action","SET").put("time","09:05");
    assertThat(schedules.apply(owner,12,set)).contains("09:05");
    verify(rows).schedule(46,12,545,now.plusMinutes(5));
    schedules.apply(owner,12,json.createObjectNode().put("action","STOP"));
    verify(rows).deleteByOwnerIdAndAcademyId(46,12);
    assertThat(CodiAbsenceSchedule.next(LocalTime.of(8,0), now)).isEqualTo(now.plusDays(1).minusHours(1));
  }

  @Test void givenOtherAcademyOrUnknownFields_whenScheduling_thenRejectBeforeWrite() {
    when(access.requireAcademy(owner)).thenReturn(13L);
    assertThatThrownBy(() -> schedules.apply(owner,12,json.createObjectNode().put("action","STOP")))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> CodiScheduledAbsences.preview(json.createObjectNode().put("action","SET").put("time","24:03")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CodiScheduledAbsences.preview(json.createObjectNode().put("action","STOP").put("academyId",13)))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(rows);
  }

  private CodiAbsenceSchedule due() {
    var schedule = new CodiAbsenceSchedule();
    setField(schedule,"ownerId",46L); setField(schedule,"academyId",12L);
    setField(schedule,"minuteOfDay",540); setField(schedule,"nextRun",now);
    when(rows.lock(1)).thenReturn(Optional.of(schedule));
    var user = mock(User.class);
    when(user.getUserId()).thenReturn(46L); when(user.getLoginId()).thenReturn("demo"); when(user.getRole()).thenReturn(Role.TUTOR);
    when(users.findById(46L)).thenReturn(Optional.of(user));
    return schedule;
  }

  @Test void givenDueSchedule_whenTwoTicksRun_thenOnlyOneReportForAuthorizedBusinesses() {
    var schedule = due();
    when(access.enabledAcademy(owner)).thenReturn(12L);
    when(businesses.allowedBusinesses(owner.forCodiAcademy(12))).thenReturn(List.of(new EasyBusinessResponse(7L,"demo","가명")));
    when(events.countAbsentStudents(List.of(7L), now.toLocalDate(),now)).thenReturn(2);
    schedules.deliver(1);
    schedules.deliver(1);
    assertThat(schedule.getAbsentCount()).isEqualTo(2);
    assertThat(schedule.getNextRun()).isEqualTo(now.plusDays(1));
    verify(events,times(1)).countAbsentStudents(List.of(7L),now.toLocalDate(),now);
    when(rows.findByOwnerIdAndAcademyId(46,12)).thenReturn(Optional.of(schedule));
    when(access.requireAcademy(owner)).thenReturn(12L);
    assertThat(schedules.status(owner)).containsExactly(new CodiScheduledAbsences.View("09:00",now.plusDays(1),now,2));
  }

  @Test void givenOwnerChangedAcademies_whenDue_thenRemoveScheduleWithoutReadingAttendance() {
    var schedule = due();
    when(access.enabledAcademy(owner)).thenReturn(13L);
    schedules.deliver(1);
    verify(rows).delete(schedule);
    verifyNoInteractions(events,businesses);
  }
}
