package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EasyTaxGrade {

  public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

  public enum Grade {
    SIMPLE("간편장부", false), DOUBLE_SELF("복식부기·자기조정", false),
    EXTERNAL_ADJUST("외부조정", true), SINCERE_CHECK("성실신고확인", true);

    private final String label;
    private final boolean accountantRequired;

    Grade(String label, boolean accountantRequired) {
      this.label = label;
      this.accountantRequired = accountantRequired;
    }
  }

  public record Thresholds(long doubleBook, long externalAdjust, long sincereCheck) {
    public Thresholds {
      if (doubleBook <= 0 || externalAdjust <= doubleBook || sincereCheck <= externalAdjust) {
        throw new IllegalArgumentException("세무 등급 기준은 양수이며 오름차순이어야 합니다.");
      }
    }
  }

  @Component
  @ConfigurationProperties("easy.tax")
  public static class Settings {
    private Map<String, Thresholds> thresholds = Map.of();
    public Map<String, Thresholds> getThresholds() { return thresholds; }
    public void setThresholds(Map<String, Thresholds> thresholds) { this.thresholds = Map.copyOf(thresholds); }
  }

  public record Assessment(Grade grade, String label, boolean accountantRequired, String warning) {}

  private final Settings settings;
  private final EasyLedgerService ledger;
  private final f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository businesses;

  public Assessment assess(Long bid, LocalDate today) {
    var thresholds = thresholds(businesses.findById(bid).orElseThrow().getTaxIndustryCode());
    long prior = ledger.profit(bid, today.minusYears(1).withDayOfYear(1),
        today.minusYears(1).withMonth(12).withDayOfMonth(31)).income();
    long current = ledger.profit(bid, today.withDayOfYear(1), today).income();
    return assess(thresholds, prior, current);
  }

  public Grade forFiling(Long bid, int year) {
    var thresholds = thresholds(businesses.findById(bid).orElseThrow().getTaxIndustryCode());
    return classify(thresholds, ledger.profit(bid, LocalDate.of(year - 1, 1, 1), LocalDate.of(year - 1, 12, 31)).income());
  }

  private Thresholds thresholds(String industry) {
    Thresholds base = settings.getThresholds().get("education");
    if (base == null) throw new IllegalStateException("교육서비스업 세무 등급 설정을 확인해 주세요.");
    return settings.getThresholds().getOrDefault(industry, base);
  }

  static Assessment assess(Thresholds thresholds, long prior, long current) {
    Grade grade = classify(thresholds, prior);
    long threshold = switch (grade) {
      case SIMPLE -> thresholds.doubleBook();
      case DOUBLE_SELF -> thresholds.externalAdjust();
      case EXTERNAL_ADJUST -> thresholds.sincereCheck();
      case SINCERE_CHECK -> 0;
    };
    Grade next = classify(thresholds, threshold);
    String warning = threshold > 0 && BigDecimal.valueOf(current).compareTo(
        BigDecimal.valueOf(threshold).multiply(new BigDecimal("0.8"))) >= 0
        ? "올해 수입 " + won(current) + ". " + won(threshold) + " 이상이면 내년 신고부터 " + next.label + " 대상이 될 수 있습니다."
        : "";
    return new Assessment(grade, grade.label, grade.accountantRequired, warning);
  }

  static Grade classify(Thresholds thresholds, long revenue) {
    if (revenue >= thresholds.sincereCheck()) return Grade.SINCERE_CHECK;
    if (revenue >= thresholds.externalAdjust()) return Grade.EXTERNAL_ADJUST;
    if (revenue >= thresholds.doubleBook()) return Grade.DOUBLE_SELF;
    return Grade.SIMPLE;
  }

  private static String won(long amount) {
    return String.format(java.util.Locale.KOREA, "%,d원", amount);
  }
}
