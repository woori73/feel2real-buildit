package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EasyTaxGradeTest {

  @Test
  void givenConfiguredIndustry_whenRevenueTouchesEachBoundary_thenGradeChangesAtEquality() {
    // given
    var limit = new EasyTaxGrade.Thresholds(75_000_000L, 150_000_000L, 500_000_000L);
    // when / then
    assertThat(EasyTaxGrade.classify(limit, 74_999_999)).isEqualTo(EasyTaxGrade.Grade.SIMPLE);
    assertThat(EasyTaxGrade.classify(limit, 75_000_000)).isEqualTo(EasyTaxGrade.Grade.DOUBLE_SELF);
    assertThat(EasyTaxGrade.classify(limit, 149_999_999)).isEqualTo(EasyTaxGrade.Grade.DOUBLE_SELF);
    assertThat(EasyTaxGrade.classify(limit, 150_000_000)).isEqualTo(EasyTaxGrade.Grade.EXTERNAL_ADJUST);
    assertThat(EasyTaxGrade.classify(limit, 499_999_999)).isEqualTo(EasyTaxGrade.Grade.EXTERNAL_ADJUST);
    assertThat(EasyTaxGrade.classify(limit, 500_000_000)).isEqualTo(EasyTaxGrade.Grade.SINCERE_CHECK);
    assertThat(EasyTaxGrade.classify(limit, 500_000_001)).isEqualTo(EasyTaxGrade.Grade.SINCERE_CHECK);
  }

  @Test
  void givenAnUpdatedThreshold_whenCurrentIncomeHitsEightyPercent_thenWarnForTheNextYear() {
    // given
    var old = new EasyTaxGrade.Thresholds(75_000_000L, 150_000_000L, 500_000_000L);
    var updated = new EasyTaxGrade.Thresholds(75_000_000L, 160_000_000L, 500_000_000L);
    // when
    var below = EasyTaxGrade.assess(updated, 90_000_000L, 127_999_999L);
    var exact = EasyTaxGrade.assess(updated, 90_000_000L, 128_000_000L);
    // then
    assertThat(below.warning()).isEmpty();
    assertThat(exact.warning()).contains("128,000,000원", "160,000,000원", "내년 신고", "외부조정");
    assertThat(EasyTaxGrade.classify(updated, 150_000_000L)).isNotEqualTo(EasyTaxGrade.classify(old, 150_000_000L));
  }
}
