package f2r.tutor_solution.private_tutor_solution_back.domain.user.applogin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.ui.ExtendedModelMap;

class AppLoginTest {
  private final AppLoginCodes codes = new AppLoginCodes();
  private final UserRepository users = mock(UserRepository.class);
  private final JwtTokenProvider tokens = mock(JwtTokenProvider.class);
  private final CookieUtil cookies = mock(CookieUtil.class);
  private final AdminSessionValidator admins = mock(AdminSessionValidator.class);
  private final AppLoginController controller = new AppLoginController(codes, users, tokens, cookies, admins);

  @Test
  @DisplayName("given 코드 when 두 번 쓰면 then 처음만 사용자, 두 번째는 빈 값")
  void codeIsSingleUse() {
    // given
    String code = codes.issue(7L);
    // when
    var first = codes.consume(code);
    var second = codes.consume(code);
    // then
    assertThat(first).contains(7L);
    assertThat(second).isEmpty();
    assertThat(code).matches("[A-Za-z0-9_-]{40,}");
  }

  @Test
  @DisplayName("given 3분 지난 코드 when 쓰면 then 빈 값")
  void codeExpires() {
    // given
    var clock = new java.util.concurrent.atomic.AtomicReference<>(Instant.parse("2026-12-16T00:00:00Z"));
    var timed = new AppLoginCodes(new SecureRandom(), new Clock() {
      public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
      public Clock withZone(java.time.ZoneId z) { return this; }
      public Instant instant() { return clock.get(); }
    });
    String code = timed.issue(7L);
    // when
    clock.set(clock.get().plusSeconds(AppLoginCodes.TTL_SECONDS + 1));
    // then
    assertThat(timed.consume(code)).isEmpty();
  }

  @Test
  @DisplayName("given 크롬에서 로그인한 사용자 when finish then 코디 앱을 여는 intent 주소를 준다")
  void finishGivesIntent() {
    // given
    var model = new ExtendedModelMap();
    var res = new MockHttpServletResponse();
    // when
    String view = controller.finish(new AuthenticatedPrincipal(7L, "u", "TUTOR", null), "1", model, res);
    // then
    assertThat(view).isEqualTo("auth/app-login-finish");
    assertThat((String) model.get("intentUrl")).startsWith("intent://login?code=").endsWith("package=kr.co.feel2real.codi;end");
    assertThat(res.getHeader("Set-Cookie")).contains(AppLoginController.MARK_COOKIE).contains("Max-Age=0");
  }

  @Test
  @DisplayName("given 로그인 안 한 사람 when finish then 첫 화면으로")
  void finishWithoutLogin() {
    // given / when
    String view = controller.finish(null, "", new ExtendedModelMap(), new MockHttpServletResponse());
    // then
    assertThat(view).isEqualTo("redirect:/");
  }

  @Test
  @DisplayName("given 받은 코드 when 앱이 exchange then 1년 로그인 쿠키를 주고 코디로 간다")
  void exchangeLogsInForAYear() {
    // given
    var user = mock(User.class);
    when(user.getUserId()).thenReturn(7L);
    when(user.getLoginId()).thenReturn("g_x");
    when(user.getRole()).thenReturn(Role.TUTOR);
    when(users.findById(7L)).thenReturn(Optional.of(user));
    when(tokens.issue(eq(7L), eq("g_x"), eq("TUTOR"), eq(null), eq(false), anyLong())).thenReturn("tok");
    String code = codes.issue(7L);
    var res = new MockHttpServletResponse();
    // when
    String view = controller.exchange(code, "", res);
    // then
    assertThat(view).isEqualTo("redirect:/codi");
    verify(cookies).writeAccessToken(res, "tok", AppLoginController.REMEMBER_SECONDS);
  }

  @Test
  @DisplayName("given 틀린 코드 when exchange then 쿠키 없이 코디로")
  void exchangeRejectsBadCode() {
    // given / when
    String view = controller.exchange("nope", "", new MockHttpServletResponse());
    // then
    assertThat(view).isEqualTo("redirect:/codi");
    verify(cookies, never()).writeAccessToken(org.mockito.ArgumentMatchers.any(), anyString(), anyLong());
  }

