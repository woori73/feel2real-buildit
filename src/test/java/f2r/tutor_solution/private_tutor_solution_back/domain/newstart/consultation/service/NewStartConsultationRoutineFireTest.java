package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class NewStartConsultationRoutineFireTest {
  static final String URL = "https://api.anthropic.com/v1/claude_code/routines/trig_01Abc/fire";
  final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-17T09:00:00Z"));
  final InstantSource clock = () -> now.get();
  final List<String> bodies = new CopyOnWriteArrayList<>();

  NewStartConsultationRoutineFire fire(String url, String token) {
    return new NewStartConsultationRoutineFire(url, token, (u, t, b) -> { bodies.add(b); return 200; }, clock);
  }

  @Test
  void givenUrlAndToken_whenFire_thenMaskedOneLineSent() throws Exception {
    // given
    var fire = fire(URL, "tok");
    // when
    fire.fire(12, "아이가 고2인데 010-1234-5678로 연락 주세요");
    Thread.sleep(300);
    // then
    assertThat(bodies).hasSize(1);
    assertThat(bodies.getFirst()).contains("상담 12번").doesNotContain("1234-5678");
  }

  @Test
  void givenMissingOrWrongConfig_whenFire_thenNothingSent() throws Exception {
    // given / when
    fire("", "tok").fire(1, "질문");
    fire(URL, "").fire(1, "질문");
    fire("https://example.com/fire", "tok").fire(1, "질문");
    Thread.sleep(200);
    // then
    assertThat(bodies).isEmpty();
  }

  @Test
  void givenFiresWithinGapAndHour_whenReserve_thenGapAndHourlyLimitKept() {
    // given
    var fire = fire(URL, "tok");
    // when / then
    assertThat(fire.reserve()).isTrue();
    assertThat(fire.reserve()).isFalse();
    for (int i = 1; i < NewStartConsultationRoutineFire.HOURLY_LIMIT; i++) {
      now.set(now.get().plus(Duration.ofMinutes(1)));
      assertThat(fire.reserve()).isTrue();
    }
    now.set(now.get().plus(Duration.ofMinutes(1)));
    assertThat(fire.reserve()).isFalse();
    now.set(now.get().plus(Duration.ofHours(1)));
    assertThat(fire.reserve()).isTrue();
  }
}
