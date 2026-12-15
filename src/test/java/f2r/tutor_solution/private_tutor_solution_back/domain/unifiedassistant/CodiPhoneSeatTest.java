package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.Cookie;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class CodiPhoneSeatTest {
  private final CodiPhoneSeat seat = new CodiPhoneSeat("test-secret-test-secret-test-secret");
  private final AcademyAssistantAdapter academy = mock(AcademyAssistantAdapter.class);

  @AfterEach void clear() { RequestContextHolder.resetRequestAttributes(); }

  private MockHttpServletResponse bind(MockHttpServletRequest request) {
    var response = new MockHttpServletResponse();
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response));
    return response;
  }

  private CodiAppAccess open() {
    return new CodiAppAccess(academy, id -> false, Set.of(), Set.of()).openPerPhone(true, seat);
  }

  @Test void givenEmptyPhone_whenAllows_thenTakesSeatWithCookie() {
    // given
    var request = new MockHttpServletRequest();
    var response = new MockHttpServletResponse();
    // when
    boolean ok = seat.allows(7L, request, response);
    // then
    assertThat(ok).isTrue();
    assertThat(response.getHeader("Set-Cookie")).startsWith("codi_seat=7.").contains("Max-Age=31536000").contains("HttpOnly");
  }

  @Test void givenSeatOfOtherAccount_whenAllows_thenRefuses() {
    // given
    var request = new MockHttpServletRequest();
    request.setCookies(new Cookie(CodiPhoneSeat.COOKIE, seat.value(7L)));
    // when / then
    assertThat(seat.allows(8L, request, new MockHttpServletResponse())).isFalse();
    assertThat(seat.allows(7L, request, new MockHttpServletResponse())).isTrue();
  }

  @Test void givenForgedSeat_whenRead_thenIgnored() {
    // given
    String forged = "8." + seat.value(7L).substring(2);
    // when / then
    assertThat(seat.read(forged)).isNull();
    assertThat(seat.read("garbage")).isNull();
  }

  @Test void givenNotListedTutor_whenOpenPerPhone_thenPersonalAssistantOpens() {
    // given
    bind(new MockHttpServletRequest());
    var tutor = new AuthenticatedPrincipal(9L, "t", "TUTOR");
    // when / then
    assertThat(open().workspace(tutor)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(new CodiAppAccess(academy, id -> false, Set.of(), Set.of()).workspace(tutor)).isNull();
  }

  @Test void givenPhoneTakenByOther_whenSecondTutorOpens_thenClosedWithNotice() {
    // given
    var request = new MockHttpServletRequest();
    request.setCookies(new Cookie(CodiPhoneSeat.COOKIE, seat.value(9L)));
    bind(request);
    var other = new AuthenticatedPrincipal(10L, "t2", "TUTOR");
    var access = open();
    // when / then
    assertThat(access.workspace(other)).isNull();
    assertThat(access.seatTakenByOther(other)).isTrue();
  }

  @Test void givenOperator_whenPhoneTakenByOther_thenStillOpens() {
    // given
    var request = new MockHttpServletRequest();
    request.setCookies(new Cookie(CodiPhoneSeat.COOKIE, seat.value(9L)));
    var response = bind(request);
    var admin = new AuthenticatedPrincipal(1L, "a", "ADMIN");
    var listedOperator = new AuthenticatedPrincipal(11L, "o", "TUTOR");
    var access = open().operators(Set.of(11L));
    // when / then
    assertThat(access.workspace(admin)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.workspace(listedOperator)).isEqualTo(CodiAppAccess.PERSONAL);
    assertThat(access.seatTakenByOther(admin)).isFalse();
    assertThat(response.getHeader("Set-Cookie")).isNull();
  }
}
