package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

class CodiInviteControllerTest {
  CodiInviteService invites = mock(CodiInviteService.class);
  CodiAppAccess access = mock(CodiAppAccess.class);
  Clock clock = Clock.fixed(Instant.parse("2026-12-08T04:00:00Z"), ZoneId.of("Asia/Seoul"));
  CodiInviteCookie cookies = new CodiInviteCookie("test-secret-only-for-unit-tests-32bytes!");
  CodiInviteController controller = new CodiInviteController(invites, access, cookies, clock);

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
    String header = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
    assertThat(header).startsWith("f2r_codi_invite=k7m2p9x4qa.1796702400.")
        .contains("Max-Age=2592000").contains("HttpOnly").contains("SameSite=Lax");
    String value = header.substring("f2r_codi_invite=".length(), header.indexOf(';'));
    assertThat(cookies.read(value)).hasValueSatisfying(c -> assertThat(c.code()).isEqualTo("k7m2p9x4qa"));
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

  @Test
  @DisplayName("① given 학원 없이 초대로 들어온 개인 비서(업무 공간 0) when 초대 화면 API를 부르면 then 자기 초대 링크를 받는다")
  void personalAssistantGetsOwnInviteLink() {
    // given
    AuthenticatedPrincipal parent = new AuthenticatedPrincipal(54L, "parent-user", "TUTOR");
    var academy = mock(AcademyAssistantAdapter.class);
    when(academy.codiOwnerAcademyId(parent)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));
    var realAccess = new CodiAppAccess(academy, userId -> userId == 54L, Set.of(), Set.of());
    when(invites.mine(54L)).thenReturn(new CodiInviteService.MyInvite("p3n8q2w7ka", "/i/p3n8q2w7ka", 0));
    var personal = new CodiInviteController(invites, realAccess, cookies, clock);
    // when
    var response = personal.mine(parent);
    // then
    assertThat(realAccess.workspace(parent)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(response.getBody()).isEqualTo(new CodiInviteController.InviteView("/i/p3n8q2w7ka", 0));
  }

  @Test
  @DisplayName("④ given 개인 비서 끄기 스위치 when 개인 비서가 초대 화면 API를 부르면 then 403(준비 중)이고 링크를 만들지 않는다")
  void personalSwitchOffDeniesInvite() {
    // given
    AuthenticatedPrincipal parent = new AuthenticatedPrincipal(54L, "parent-user", "TUTOR");
    var academy = mock(AcademyAssistantAdapter.class);
    when(academy.codiOwnerAcademyId(parent)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));
    var off = new CodiAppAccess(academy, userId -> true, Set.of(), Set.of(), false, Set.of());
    var controller = new CodiInviteController(invites, off, cookies, clock);
    // when / then
    assertThatThrownBy(() -> controller.mine(parent)).isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(invites);
  }
}
