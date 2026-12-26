package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.web.server.ResponseStatusException;

class PhoneViewTest {
  final AtomicLong now = new AtomicLong();
  final PhoneView view = new PhoneView(now::get);

  private static byte[] picture(int n) {
    return new byte[] {(byte) 0xff, (byte) 0xd8, (byte) n};
  }

  @Test
  void givenManyScreensWhenSeenThenOnlyTheLastOnesInOrderForThatPerson() {
    // given
    for (int i = 0; i < 8; i++) {
      view.add(1, picture(i), false);
      now.addAndGet(Duration.ofSeconds(2).toNanos());
    }
    // when
    var seen = view.seen(1);
    // then
    assertThat(seen.pictures()).hasSize(PhoneView.KEEP);
    assertThat(seen.pictures().getFirst()).isEqualTo(picture(2));
    assertThat(seen.secondsAgo()).containsExactly(12L, 10L, 8L, 6L, 4L, 2L);
    assertThat(view.seen(2)).isNull();
  }

  @Test
  void givenASmallChangeWhenAddedThenItReplacesTheLastScreen() {
    // given
    view.add(1, picture(1), false);
    view.add(1, picture(2), false);
    // when
    view.add(1, picture(3), true);
    // then
    assertThat(view.seen(1).pictures()).containsExactly(picture(1), picture(3));
  }

  @Test
  void givenSharedScreensWhenStoppedOrOldThenNothingIsLeft() {
    // given
    view.add(1, picture(1), false);
    view.add(2, picture(1), false);
    // when
    view.stop(1);
    now.addAndGet(PhoneView.LIFE.toNanos());
    // then
    assertThat(view.seen(1)).isNull();
    assertThat(view.seen(2)).isNull();
  }

  @Test
  void givenSomethingThatIsNotAPhotoWhenSentThenItIsRefused() {
    // given
    var principal = Mockito.mock(AuthenticatedPrincipal.class);
    var controller = new PhoneViewController(view);
    // when / then
    assertThatThrownBy(() -> controller.add(principal, "<html>".getBytes(), false)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> controller.add(principal, new byte[PhoneViewController.MAX_PICTURE + 1], false)).isInstanceOf(ResponseStatusException.class);
  }
}
