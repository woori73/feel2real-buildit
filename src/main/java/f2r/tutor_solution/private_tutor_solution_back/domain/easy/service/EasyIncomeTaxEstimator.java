package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyIncomeTaxEstimateResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyIncomeTaxEstimateResponse.Step;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 종합소득세 참고 추정 — 장부 손익(사업소득금액)에서 납부세액까지 단계별로 계산한다.
 *
 * <p>세율·공제 값은 귀속연도별 {@code easy/tax-rules/income-<연도>.json}에 근거 조문과 함께 둔다
 * (코드에 박지 않는다). 신고서가 아니며, 세무조정·다른 종합소득·감면·가산세는 넣지 않는다.
 * 원 미만은 버린다.
 */
@Component
public class EasyIncomeTaxEstimator {

  static final String RULES_PATH = "easy/tax-rules/income-%d.json";

  public record Bracket(long over, long base, BigDecimal rate) {}

  public record Limit(Long incomeUpTo, long limit) {}

  public record Rules(
      int year, String status,
      List<Bracket> brackets, String bracketBasis,
      long basicPerPerson, String basicBasis,
      long standardCredit, String standardBasis,
      List<Limit> umbrellaLimits, String umbrellaBasis,
      BigDecimal localRatio, String localBasis) {}

  /**
   * @param businessIncome 사업소득금액(장부 수입 − 경비, 음수면 0으로 본다)
   * @param persons 기본공제 인원(본인 포함, 최소 1)
   * @param yellowUmbrellaPaid 그해 노란우산공제 납입액
   * @param withheldTax 이미 원천징수된 소득세(3% 분, 지방세 제외)
   */
  public record Input(long businessIncome, int persons, long yellowUmbrellaPaid, long withheldTax) {}

  private final ObjectMapper objectMapper = new ObjectMapper();

  public EasyIncomeTaxEstimateResponse estimate(int year, Input input) {
    Rules rules = loadRules(year).orElseThrow(() ->
        new IllegalArgumentException(year + "년 귀속 계산 규칙이 아직 없습니다."));
    return estimate(rules, input);
  }

  public Optional<Rules> loadRules(int year) {
    String path = String.format(RULES_PATH, year);
    try (InputStream in = getClass().getClassLoader().getResourceAsStream(path)) {
      if (in == null) {
        return Optional.empty();
      }
      return Optional.of(parse(objectMapper.readTree(in)));
    } catch (IOException e) {
      throw new IllegalStateException("계산 규칙을 읽지 못했습니다: " + path, e);
    }
  }

  static Rules parse(JsonNode root) {
    List<Bracket> brackets = new ArrayList<>();
    for (JsonNode row : root.path("brackets").path("rows")) {
      brackets.add(new Bracket(row.path("over").asLong(), row.path("base").asLong(),
          new BigDecimal(row.path("rate").asText())));
    }
    List<Limit> limits = new ArrayList<>();
    for (JsonNode row : root.path("yellowUmbrella").path("limits")) {
      JsonNode upTo = row.path("incomeUpTo");
      limits.add(new Limit(upTo.isNull() || upTo.isMissingNode() ? null : upTo.asLong(),
          row.path("limit").asLong()));
    }
    return new Rules(
        root.path("year").asInt(), root.path("status").asText(),
        List.copyOf(brackets), root.path("brackets").path("basis").asText(),
        root.path("basicDeduction").path("perPerson").asLong(),
        root.path("basicDeduction").path("basis").asText(),
        root.path("standardCredit").path("amount").asLong(),
        root.path("standardCredit").path("basis").asText(),
        List.copyOf(limits), root.path("yellowUmbrella").path("basis").asText(),
        new BigDecimal(root.path("localTax").path("ratio").asText()),
        root.path("localTax").path("basis").asText());
  }

