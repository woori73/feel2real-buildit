package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

class AcademyStaffControllerTest {
  private static final String CODE = "a".repeat(43);
  private final AcademyStaff staff = mock(AcademyStaff.class);
  private final JwtTokenProvider tokens = mock(JwtTokenProvider.class);
  private final CookieUtil cookies = mock(CookieUtil.class);
  private final AcademyStaffController api = new AcademyStaffController(staff, mock(McpOAuth.class), tokens, cookies);

  @Test
  void given_로그인하지_않음_when_초대를_열면_then_학원_이름과_로그인_단추가_보이고_받기는_안_된다() {
    // given
    when(staff.offer(CODE, null)).thenReturn(new AcademyStaff.Offer(AcademyStaff.State.OPEN, "견본학원"));
    var model = new ExtendedModelMap();
    // when / then
    assertThat(api.open(null, CODE, new MockHttpServletResponse(), model)).isEqualTo("student/teacher_join");
    assertThat(model).containsEntry("academy", "견본학원").containsEntry("signedIn", false);
    assertThat(api.accept(null, CODE, new MockHttpServletResponse(), model)).isEqualTo("redirect:/t/" + CODE);
    verify(staff, never()).accept(any(), any());
  }

  @Test
  void given_학생_계정_when_연결하면_then_선생님_로그인으로_바꿔_앱으로_보낸다() {
    // given
    var member = new AuthenticatedPrincipal(5L, "m", "STUDENT", null);
    when(staff.accept(CODE, 5L)).thenReturn(Optional.of(mock(User.class)));
    when(tokens.issue(eq(5L), eq("m"), eq("TUTOR"), any(), eq(false), anyLong())).thenReturn("new");
    // when
    String view = api.accept(member, CODE, new MockHttpServletResponse(), new ExtendedModelMap());
    // then
    assertThat(view).isEqualTo("redirect:/teacher");
    verify(cookies).writeAccessToken(any(), eq("new"), anyLong());
  }

  @Test
  void given_초대받은_선생님_when_권한_화면을_열면_then_첫_화면으로_보낸다() {
    // given
    var teacher = new AuthenticatedPrincipal(7L, "t", "TUTOR", null);
    when(staff.menu(teacher)).thenReturn(new AcademyStaff.Menu(false, true, true));
    // when / then
    assertThat(api.page(teacher, new MockHttpServletResponse())).isEqualTo("redirect:/teacher");
  }
}
