package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class SmallBizSupport2027Test {
  @Test
  void givenDates_whenBadge_thenCountsDaysOrSaysStarted() {
    // given
    var refinance = SmallBizSupport2027.loans().getFirst();
    var later = SmallBizSupport2027.loans().getLast();
    // when / then
    assertThat(refinance.badge(LocalDate.of(2026, 12, 30))).isEqualTo("1월 4일 시작 · 5일 남음");
    assertThat(refinance.badge(LocalDate.of(2027, 1, 4))).isEqualTo("접수 시작됨");
    assertThat(later.badge(LocalDate.of(2026, 12, 30))).isEqualTo("3월 중 안내");
  }

  @Test
  void givenToday_whenNext_thenNearestFutureStartOrNull() {
    // given / when / then
    assertThat(SmallBizSupport2027.next(LocalDate.of(2027, 1, 4)).start()).isEqualTo(LocalDate.of(2027, 1, 11));
    assertThat(SmallBizSupport2027.next(LocalDate.of(2027, 1, 26))).isNull();
  }

  @Test
  void givenAllItems_whenChecked_thenEachHasWhoWhatWhenAndHttpsLink() {
    // given / when / then
    assertThat(Stream.concat(SmallBizSupport2027.loans().stream(), SmallBizSupport2027.supports().stream())).allSatisfy(i -> {
      assertThat(i.who()).isNotBlank();
      assertThat(i.gives()).isNotBlank();
      assertThat(i.start() != null || !i.when().isBlank()).isTrue();
      assertThat(i.apply()).startsWith("https://");
    });
  }
}