  @Test
  @DisplayName("given 표시 쿠키와 로그인 쿠키 when 로그인 뒤 어느 화면이든 then finish로 보낸다, 로그인 전·쿠키 없음·로그인 중간 화면은 그대로")
  void returnFilter() throws Exception {
    // given
    var filter = new AppLoginReturnFilter("tok");
    var mark = new jakarta.servlet.http.Cookie(AppLoginController.MARK_COOKIE, "1");
    var token = new jakarta.servlet.http.Cookie("tok", "jwt");
    var home = new MockHttpServletRequest("GET", "/");
    home.setCookies(mark, token);
    var codi = new MockHttpServletRequest("GET", "/codi");
    codi.setCookies(mark, token);
    var notYet = new MockHttpServletRequest("GET", "/");
    notYet.setCookies(mark);
    var midway = new MockHttpServletRequest("GET", "/auth/google/complete");
    midway.setCookies(mark, token);
    var plain = new MockHttpServletRequest("GET", "/");
    plain.setCookies(token);
    var r = new MockHttpServletResponse[] {new MockHttpServletResponse(), new MockHttpServletResponse(),
        new MockHttpServletResponse(), new MockHttpServletResponse(), new MockHttpServletResponse()};
    // when
    filter.doFilter(home, r[0], new MockFilterChain());
    filter.doFilter(codi, r[1], new MockFilterChain());
    filter.doFilter(notYet, r[2], new MockFilterChain());
    filter.doFilter(midway, r[3], new MockFilterChain());
    filter.doFilter(plain, r[4], new MockFilterChain());
    // then
    assertThat(r[0].getRedirectedUrl()).isEqualTo("/auth/app-login/finish");
    assertThat(r[1].getRedirectedUrl()).isEqualTo("/auth/app-login/finish");
    assertThat(r[2].getRedirectedUrl()).isNull();
    assertThat(r[3].getRedirectedUrl()).isNull();
    assertThat(r[4].getRedirectedUrl()).isNull();
  }

  @Test
  @DisplayName("given 새 코디 앱 사용자 에이전트 when 확인 then 앱 간편 로그인, 일반 브라우저는 아님")
  void detectsApp() {
    // given / when / then
    assertThat(AppLoginView.isApp("Mozilla/5.0 (Linux; Android 14) wv CodiApp/login1")).isTrue();
    assertThat(AppLoginView.isApp("Mozilla/5.0 Chrome/131")).isFalse();
    assertThat(AppLoginView.isApp(null)).isFalse();
  }

  @Test
  @DisplayName("given 이상한 via when start then 구글로 시작하고 표시 쿠키(10분)를 단다")
  void startDefaultsToGoogle() {
    // given
    var model = new ExtendedModelMap();
    var res = new MockHttpServletResponse();
    // when
    String view = controller.start("evil", "", model, res);
    // then
    assertThat(view).isEqualTo("auth/app-login-start");
    assertThat(model.get("via")).isEqualTo("google");
    assertThat(res.getHeader("Set-Cookie")).contains("Max-Age=600").contains("HttpOnly");
    // 크롬에 남은 다른 계정(운영자) 로그인은 지워 「연결」이 아니라 고른 계정 로그인이 되게 한다.
    verify(cookies).clearAccessToken(res);
  }

  @Test
  @DisplayName("given 회원 앱 when 브라우저에서 네이버 로그인을 마치면 then 코디가 아니라 회원 앱과 회원 첫 화면으로 돌아간다")
  void memberAppReturnsToItself() throws Exception {
    // given
    var model = new ExtendedModelMap();
    var started = new MockHttpServletResponse();
    controller.start("naver", "newstart", model, started);
    var back = new MockHttpServletRequest("GET", "/");
    back.setCookies(new jakarta.servlet.http.Cookie(AppLoginController.MARK_COOKIE, "newstart"), new jakarta.servlet.http.Cookie("tok", "jwt"));
    var filtered = new MockHttpServletResponse();
    // when
    new AppLoginReturnFilter("tok").doFilter(back, filtered, new MockFilterChain());
    controller.finish(new AuthenticatedPrincipal(7L, "u", "STUDENT", null), "newstart", model, new MockHttpServletResponse());
    // then
    assertThat(started.getHeader("Set-Cookie")).contains("f2r_app_login=newstart");
    assertThat(filtered.getRedirectedUrl()).isEqualTo("/auth/app-login/finish");
    assertThat((String) model.get("intentUrl")).startsWith("intent://login?code=").endsWith("scheme=f2rnewstart;package=kr.co.feel2real.newstart;end");
    assertThat(controller.exchange("nope", "newstart", new MockHttpServletResponse())).isEqualTo("redirect:/codi/in?app=1");
  }
}
