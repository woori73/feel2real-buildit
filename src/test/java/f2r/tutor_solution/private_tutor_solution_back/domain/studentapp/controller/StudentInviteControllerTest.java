package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.controller;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StudentInviteControllerTest {
  @Test
  void givenBrowser_whenItsLoginCannotCarryOver_thenOnlyIphoneAndKakaoKeepTheLink() {
    // given
    String android = "Mozilla/5.0 (Linux; Android 15) Chrome/140 Mobile Safari/537";
    // when / then
    assertThat(StudentInviteController.separateLogin("Mozilla/5.0 (iPhone; CPU iPhone OS 19_0) Safari/604")).isTrue();
    assertThat(StudentInviteController.separateLogin(android + " KAKAOTALK/11")).isTrue();
    assertThat(StudentInviteController.separateLogin(android)).isFalse();
    assertThat(StudentInviteController.separateLogin(null)).isFalse();
  }
}
