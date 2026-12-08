package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.Cookie;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class CodiInviteAttributionFilterTest {
  CodiInviteService invites = mock(CodiInviteService.class);
  @SuppressWarnings("unchecked")
  ObjectProvider<CodiInviteService> provider = mock(ObjectProvider.class);
  CodiInviteAttributionFilter filter = new CodiInviteAttributionFilter(provider);

  @BeforeEach
  void setUp() { when(provider.getIfAvailable()).thenReturn(invites); }

  @AfterEach
  void clear() { SecurityContextHolder.clearContext(); }

  @Test
  @DisplayName("given 초대 쿠키와 로그인 when 요청하면 then 한 번 귀속을 시도하고 쿠키를 지운다")
  void attributesAndClears() throws Exception {
    // given
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(2L, "new", "TUTOR", "s"), null, List.of()));
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/codi");
    request.setCookies(new Cookie("f2r_codi_invite", "k7m2p9x4qa.1796702400"));
    MockHttpServletResponse response = new MockHttpServletResponse();
    // when
    filter.doFilter(request, response, new MockFilterChain());
    // then
    verify(invites).attribute(2L, "k7m2p9x4qa", LocalDateTime.of(2026, 12, 8, 13, 0));
    assertThat(response.getHeaders("Set-Cookie")).anySatisfy(c -> assertThat(c).startsWith("f2r_codi_invite=;").contains("Max-Age=0"));
  }

  @Test
  @DisplayName("given 서비스가 없는 웹 계층 테스트 when 초대 쿠키와 로그인 then 아무것도 하지 않는다")
  void noServiceNoop() throws Exception {
    // given
    when(provider.getIfAvailable()).thenReturn(null);
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
        new AuthenticatedPrincipal(2L, "new", "TUTOR", "s"), null, List.of()));
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/codi");
    request.setCookies(new Cookie("f2r_codi_invite", "k7m2p9x4qa.1796702400"));
    MockHttpServletResponse response = new MockHttpServletResponse();
    // when
    filter.doFilter(request, response, new MockFilterChain());
    // then
    verify(invites, never()).attribute(anyLong(), anyString(), any());
    assertThat(response.getHeaders("Set-Cookie")).isEmpty();
  }

  @Test
  @DisplayName("given 초대 쿠키만 있고 아직 로그인 전 when 요청하면 then 쿠키를 그대로 둔다")
  void waitsUntilSignedIn() throws Exception {
    // given
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/register");
    request.setCookies(new Cookie("f2r_codi_invite", "k7m2p9x4qa.1796702400"));
    MockHttpServletResponse response = new MockHttpServletResponse();
    // when
    filter.doFilter(request, response, new MockFilterChain());
    // then
    verify(invites, never()).attribute(anyLong(), anyString(), any());
    assertThat(response.getHeaders("Set-Cookie")).isEmpty();
  }
}
