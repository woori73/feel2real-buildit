package f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BrowserSocketTest {
  @Test
  void givenOrigins_whenCheckingSameOrigin_thenOnlyTheServerHostPasses() {
    // given / when / then: 다른 사이트가 로그인 쿠키로 브라우저 연결을 여는 것을 막는다
    assertThat(BrowserSocket.sameOrigin("https://app.example.com", "app.example.com")).isTrue();
    assertThat(BrowserSocket.sameOrigin("https://evil.example.net", "app.example.com")).isFalse();
    assertThat(BrowserSocket.sameOrigin(null, "app.example.com")).isFalse();
    assertThat(BrowserSocket.sameOrigin("not a uri", "app.example.com")).isFalse();
  }
}
