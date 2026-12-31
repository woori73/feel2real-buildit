package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppPrincipals;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** 재원생 앱: 답 없이 시간이 끝난 개인 배정 응시를 다시 열거나 자동 제출하면 0점 채점 대신 410 + 안내. */
class StudentAppExpiredAttemptTest {

  private final StudentExamAppService app = mock(StudentExamAppService.class);
  private final StudentAppController controller = new StudentAppController(null, app, null, null, null, null, null, null);
  private final AuthenticatedPrincipal p = new AuthenticatedPrincipal(-7L, "app:3", StudentAppPrincipals.ROLE, null);

  @Test
  @DisplayName("given 7543분 뒤 다시 연 빈 응시 when 이어 풀기(resume)를 부르면 then 410 안내이고 응시 화면은 열지 않는다")
  void resume_expiredEmpty_is410() {
    // given
    when(app.closeExpiredAttempt(p, 60L)).thenReturn(TestPrepService.CLOSED_ABANDONED);
    // when / then
    assertThatThrownBy(() -> controller.resume(p, 60L)).isInstanceOf(StudentAppController.AttemptExpiredException.class);
    verify(app, never()).resume(any(), any());
  }

  @Test
  @DisplayName("given 빈 응시 when 화면 타이머가 0초에 자동 제출하면 then 410이고 채점·기록을 하지 않는다")
  void submit_expiredEmpty_is410() {
    // given
    when(app.closeExpiredAttempt(p, 60L)).thenReturn(TestPrepService.CLOSED_ABANDONED);
    // when / then
    assertThatThrownBy(() -> controller.submit(p, 60L, null)).isInstanceOf(StudentAppController.AttemptExpiredException.class);
    verify(app, never()).submit(any(), any(), any());
  }

  @Test
  @DisplayName("given 저장된 답으로 마감 시각 채점된 응시 when 이어 풀기를 부르면 then 그대로 열어(제출됨 → 화면이 해설로 이동) 준다")
  void resume_gradedAtDeadline_opens() {
    // given
    when(app.closeExpiredAttempt(p, 61L)).thenReturn(TestPrepService.CLOSED_GRADED);
    // when
    controller.resume(p, 61L);
    // then
    verify(app).resume(p, 61L);
  }

  @Test
  @DisplayName("given 만료 예외 when 처리하면 then 410과 학생에게 보일 안내 문구를 본문에 담는다")
  void expiredHandler_410WithMessage() {
    // given
    var e = new StudentAppController.AttemptExpiredException();
    // when
    var res = controller.expired(e);
    // then
    assertThat(res.getStatusCode()).isEqualTo(HttpStatus.GONE);
    assertThat(res.getBody()).containsEntry("message", StudentExamAppService.EXPIRED_MESSAGE);
  }
}
