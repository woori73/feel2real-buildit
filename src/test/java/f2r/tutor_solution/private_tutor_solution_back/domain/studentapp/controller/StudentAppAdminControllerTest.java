package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class StudentAppAdminControllerTest {

  @Test
  @DisplayName("given 학생부에서 고른 학생 when 보내기를 누르면 then 그 학생 한 명의 링크 주소만 준다")
  void inviteReturnsOneLink() {
    // given
    var invites = mock(StudentInvites.class);
    var principal = mock(AuthenticatedPrincipal.class);
    var draft = new StudentInvites.Draft(1L, null, List.of(50L), StudentInvites.Mode.REISSUE, new StudentInvites.Counts(1, 1, 0));
    when(invites.prepare(principal, 1L, null, List.of(50L), StudentInvites.Mode.REISSUE)).thenReturn(draft);
    when(invites.confirm(principal, draft)).thenReturn(new StudentInvites.Receipt("/dashboard/student-invites/b-1", 1, 0, "2036-12-23T00:00Z"));
    when(invites.card(principal, "b-1", false)).thenReturn(new StudentInvites.Card("학원", null, null, false, false,
        List.of(new StudentInvites.CardRow("가○", "REISSUED", "/s/key"))));
    var request = new MockHttpServletRequest();
    request.setScheme("https");
    request.setServerName("feel2real.co.kr");
    request.setServerPort(443);
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    try {
      // when
      var out = new StudentAppAdminController(null, null, null, invites).invite(principal, 1L, 50L);
      // then
      assertThat(out).containsOnlyKeys("url").containsEntry("url", "https://feel2real.co.kr/s/key");
    } finally {
      RequestContextHolder.resetRequestAttributes();
    }
  }
}
