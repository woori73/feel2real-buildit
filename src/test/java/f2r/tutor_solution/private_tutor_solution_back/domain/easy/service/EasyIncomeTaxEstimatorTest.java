package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyIncomeTaxEstimateResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyIncomeTaxEstimator.Input;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyIncomeTaxEstimator.Rules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 기대값은 KR_tax_agent(commit fbdf9f1) {@code tools/calc.py income} 출력과 대조한 값이다.
 */
class EasyIncomeTaxEstimatorTest {

  private final EasyIncomeTaxEstimator estimator = new EasyIncomeTaxEstimator();

  @Test
  @DisplayName("학원 장부 손익 4천만 원, 본인 1명 → 납부 4,445,000원, 지방세 포함 4,889,500원")
  void academyProfit40m() {
    // given
    Input input = new Input(40_000_000L, 1, 0L, 0L);

    // when
    EasyIncomeTaxEstimateResponse result = estimator.estimate(2025, input);

    // then
    assertThat(result.rulesStatus()).isEqualTo("확정");
    assertThat(result.payableIncomeTax()).isEqualTo(4_445_000L);
    assertThat(result.payableLocalTax()).isEqualTo(444_500L);
    assertThat(result.payableTotal()).isEqualTo(4_889_500L);
    assertThat(result.yellowUmbrellaSaving()).isZero();
    assertThat(result.steps()).extracting(EasyIncomeTaxEstimateResponse.Step::label)
        .contains("과세표준", "산출세액", "결정세액");
  }

  @Test
  @DisplayName("노란우산 500만 원 납입 → 납부 3,695,000원, 합계 825,000원 절감")
  void yellowUmbrellaSaving() {
    // given
    Input input = new Input(40_000_000L, 1, 5_000_000L, 0L);

    // when
    EasyIncomeTaxEstimateResponse result = estimator.estimate(2025, input);

    // then
    assertThat(result.payableIncomeTax()).isEqualTo(3_695_000L);
    assertThat(result.payableTotal()).isEqualTo(4_064_500L);
    assertThat(result.yellowUmbrellaSaving()).isEqualTo(825_000L);
  }

  @Test
  @DisplayName("원천징수 120만 원(3%) 있는 프리랜서 소득 3천만 원 → 1,745,000원, 지방세 포함 1,919,500원")
  void withheldTaxIsSubtracted() {
    // given
    Input input = new Input(30_000_000L, 1, 0L, 1_200_000L);

    // when
    EasyIncomeTaxEstimateResponse result = estimator.estimate(2025, input);

    // then
    assertThat(result.payableIncomeTax()).isEqualTo(1_745_000L);
    assertThat(result.payableTotal()).isEqualTo(1_919_500L);
  }

  @Test
  @DisplayName("노란우산 납입액이 한도를 넘으면 한도까지만 공제 — 소득 4천만 원 이하 600만 원")
  void yellowUmbrellaCappedByLimit() {
    // given
    Input input = new Input(30_000_000L, 1, 12_000_000L, 1_200_000L);

    // when
    EasyIncomeTaxEstimateResponse result = estimator.estimate(2025, input);

    // then
    assertThat(result.steps()).filteredOn(s -> s.label().equals("노란우산공제"))
        .singleElement().extracting(EasyIncomeTaxEstimateResponse.Step::amount)
        .isEqualTo(6_000_000L);
    assertThat(result.payableIncomeTax()).isEqualTo(845_000L);
    assertThat(result.payableTotal()).isEqualTo(929_500L);
  }

  @Test
  @DisplayName("결손이면 사업소득 0원, 세액 0원")
  void lossMeansZeroTax() {
    // given
    Input input = new Input(-5_000_000L, 1, 0L, 0L);

    // when
    EasyIncomeTaxEstimateResponse result = estimator.estimate(2025, input);

    // then
    assertThat(result.businessIncome()).isZero();
    assertThat(result.payableTotal()).isZero();
  }

  @Test
  @DisplayName("2026년 규칙은 잠정 — 안내 문구에 표시")
  void provisionalYearIsFlagged() {
    // given
    Input input = new Input(40_000_000L, 1, 0L, 0L);

    // when
    EasyIncomeTaxEstimateResponse result = estimator.estimate(2026, input);

    // then
    assertThat(result.rulesStatus()).isEqualTo("잠정");
    assertThat(result.notes()).anyMatch(n -> n.contains("잠정"));
  }

  @Test
  @DisplayName("규칙 파일이 없는 연도는 계산하지 않는다")
  void missingYearIsRejected() {
    // given
    int year = 2019;

    // when / then
    assertThatThrownBy(() -> estimator.estimate(year, new Input(1L, 1, 0L, 0L)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("2019");
  }

  @Test
  @DisplayName("누진 구간 경계 — 과세표준 1,400만 원은 6% 구간, 1,400만 1원은 15% 구간")
  void bracketBoundary() {
    // given
    Rules rules = estimator.loadRules(2025).orElseThrow();

    // when
    var atBoundary = EasyIncomeTaxEstimator.bracketFor(rules.brackets(), 14_000_000L);
    var overBoundary = EasyIncomeTaxEstimator.bracketFor(rules.brackets(), 14_000_001L);

    // then
    assertThat(atBoundary.over()).isZero();
    assertThat(overBoundary.over()).isEqualTo(14_000_000L);
  }
}
