package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiInviteService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

/** 학생 「친구 초대하기」: 학생 본인 초대 링크만, 개인정보 없이. */
class StudentCodiInviteTest {
  static final long BUSINESS = 1L, ME = 7L, CODE = 3L;
  StudentCodiService codi = mock(StudentCodiService.class);
  CodiInviteService invites = mock(CodiInviteService.class);
  StudentCodiInvite invite = new StudentCodiInvite(codi, invites);
  AuthenticatedPrincipal student = new AuthenticatedPrincipal(-ME, "app:" + CODE, "STUDENT_APP", null);
  StudentCodiProfile profile;

  @BeforeEach
  void setUp() {
    var code = new StudentAppCode(BUSINESS, ME, "h", "AB", 1L, LocalDateTime.now());
    var s = EasyStudent.builder().name("김하늘").school("가명중").grade((byte) 2).build();
    ReflectionTestUtils.setField(s, "studentId", ME);
    profile = new StudentCodiProfile(BUSINESS, ME, "anon1234abcd", LocalDateTime.now());
    when(codi.me(student)).thenReturn(new StudentCodiService.Me(code, s, profile));
  }

  @Test
  @DisplayName("given 동의한 학생 when 초대 링크를 열면 then 학생 로그인 번호(-학생 번호)로 만든 /i/{code}와 가입 수만 준다")
  void consentedStudentGetsOwnInviteLink() {
    // given
    profile.consent(StudentCodiProfile.SELF, LocalDateTime.now());
    when(invites.mine(-ME)).thenReturn(new CodiInviteService.MyInvite("k7m2p9x4qa", "/i/k7m2p9x4qa", 2));
    // when
    var out = invite.mine(student);
    // then
    assertThat(out).containsOnlyKeys("path", "joined").containsEntry("path", "/i/k7m2p9x4qa").containsEntry("joined", 2L);
    assertThat(out.toString()).doesNotContain("김하늘", "가명중", String.valueOf(ME) + ",");
    verify(invites).mine(-ME);
  }

  @Test
  @DisplayName("given 동의 전 학생 when 초대 링크를 열면 then 403이고 코드를 만들지 않는다")
  void notConsentedIsForbidden() {
    // when / then
    assertThatThrownBy(() -> invite.mine(student)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
    verify(invites, never()).mine(anyLong());
  }
}
