package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyTaxCalendarResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyTaxCalendarResponse.Item;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxCalendar.Options;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 기대 날짜는 KR_tax_agent(commit fbdf9f1) {@code tools/deadlines.py 2025} 출력과 대조했다.
 */
class EasyTaxCalendarTest {

  private final EasyTaxCalendar calendar = new EasyTaxCalendar();
  private final Options normal = new Options(false, false);

  private Item find(EasyTaxCalendarResponse result, String key, int month) {
    return result.items().stream()
        .filter(i -> i.key().equals(key) && i.originalDate().getMonthValue() == month)
        .findFirst().orElseThrow();
  }

  @Test
  @DisplayName("종소세 2026-05-31(일) → 2026-06-01(월)로 미룬다")
  void incomeTaxRollsOverSunday() {
    // given
    LocalDate from = LocalDate.of(2026, 5, 1);
    LocalDate to = LocalDate.of(2026, 6, 30);

    // when
    EasyTaxCalendarResponse result = calendar.between(from, to, normal);

    // then
    Item filing = find(result, "INCOME_TAX_FILING", 5);
    assertThat(filing.date()).isEqualTo(LocalDate.of(2026, 6, 1));
    assertThat(filing.moved()).isTrue();
    assertThat(filing.holidayChecked()).isTrue();
    assertThat(result.items()).noneMatch(i -> i.key().equals("INCOME_TAX_FILING_SINCERE"));
  }

  @Test
  @DisplayName("2월 말일(토) → 3/1 일요일 삼일절 → 3/2 대체공휴일 → 2026-03-03(화)")
  void chainedHolidays() {
    // given
    LocalDate from = LocalDate.of(2026, 3, 1);
    LocalDate to = LocalDate.of(2026, 3, 31);

    // when
    EasyTaxCalendarResponse result = calendar.between(from, to, normal);

    // then
    Item statement = find(result, "SIMPLE_STATEMENT_MONTHLY", 2);
    assertThat(statement.originalDate()).isEqualTo(LocalDate.of(2026, 2, 28));
    assertThat(statement.date()).isEqualTo(LocalDate.of(2026, 3, 3));
  }

  @Test
  @DisplayName("사업장현황신고 2026-02-10(화)은 그대로, 2026년 2월 원천세도 10일")
  void businessStatusReport() {
    // given
    LocalDate from = LocalDate.of(2026, 2, 1);
    LocalDate to = LocalDate.of(2026, 2, 27);

    // when
    EasyTaxCalendarResponse result = calendar.between(from, to, normal);

    // then
    Item report = find(result, "BUSINESS_STATUS_REPORT", 2);
    assertThat(report.date()).isEqualTo(LocalDate.of(2026, 2, 10));
    assertThat(report.moved()).isFalse();
    assertThat(find(result, "WITHHOLDING_MONTHLY", 2).date())
        .isEqualTo(LocalDate.of(2026, 2, 10));
  }

  @Test
  @DisplayName("성실신고확인대상 → 6월 30일 기한만, 5월 기한은 없음")
  void sincereCheckUsesJune() {
    // given
    Options sincere = new Options(true, false);

    // when
    EasyTaxCalendarResponse result = calendar.between(
        LocalDate.of(2026, 5, 1), LocalDate.of(2026, 7, 5), sincere);

    // then
    assertThat(find(result, "INCOME_TAX_FILING_SINCERE", 6).date())
        .isEqualTo(LocalDate.of(2026, 6, 30));
    assertThat(result.items()).noneMatch(i -> i.key().equals("INCOME_TAX_FILING"));
  }

  @Test
  @DisplayName("원천세 반기납부 → 매월 원천세 없이 1월(2026-01-10 토 → 01-12)·7월")
  void semiAnnualWithholding() {
    // given
    Options semi = new Options(false, true);

    // when
    EasyTaxCalendarResponse result = calendar.between(
        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 7, 31), semi);

