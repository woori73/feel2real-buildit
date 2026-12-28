package f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialProvider;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

/** 카페 회원 제보(2026-12-29): 네이버로 처음 들어오면 흰 화면에 글자만 보였다. */
class NaverLoginFailurePageTest {

  @Test
  void givenLoginFailed_whenAnswered_thenShowsRetryButtonThatKeepsTheScreen() throws Exception {
    // given
    var request = new MockHttpServletRequest();
    request.setCookies(new Cookie("oauth_return_url", "%2Fcodi%2Fin"));
    var response = new MockHttpServletResponse();
    // when
    new NaverOAuth2LoginFailureHandler().onAuthenticationFailure(request, response, new OAuth2AuthenticationException("access_denied"));
    // then
    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(response.getContentType()).startsWith("text/html");
    assertThat(response.getContentAsString()).contains("한 번 더 로그인해", "href=\"/auth/naver/start?returnUrl=%2Fcodi%2Fin\"")
        .doesNotContain("provider", "access_denied");
  }

  @Test
  void givenStrangeReturnCookie_whenAnswered_thenIgnoresIt() throws Exception {
    for (String value : new String[] {"https%3A%2F%2Fevil.example", "%22%3E%3Cscript%3E", "%zz"}) {
      // given
      var request = new MockHttpServletRequest();
      request.setCookies(new Cookie("oauth_return_url", value));
      var response = new MockHttpServletResponse();
      // when
      NaverLoginFailurePage.write(request, response, 500);
      // then
      assertThat(response.getContentAsString()).contains("href=\"/auth/naver/start\"").doesNotContain("evil", "<script");
    }
  }

  @Test
  void givenFirstNaverLogin_whenResolved_thenJoinsAsMember() {
    // given: 연결된 적 없는 네이버 계정
    var social = mock(SocialAccountRepository.class);
    var joining = mock(NaverAccountProvisioningService.class);
    var created = User.builder().loginId("naver_new").password("x").name("네이버 회원").role(Role.STUDENT).build();
    when(social.findByProviderAndProviderUserId(SocialProvider.NAVER, "new")).thenReturn(Optional.empty());
    when(joining.provision(any(), eq(Role.STUDENT))).thenReturn(created);
    // when
    var user = new NaverAccountResolutionService(social, mock(UserRepository.class), joining)
        .resolveUser(new NaverProfileIdentity("new", null, null, null, null));
    // then
    assertThat(user).isSameAs(created);
  }
}
