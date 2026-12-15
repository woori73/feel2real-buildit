package f2r.tutor_solution.private_tutor_solution_back.domain.user.kakao;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SocialLoginTtlTest {

  @Test
  @DisplayName("given 간편 로그인 when 유지 기간을 보면 then 1년이라 매번 다시 로그인하지 않는다")
  void keepsLoginForAYear() {
    // given
    long seconds = SocialLoginTtl.SECONDS;

    // when
    long days = Duration.ofSeconds(seconds).toDays();

    // then
    assertThat(days).isEqualTo(365);
  }
}
