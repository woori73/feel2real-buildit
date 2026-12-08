package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;

class CodiInviteControllerTest {
  CodiInviteService invites = mock(CodiInviteService.class);
  CodiAppAccess access = mock(CodiAppAccess.class);
  Clock clock = Clock.fixed(Instant.parse("2026-12-08T04:00:00Z"), ZoneId.of("Asia/Seoul"));
  CodiInviteController controller = new CodiInviteController(invites, access, clock);

  @Test
  @DisplayName("given 있는 초대 코드 when /i/{code}로 들어오면 then 코디 소개 화면으로 보내고 코드·누른 시각을 30일 쿠키에 둔다")
  void knownCodeSetsCookie() {
    // given
    when(invites.exists("k7m2p9x4qa")).thenReturn(true);
    // when
    var response = controller.open("k7m2p9x4qa", new MockHttpServletRequest());
    // then
    assertThat(response.getStatusCode().value()).isEqualTo(302);
    assertThat(response.getHeaders().getFirst(HttpHeaders.LOCATION)).isEqualTo("/?from=codi-invite");
    assertThat(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE))
        .startsWith("f2r_codi_invite=k7m2p9x4qa.1796702400;")
        .contains("Max-Age=2592000").contains("HttpOnly").contains("SameSite=Lax");
  }

  @Test
  @DisplayName("given 없는 코드 when /i/{code}로 들어오면 then 쿠키 없이 소개 화면으로만 보낸다")
  void unknownCodeNoCookie() {
    // given
    when(invites.exists("zzzzzzzzzz")).thenReturn(false);
    // when
    var response = controller.open("zzzzzzzzzz", new MockHttpServletRequest());
    // then
    assertThat(response.getHeaders().getFirst(HttpHeaders.LOCATION)).isEqualTo("/?from=codi-invite");
    assertThat(response.getHeaders().get(HttpHeaders.SET_COOKIE)).isNull();
  }

  @Test
  @DisplayName("given 원장 when 초대 화면 API를 부르면 then 링크 경로와 가입 수만 준다")
  void mineReturnsPathAndCount() {
    // given
    AuthenticatedPrincipal owner = new AuthenticatedPrincipal(1L, "owner", "TUTOR", "s");
    when(invites.mine(1L)).thenReturn(new CodiInviteService.MyInvite("k7m2p9x4qa", "/i/k7m2p9x4qa", 3));
    // when
    var body = controller.mine(owner).getBody();
    // then
    assertThat(body).isEqualTo(new CodiInviteController.InviteView("/i/k7m2p9x4qa", 3));
  }
}