  static EasyIncomeTaxEstimateResponse estimate(Rules rules, Input input) {
    Calc with = calc(rules, input);
    long saving = 0L;
    if (input.yellowUmbrellaPaid() > 0) {
      Calc without = calc(rules, new Input(input.businessIncome(), input.persons(), 0L,
          input.withheldTax()));
      saving = without.total() - with.total();
    }
    List<String> notes = new ArrayList<>();
    notes.add("참고 추정입니다. 신고서가 아니며 최종 신고 책임은 사업자에게 있습니다. "
        + "판단이 어려운 항목은 세무사 확인을 권합니다.");
    notes.add("장부 손익을 세무조정 전 사업소득금액으로 봤습니다. 다른 종합소득·감면·가산세·"
        + "전자신고세액공제·부양가족 요건 판정은 넣지 않았습니다.");
    if (!"확정".equals(rules.status())) {
      notes.add(rules.year() + "년 규칙은 " + rules.status()
          + "입니다. 연말 개정으로 달라질 수 있습니다.");
    }
    return new EasyIncomeTaxEstimateResponse(rules.year(), rules.status(), with.income(),
        with.steps(), with.payable(), with.local(), with.total(), saving, List.copyOf(notes));
  }

  private record Calc(long income, List<Step> steps, long payable, long local, long total) {}

  private static Calc calc(Rules rules, Input input) {
    long income = Math.max(0L, input.businessIncome());
    int persons = Math.max(1, input.persons());
    long basic = persons * rules.basicPerPerson();
    long umbrella = Math.min(Math.max(0L, input.yellowUmbrellaPaid()),
        umbrellaLimit(rules.umbrellaLimits(), income));
    long base = Math.max(0L, income - basic - umbrella);
    Bracket bracket = bracketFor(rules.brackets(), base);
    long computed = bracket.base() + floor(BigDecimal.valueOf(base - bracket.over())
        .multiply(bracket.rate()));
    long credit = Math.min(rules.standardCredit(), computed);
    long determined = computed - credit;
    long withheld = Math.max(0L, input.withheldTax());
    long payable = determined - withheld;
    long local = floor(BigDecimal.valueOf(determined).multiply(rules.localRatio()))
        - floor(BigDecimal.valueOf(withheld).multiply(rules.localRatio()));

    List<Step> steps = new ArrayList<>();
    steps.add(new Step("사업소득금액", income, "장부 수입 − 경비", "소득세법 제19조②"));
    steps.add(new Step("기본공제", basic, persons + "명 × " + rules.basicPerPerson(),
        rules.basicBasis()));
    if (umbrella > 0) {
      steps.add(new Step("노란우산공제", umbrella, "납입액과 한도 중 적은 금액",
          rules.umbrellaBasis()));
    }
    steps.add(new Step("과세표준", base, "사업소득금액 − 소득공제", "소득세법 제14조②"));
    steps.add(new Step("산출세액", computed, bracket.base() + " + (" + base + " − "
        + bracket.over() + ") × " + bracket.rate().stripTrailingZeros().toPlainString(),
        rules.bracketBasis()));
    steps.add(new Step("표준세액공제", credit, "", rules.standardBasis()));
    steps.add(new Step("결정세액", determined, "산출세액 − 세액공제", "소득세법 제76조①"));
    if (withheld > 0) {
      steps.add(new Step("기납부세액(원천징수)", withheld, "", "소득세법 제76조③"));
    }
    steps.add(new Step("납부(환급)세액", payable, "결정세액 − 기납부세액", ""));
    steps.add(new Step("지방소득세 추정", local, "결정세액 × 10% − 특별징수분",
        rules.localBasis()));
    return new Calc(income, List.copyOf(steps), payable, local, payable + local);
  }

  static long umbrellaLimit(List<Limit> limits, long income) {
    for (Limit limit : limits) {
      if (limit.incomeUpTo() == null || income <= limit.incomeUpTo()) {
        return limit.limit();
      }
    }
    return 0L;
  }

  static Bracket bracketFor(List<Bracket> brackets, long base) {
    Bracket found = brackets.get(0);
    for (Bracket bracket : brackets) {
      if (base > bracket.over()) {
        found = bracket;
      }
    }
    return found;
  }

  private static long floor(BigDecimal value) {
    return value.setScale(0, RoundingMode.FLOOR).longValueExact();
  }
}
