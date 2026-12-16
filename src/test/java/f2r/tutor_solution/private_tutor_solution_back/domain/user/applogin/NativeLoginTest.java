package f2r.tutor_solution.private_tutor_solution_back.domain.user.applogin;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.google.GoogleEnrollment;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.kakao.KakaoMembers;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

class NativeLoginTest {
  private final NativeLoginChecks checks = mock(NativeLoginChecks.class);
  private final GoogleEnrollment google = mock(GoogleEnrollment.class);
  @SuppressWarnings("unchecked")
  private final ObjectProvider<GoogleEnrollment> googleProvider = mock(ObjectProvider.class);
  private final KakaoMembers kakao = mock(KakaoMembers.class);
  private final JwtTokenProvider tokens = mock(JwtTokenProvider.class);
  private final CookieUtil cookies = mock(CookieUtil.class);
  private final AdminSessionValidator admins = mock(AdminSessionValidator.class);
  private final NativeLoginController controller =
      new NativeLoginController(checks, googleProvider, kakao, tokens, cookies, admins, "kakao-native");

  private User user(long id, Role role) {
    var user = mock(User.class);
    when(user.getUserId()).thenReturn(id);
    when(user.getLoginId()).thenReturn("u" + id);
    when(user.getRole()).thenReturn(role);
    return user;
  }

  @Test void givenLinkedGoogle_whenLogin_thenSameAccountAsWebForAYear() {
    // given
    when(googleProvider.getIfAvailable()).thenReturn(google);
    when(checks.google("id-token")).thenReturn(Optional.of(new NativeLoginChecks.GoogleUser("sub1", "a@b.c")));
    var linked = user(7L, Role.TUTOR);
    when(google.linked("sub1")).thenReturn(Optional.of(linked));
    when(tokens.issue(eq(7L), eq("u7"), eq("TUTOR"), isNull(), eq(false), anyLong())).thenReturn("tok");
    var res = new MockHttpServletResponse();
    // when
    var out = controller.login(new NativeLoginController.Input("google", "id-token"), res);
    // then
    assertThat(out.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(out.getBody()).containsEntry("next", "/codi");
    verify(cookies).writeAccessToken(res, "tok", AppLoginController.REMEMBER_SECONDS);
    verify(google, never()).finish(any(), any(), any());
  }

  @Test void givenNewGoogle_whenLogin_thenGeneralSignupLikeWebQuick() {
    // given
    when(googleProvider.getIfAvailable()).thenReturn(google);
    when(checks.google("t")).thenReturn(Optional.of(new NativeLoginChecks.GoogleUser("sub2", " New@B.c ")));
    when(google.linked("sub2")).thenReturn(Optional.empty());
    var created = user(9L, Role.STUDENT);
    when(google.finish(any(), any(), isNull())).thenReturn(created);
    when(tokens.issue(anyLong(), anyString(), anyString(), any(), anyBoolean(), anyLong())).thenReturn("tok");
    // when
    var out = controller.login(new NativeLoginController.Input("google", "t"), new MockHttpServletResponse());
    // then
    assertThat(out.getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(google).finish(argThat(id -> id.email().equals("new@b.c") && id.sub().equals("sub2")),
        argThat(f -> f.kind().equals("general")), isNull());
  }

  @Test void givenGoogleEmailOfExistingAccount_whenLogin_thenConflictMessageAndNoCookie() {
    // given
    when(googleProvider.getIfAvailable()).thenReturn(google);
    when(checks.google("t")).thenReturn(Optional.of(new NativeLoginChecks.GoogleUser("sub3", "a@b.c")));
    when(google.linked("sub3")).thenReturn(Optional.empty());
    when(google.finish(any(), any(), isNull())).thenThrow(new ResponseStatusException(HttpStatus.CONFLICT));
    // when
    var out = controller.login(new NativeLoginController.Input("google", "t"), new MockHttpServletResponse());
    // then
    assertThat(out.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(out.getBody()).containsEntry("message", NativeLoginController.EXISTING);
    verifyNoInteractions(cookies);
  }

  @Test void givenKakaoToken_whenLogin_thenKakaoMemberLikeWeb() {
    // given
    when(checks.kakao("kt")).thenReturn(Optional.of("12345"));
    var member = user(11L, Role.STUDENT);
    when(kakao.resolve("12345")).thenReturn(member);
    when(tokens.issue(anyLong(), anyString(), anyString(), any(), anyBoolean(), anyLong())).thenReturn("tok");
    // when
    var out = controller.login(new NativeLoginController.Input("kakao", "kt"), new MockHttpServletResponse());
    // then
    assertThat(out.getStatusCode()).isEqualTo(HttpStatus.OK);
    verify(kakao).resolve("12345");
  }

  @Test void givenBadToken_whenLogin_thenUnauthorizedNoCookie() {
    // given
    when(checks.kakao("bad")).thenReturn(Optional.empty());
    // when
    var out = controller.login(new NativeLoginController.Input("kakao", "bad"), new MockHttpServletResponse());
    // then
    assertThat(out.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    verifyNoInteractions(cookies);
  }

  @Test void givenConfig_whenRead_thenPublicIdsOnly() {
    // given
    when(checks.googleClientId()).thenReturn("web-client");
    // when
    var body = controller.config().getBody();
    // then
    assertThat(body).containsEntry("google", "web-client").containsEntry("kakao", "kakao-native").hasSize(2);
  }

  @Test void givenGoogleTokenInfo_whenCheck_thenOnlyOurVerifiedUnexpired() throws Exception {
    // given
    var json = new ObjectMapper();
    var good = json.readTree("{\"aud\":\"web\",\"iss\":\"https://accounts.google.com\",\"sub\":\"s\",\"email\":\"a@b.c\",\"email_verified\":\"true\",\"exp\":\"2000\"}");
    var otherApp = json.readTree("{\"aud\":\"other\",\"iss\":\"accounts.google.com\",\"sub\":\"s\",\"email\":\"a@b.c\",\"email_verified\":\"true\",\"exp\":\"2000\"}");
    var unverified = json.readTree("{\"aud\":\"web\",\"iss\":\"accounts.google.com\",\"sub\":\"s\",\"email\":\"a@b.c\",\"email_verified\":\"false\",\"exp\":\"2000\"}");
    // when / then
    assertThat(NativeLoginChecks.googleUser(good, "web", 1000)).contains(new NativeLoginChecks.GoogleUser("s", "a@b.c"));
    assertThat(NativeLoginChecks.googleUser(good, "web", 3000)).isEmpty();
    assertThat(NativeLoginChecks.googleUser(otherApp, "web", 1000)).isEmpty();
    assertThat(NativeLoginChecks.googleUser(unverified, "web", 1000)).isEmpty();
  }

  @Test void givenKakaoMe_whenCheck_thenNumericIdOnly() throws Exception {
    // given
    var json = new ObjectMapper();
    // when / then
    assertThat(NativeLoginChecks.kakaoSubject(json.readTree("{\"id\":4567}"))).contains("4567");
    assertThat(NativeLoginChecks.kakaoSubject(json.readTree("{\"id\":\"x\"}"))).isEmpty();
  }
}
