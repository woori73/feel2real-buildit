package f2r.tutor_solution.private_tutor_solution_back.domain.easy.attendancenotice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAttendanceEvent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class AttendanceNoticeTest {
  EasyAttendanceEventRepository events = mock(EasyAttendanceEventRepository.class);
  EasyTutorAccessService access = mock(EasyTutorAccessService.class);
  AttendanceNotice notice = new AttendanceNotice(events, access);
  AuthenticatedPrincipal tutor = mock(AuthenticatedPrincipal.class);

  EasyAttendanceEvent event(EasyAttendanceEvent.Type type, boolean superseded) {
    EasyBusiness business = mock(EasyBusiness.class);
    when(business.getBusinessId()).thenReturn(7L);
    when(business.getName()).thenReturn("가짜학원");
    EasyStudent student = mock(EasyStudent.class);
    when(student.getName()).thenReturn("가나다");
    EasyAttendanceEvent e = mock(EasyAttendanceEvent.class);
    when(e.getBusiness()).thenReturn(business);
    when(e.getStudent()).thenReturn(student);
    when(e.getEventType()).thenReturn(type);
    when(e.isSuperseded()).thenReturn(superseded);
    when(e.getOccurredAt()).thenReturn(LocalDateTime.of(2026, 12, 26, 16, 5));
    when(access.requireAllowedBusiness(any(), eq(7L))).thenReturn(business);
    return e;
  }

  @Test
  @DisplayName("given 등원·하원 when 문구를 만들면 then 학원·학생·시각만 넣고 연락처는 없다")
  void text() {
    // given
    LocalDateTime at = LocalDateTime.of(2026, 12, 26, 16, 5);
    // when
    String in = AttendanceNotice.text("가짜학원", "가나다", EasyAttendanceEvent.Type.CHECK_IN, at);
    String out = AttendanceNotice.text(null, " ", EasyAttendanceEvent.Type.CHECK_OUT, at);
    // then
    assertThat(in).isEqualTo("[가짜학원] 가나다 학생이 12월 26일 16시 05분에 학원에 도착했어요(등원).");
    assertThat(out).isEqualTo("자녀가 12월 26일 16시 05분에 수업을 마치고 학원을 나섰어요(하원).")
        .doesNotContainPattern("\\d{3}-?\\d{4}-?\\d{4}");
  }

  @Test
  @DisplayName("given 출결 구분 when 알림 가능 여부를 보면 then 등원·하원만")
  void supports() {
    // given / when / then
    assertThat(AttendanceNotice.supports("CHECK_IN")).isTrue();
    assertThat(AttendanceNotice.supports("CHECK_OUT")).isTrue();
    assertThat(AttendanceNotice.supports("ABSENT")).isFalse();
    assertThat(AttendanceNotice.supports("")).isFalse();
  }

  @Test
  @DisplayName("given 내 학원 등원 기록 when 화면을 열면 then 학원 권한을 확인하고 문구를 준다")
  void view() {
    // given
    var e = event(EasyAttendanceEvent.Type.CHECK_IN, false);
    when(events.findById(3L)).thenReturn(Optional.of(e));
    // when
    var v = notice.view(tutor, 3L);
    // then
    verify(access).requireAllowedBusiness(tutor, 7L);
    assertThat(v.typeLabel()).isEqualTo("등원");
    assertThat(v.text()).startsWith("[가짜학원] 가나다 학생이");
  }

  @Test
  @DisplayName("given 결석·정정된 기록·다른 학원 when 화면을 열면 then 막는다")
  void rejects() {
    // given
    var absent = event(EasyAttendanceEvent.Type.ABSENT, false);
    var old = event(EasyAttendanceEvent.Type.CHECK_OUT, true);
    when(events.findById(1L)).thenReturn(Optional.of(absent));
    when(events.findById(2L)).thenReturn(Optional.of(old));
    when(events.findById(9L)).thenReturn(Optional.empty());
    // when / then
    assertThatThrownBy(() -> notice.view(tutor, 1L)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> notice.view(tutor, 2L)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> notice.view(tutor, 9L)).isInstanceOf(AccessDeniedException.class);
    when(access.requireAllowedBusiness(any(), eq(7L))).thenThrow(new AccessDeniedException("연결되지 않은 사업체입니다."));
    assertThatThrownBy(() -> notice.view(tutor, 1L)).isInstanceOf(AccessDeniedException.class);
  }
}