    // then
    assertThat(result.items()).noneMatch(i -> i.key().equals("WITHHOLDING_MONTHLY"));
    assertThat(find(result, "WITHHOLDING_HALF_2", 1).date())
        .isEqualTo(LocalDate.of(2026, 1, 12));
    assertThat(find(result, "WITHHOLDING_HALF_1", 7).date())
        .isEqualTo(LocalDate.of(2026, 7, 10));
  }

  @Test
  @DisplayName("기간 시작 전에 법정일이 있어도 미뤄진 기한이 기간 안이면 포함")
  void movedIntoRangeIsIncluded() {
    // given — 2026-01-10(토) 원천세는 01-12로 밀린다
    LocalDate from = LocalDate.of(2026, 1, 11);

    // when
    EasyTaxCalendarResponse result = calendar.between(from, LocalDate.of(2026, 1, 20), normal);

    // then
    assertThat(find(result, "WITHHOLDING_MONTHLY", 1).date())
        .isEqualTo(LocalDate.of(2026, 1, 12));
  }

  @Test
  @DisplayName("공휴일표가 없는 2028년은 주말만 반영하고 표시")
  void uncoveredYearIsFlagged() {
    // given
    LocalDate from = LocalDate.of(2028, 3, 1);

    // when
    EasyTaxCalendarResponse result = calendar.between(from, LocalDate.of(2028, 3, 31), normal);

    // then
    assertThat(result.items()).isNotEmpty().allMatch(i -> !i.holidayChecked());
    assertThat(result.notes()).anyMatch(n -> n.contains("주말만"));
  }

  @Test
  @DisplayName("결과는 날짜순")
  void itemsAreSorted() {
    // given
    LocalDate from = LocalDate.of(2026, 1, 1);

    // when
    EasyTaxCalendarResponse result = calendar.between(from, LocalDate.of(2026, 12, 31), normal);

    // then
    assertThat(result.items()).extracting(Item::date).isSorted();
    assertThat(find(result, "INTERIM_PREPAYMENT", 11).date())
        .isEqualTo(LocalDate.of(2026, 11, 30));
  }

  @Test
  @DisplayName("거꾸로 된 기간·400일 초과는 거절")
  void invalidRange() {
    // given
    LocalDate from = LocalDate.of(2026, 5, 1);

    // when / then
    assertThatThrownBy(() -> calendar.between(from, from.minusDays(1), normal))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> calendar.between(from, from.plusDays(401), normal))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenHolidayAndWeekend_whenAskingHoliday_thenWeekendAloneIsNotAHoliday() {
    // given
    LocalDate christmas = LocalDate.of(2026, 12, 25);
    LocalDate saturday = LocalDate.of(2026, 12, 26);
    // when / then
    assertThat(calendar.isHoliday(christmas)).isTrue();
    assertThat(calendar.isHoliday(saturday)).isFalse();
  }

  @Test
  void givenToday_whenShopDatesRead_thenEachRuleShowsItsNextDayMovedOffHolidays() {
    // given
    var calendar = new EasyTaxCalendar();
    // when
    var january = calendar.shop(LocalDate.of(2027, 1, 2));
    var after = calendar.shop(LocalDate.of(2027, 1, 26));
    // then: 1월 10일과 4월 25일은 일요일이라 다음 날이고, 지난 신고는 다음 해 것이 나온다
    assertThat(january).extracting(EasyTaxCalendar.ShopDate::date).isSorted().contains(LocalDate.of(2027, 1, 11),
        LocalDate.of(2027, 1, 25), LocalDate.of(2027, 2, 10), LocalDate.of(2027, 4, 26), LocalDate.of(2027, 5, 31));
    assertThat(after).hasSameSizeAs(january).allMatch(d -> !d.date().isBefore(LocalDate.of(2027, 1, 26)));
    assertThat(january).allMatch(d -> java.util.Set.of("general", "simple", "exempt", "staff", "all").contains(d.who()));
  }
}
