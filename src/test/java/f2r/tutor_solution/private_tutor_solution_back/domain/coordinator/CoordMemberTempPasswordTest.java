package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.TemporaryPasswordService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("CoordMemberTempPassword — 코디 도구 임시 비밀번호 메일 발송 초안·실행")
class CoordMemberTempPasswordTest {

  private static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "admin", "ADMIN");
  private UserRepository users;
  private TemporaryPasswordService service;
  private CoordMemberTempPassword tool;

  @BeforeEach
  void setUp() {
    users = mock(UserRepository.class);
    service = mock(TemporaryPasswordService.class);
    tool = new CoordMemberTempPassword(users, service);
  }

  private User member(String loginId, String email, Role role) {
    User u = User.builder().loginId(loginId).password("old").name("n").nickname("닉").email(email).role(role).build();
    ReflectionTestUtils.setField(u, "userId", 10L);
    when(users.findByLoginId(loginId)).thenReturn(Optional.of(u));
    return u;
  }

  @Test
  void givenNoRegisteredEmail_whenPrepare_thenDefaultsToNaverAddressMaskedInTitle() {
    // given
    member("sample01", null, Role.STUDENT);
    // when
    var d = tool.prepare(ADMIN, " sample01 ", null);
    // then
    assertThat(d.kind()).isEqualTo(CoordMemberTempPassword.KIND);
    assertThat(d.plan()).containsEntry("recipient", "sample01@naver.com").containsEntry("userId", 10L)
        .containsEntry("sentTo", "sa******@naver.com").containsEntry("registeredEmail", false);
    assertThat(d.aiTitle()).contains("sample01").contains("sa******@naver.com").doesNotContain("sample01@naver.com");
  }

  @Test
  void givenRegisteredEmail_whenPrepare_thenNoRecipientStoredAndRegisteredAddressMasked() {
    // given
    member("sample01", "member@example.com", Role.STUDENT);
    // when
    var d = tool.prepare(ADMIN, "sample01", "other@naver.com");
    // then
    assertThat(d.plan()).doesNotContainKey("recipient").containsEntry("sentTo", "me****@example.com");
  }

  @Test
  void givenTutorOrAdminTargetOrUnknownId_whenPrepare_thenRejected() {
    // given
    member("boss", null, Role.ADMIN);
    // when / then
    assertThatThrownBy(() -> tool.prepare(new AuthenticatedPrincipal(2L, "t", "TUTOR"), "boss", null))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> tool.prepare(ADMIN, "boss", null)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> tool.prepare(ADMIN, "nobody", null)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> tool.prepare(ADMIN, "", null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenPlan_whenExecute_thenCallsAdminIssueWithRecipientAndReturnsMaskedOnly() {
    // given
    var plan = JsonMapper.builder().build().readTree("{\"userId\":10,\"recipient\":\"sample01@naver.com\"}");
    when(service.issueByAdmin(eq(ADMIN), eq(10L), eq("sample01@naver.com")))
        .thenReturn(new TemporaryPasswordService.AdminIssueResult(10L, "sample01", "닉", true, "sa******@naver.com"));
    // when
    var r = tool.execute(ADMIN, plan);
    // then
    verify(service).issueByAdmin(ADMIN, 10L, "sample01@naver.com");
    assertThat(r).containsEntry("sentTo", "sa******@naver.com").containsEntry("loginId", "sample01");
    assertThat(r.toString()).doesNotContain("sample01@naver.com");
  }

  @Test
  void givenTutor_whenExecute_thenNothingSent() {
    // given
    var plan = JsonMapper.builder().build().readTree("{\"userId\":10}");
    // when / then
    assertThatThrownBy(() -> tool.execute(new AuthenticatedPrincipal(2L, "t", "TUTOR"), plan))
        .isInstanceOf(AccessDeniedException.class);
    verifyNoInteractions(service);
  }
}
