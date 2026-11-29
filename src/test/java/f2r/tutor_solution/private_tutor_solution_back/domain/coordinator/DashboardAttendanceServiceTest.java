package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice.ParentNoticeService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class DashboardAttendanceServiceTest {
  private final CoordinatorService coordinator = mock(CoordinatorService.class);
  private final CoordJobRepository jobs = mock(CoordJobRepository.class);
  private final EasyTutorAccessService access = mock(EasyTutorAccessService.class);
  private final ParentNoticeService owners = mock(ParentNoticeService.class);
  private final DashboardAttendanceService service = new DashboardAttendanceService(coordinator, jobs, access, owners);
  private final AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(7L, "owner", "TUTOR");

  @BeforeEach void setup() { ReflectionTestUtils.setField(service, "writeEnabled", true); }

  @Test void givenSeveralBusinesses_whenSearchWithoutScope_thenRequireHumanSelection() {
    // given
    when(access.allowedBusinesses(tutor)).thenReturn(List.of(new EasyBusinessResponse(3L, "A", "A학원"),
        new EasyBusinessResponse(4L, "B", "B학원")));
    // when
    var result = service.search(tutor, new DashboardAttendanceService.Search(null, "가명"));
    // then
    assertThat(result.get("status")).isEqualTo("BUSINESS_REQUIRED");
    verifyNoInteractions(coordinator);
  }

  @Test void givenTutor_whenSearchInOwnedBusiness_thenOnlyLinkedStudentsAreSearched() {
    // given
    when(access.allowedBusinesses(tutor)).thenReturn(List.of(new EasyBusinessResponse(3L, "A", "학원")));
    when(coordinator.searchStudents(3L, "가명", true)).thenReturn(Map.of("matches", List.of()));
    // when
    service.search(tutor, new DashboardAttendanceService.Search(null, "가명"));
    // then
    verify(owners).requireOwner(tutor);
    verify(coordinator).searchStudents(3L, "가명", true);
  }

  @Test void givenDeniedOwnerOrBusiness_whenPreview_thenNoDraftOrAttendanceWrite() {
    var request = new CoordinatorService.AttendanceRequest("request-0001", 3L, 11L, "ABSENT", null, null);
    // given / when / then
    doThrow(new AccessDeniedException("권한 없음")).when(owners).requireOwner(tutor);
    assertThatThrownBy(() -> service.preview(tutor, request)).isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(coordinator, jobs);
    reset(owners);
    doThrow(new AccessDeniedException("다른 학원")).when(access).requireAllowedBusiness(tutor, 3L);
    assertThatThrownBy(() -> service.preview(tutor, request)).isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(coordinator, jobs);
  }

  @Test void givenRequestAlreadyUsedByMcp_whenPreview_thenRejectDifferentScope() {
    // given
    var now = LocalDateTime.now();
    var other = new CoordJob("other", 7L, 3L, "request-0001", "ATTENDANCE", "MCP", null, "{}", "hash", now, now.plusMinutes(30));
    when(jobs.findByUserIdAndRequestId(7L, "request-0001")).thenReturn(Optional.of(other));
    // when / then
    assertThatThrownBy(() -> service.preview(tutor,
        new CoordinatorService.AttendanceRequest("request-0001", 3L, 11L, "ABSENT", null, null)))
        .isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(coordinator);
  }

  @Test void givenSavedJob_whenConfirmResponseIsRetried_thenReturnSameResultWithoutExecutingAgain() {
    // given
    var now = LocalDateTime.now();
    var job = new CoordJob("job", 7L, 3L, "request-0001", "ATTENDANCE", "DASHBOARD", null, "{}", "hash", now, now.plusMinutes(30));
    job.complete("{}", now);
    when(jobs.findLockedByJobIdAndUserIdAndKindAndSource("job", 7L, "ATTENDANCE", "DASHBOARD")).thenReturn(Optional.of(job));
    when(coordinator.view(job, "", false)).thenReturn(Map.of("status", "completed", "jobId", "job", "result", Map.of("eventId", 22)));
    // when
    var result = service.confirm(tutor, new DashboardAttendanceService.Decision("job", "hash"));
    // then
    assertThat(result.get("status")).isEqualTo("completed");
    assertThat(result.get("planHash")).isEqualTo("hash");
    verify(coordinator, never()).confirmDashboardAttendance(any(), any(), any());
    assertThatThrownBy(() -> service.confirm(tutor, new DashboardAttendanceService.Decision("job", "wrong")))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test void givenWritesDisabled_whenPreview_thenOwnerCanNeverCreateDraft() {
    // given
    ReflectionTestUtils.setField(service, "writeEnabled", false);
    // when / then
    assertThatThrownBy(() -> service.preview(tutor,
        new CoordinatorService.AttendanceRequest("request-0001", 3L, 11L, "ABSENT", null, null)))
        .isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(jobs, coordinator);
  }

  @Test void givenOtherOwnersJob_whenConfirmOrUndo_thenNoWriteAndNoResultDisclosure() {
    // given: the scoped lock cannot find another user's job or a different source/kind.
    when(jobs.findLockedByJobIdAndUserIdAndKindAndSource("other-job", 7L, "ATTENDANCE", "DASHBOARD"))
        .thenReturn(Optional.empty());
    var decision = new DashboardAttendanceService.Decision("other-job", "hash");
    // when / then
    assertThatThrownBy(() -> service.confirm(tutor, decision)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> service.undo(tutor, decision)).isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(coordinator);
  }
}
