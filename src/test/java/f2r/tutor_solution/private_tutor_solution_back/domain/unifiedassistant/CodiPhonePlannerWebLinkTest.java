package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodiPhonePlannerWebLinkTest {

  @Test
  void given_도우미_두뇌_when_시스템_글을_보면_then_AWS_GitHub_목표_화면_주소를_바로_열도록_안내한다() {
    // given
    String system = CodiPhonePlanner.PORTAL_SYSTEM;
    // when
    boolean hasAws = system.contains("https://console.aws.amazon.com/ec2globalview/home#Resources");
    boolean hasGithub = system.contains("https://github.com/소유자/저장소/pulls");
    // then
    assertThat(hasAws).isTrue();
    assertThat(hasGithub).isTrue();
    assertThat(system).contains("phone_open_link로 바로 엽니다");
    assertThat(system).contains("https://github.com/search?q=이름&type=repositories");
  }
}
