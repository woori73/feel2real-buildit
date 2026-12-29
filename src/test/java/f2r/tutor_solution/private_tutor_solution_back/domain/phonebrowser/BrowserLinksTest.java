package f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BrowserLinksTest {
  final BrowserLinks links = new BrowserLinks();

  @Test
  void givenAppConnected_whenCalling_thenSendsPortalFramingAndReturnsResult() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);

    // when
    var result = links.call(7, "read", Map.of(), Duration.ofSeconds(1));

    // then
    assertThat(app.methods()).containsExactly("read");
    assertThat(app.sent.getFirst().has("id")).isTrue();
    assertThat(result.path("title").asText()).isEqualTo("예시");
  }

  @Test
  void givenOnlyAnotherUsersApp_whenCalling_thenNotConnected() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);

    // when / then: 8번 사용자는 7번의 브라우저에 닿지 못한다
    assertThatThrownBy(() -> links.call(8, "read", Map.of(), Duration.ofSeconds(1)))
        .isInstanceOf(BrowserLinks.NotConnected.class);
    assertThat(app.sent).isEmpty();
  }

  @Test
  void givenSecondConnection_whenOpening_thenOldIsClosedAndClosingOldKeepsNew() {
    // given
    var first = new FakeBrowserApp().attach(links, 7);
    var second = new FakeBrowserApp().attach(links, 7);

    // when
    links.closed(7, first);

    // then
    assertThat(first.closed).isTrue();
    assertThat(links.online(7)).isTrue();
    links.call(7, "read", Map.of(), Duration.ofSeconds(1));
    assertThat(second.methods()).containsExactly("read");
  }

  @Test
  void givenAppAnswersError_whenCalling_thenRefusedWithReason() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    app.errors.put("read", "browser_closed");

    // when / then
    assertThatThrownBy(() -> links.call(7, "read", Map.of(), Duration.ofSeconds(1)))
        .isInstanceOf(BrowserLinks.Refused.class).hasMessage("browser_closed");
  }

  @Test
  void givenServerMoving_whenToldToMoveAway_thenEveryAppIsClosedSoItReconnects() {
    // given
    var first = new FakeBrowserApp().attach(links, 7);
    var second = new FakeBrowserApp().attach(links, 8);

    // when
    links.moveAway();

    // then
    assertThat(first.closed).isTrue();
    assertThat(second.closed).isTrue();
  }
}
