package f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto;

import java.util.List;

/**
 * 종합소득세 참고 추정 — 단계별 계산표와 근거 조문. 신고서가 아니다.
 *
 * @param rulesStatus 규칙 상태(확정/잠정)
 * @param yellowUmbrellaSaving 노란우산 납입이 있을 때, 납입하지 않았을 때보다 줄어든 합계 세액
 */
public record EasyIncomeTaxEstimateResponse(
    int year,
    String rulesStatus,
    long businessIncome,
    List<Step> steps,
    long payableIncomeTax,
    long payableLocalTax,
    long payableTotal,
    long yellowUmbrellaSaving,
    List<String> notes
) {
  public record Step(String label, long amount, String formula, String basis) {
  }
}
