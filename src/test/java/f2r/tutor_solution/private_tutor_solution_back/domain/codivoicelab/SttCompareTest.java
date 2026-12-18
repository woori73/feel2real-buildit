package f2r.tutor_solution.private_tutor_solution_back.domain.codivoicelab;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SttCompareTest {
  /** 시험용 엔진: 글을 돌려주거나 실패를 던진다. */
  private record Fake(String id, boolean available, String text, RuntimeException failure, CountDownLatch gate,
      AtomicInteger calls) implements SttEngine {
    Fake(String id, boolean available, String text, RuntimeException failure) {
      this(id, available, text, failure, null, new AtomicInteger());
    }

    @Override public String model() { return id + "-model"; }

    @Override
    public String transcribe(byte[] audio, String mediaType) throws InterruptedException {
      calls.incrementAndGet();
      if (gate != null) {
        gate.countDown();
        gate.await(5, TimeUnit.SECONDS); // 모든 엔진이 동시에 들어와야 풀린다
      }
      if (failure != null) throw failure;
      return text;
    }
  }

  private static SttCompare compare(List<SttEngine> engines) {
    return new SttCompare(engines, Executors.newVirtualThreadPerTaskExecutor(), System::nanoTime, new Random(1));
  }

  @Test
  void given_한엔진이_실패_when_비교하면_then_나머지는_글이_나오고_실패는_분류만_나온다() {
    // given
    var ok = new Fake("openai", true, "안녕하세요", null);
    var bad = new Fake("gemini-smart", true, null, new SttEngine.SttFailure("http_500"));

    // when
    var results = compare(List.of(ok, bad)).compare(new byte[] {1}, "audio/webm");

    // then
    assertThat(results).hasSize(2);
    var good = results.stream().filter(r -> r.engine().equals("openai")).findFirst().orElseThrow();
    assertThat(good.status()).isEqualTo("ok");
    assertThat(good.text()).isEqualTo("안녕하세요");
    assertThat(good.seconds()).isNotNull();
    var failed = results.stream().filter(r -> r.engine().equals("gemini-smart")).findFirst().orElseThrow();
    assertThat(failed.status()).isEqualTo("error");
    assertThat(failed.error()).isEqualTo("http_500");
    assertThat(failed.text()).isEmpty();
  }

  @Test
  void given_열쇠없는_엔진_when_비교하면_then_부르지_않고_skipped로_맨뒤에_둔다() {
    // given
    var ready = new Fake("current", true, "글", null);
    var missing = new Fake("gemini-verbatim", false, "x", null);

    // when
    var results = compare(List.of(missing, ready)).compare(new byte[] {1}, "audio/webm");

    // then
    assertThat(missing.calls().get()).isZero();
    assertThat(results.get(0).engine()).isEqualTo("current");
    assertThat(results.get(0).label()).isEqualTo("엔진 A");
    assertThat(results.get(1).status()).isEqualTo("skipped");
    assertThat(results.get(1).error()).isEqualTo("no_key");
  }

  @Test
  void given_엔진_셋_when_비교하면_then_동시에_부르고_가린이름을_A부터_붙인다() {
    // given: 셋이 모두 들어와야 풀리는 문 — 차례로 부르면 5초씩 기다린다
    var gate = new CountDownLatch(3);
    var engines = List.<SttEngine>of(new Fake("a", true, "1", null, gate, new AtomicInteger()),
        new Fake("b", true, "2", null, gate, new AtomicInteger()), new Fake("c", true, "3", null, gate, new AtomicInteger()));

    // when
    long started = System.nanoTime();
    var results = compare(engines).compare(new byte[] {1}, "audio/webm");
    long ms = (System.nanoTime() - started) / 1_000_000;

    // then
    assertThat(ms).isLessThan(4000);
    assertThat(results).extracting(SttCompare.Result::label).containsExactly("엔진 A", "엔진 B", "엔진 C");
    assertThat(results).extracting(SttCompare.Result::engine).containsExactlyInAnyOrder("a", "b", "c");
  }

  @Test
  void given_예상못한_예외_when_비교하면_then_예외이름으로_분류한다() {
    // given
    var boom = new Fake("x", true, null, new IllegalStateException("secret"));

    // when
    var result = compare(List.of(boom)).compare(new byte[] {1}, "audio/webm").get(0);

    // then
    assertThat(result.error()).isEqualTo("IllegalStateException");
  }

  @Test
  void given_엔진목록_when_id와_가용수를_보면_then_열쇠있는것만_센다() {
    // given
    var compare = compare(List.of(new Fake("a", true, "", null), new Fake("b", false, "", null)));

    // when / then
    assertThat(compare.engineIds()).containsExactly("a", "b");
    assertThat(compare.availableCount()).isEqualTo(1);
  }
}
