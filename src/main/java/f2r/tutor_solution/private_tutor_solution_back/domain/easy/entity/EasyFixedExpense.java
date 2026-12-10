package f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 고정 지출(정기 예정 거래) — 월세처럼 매달 같은 날 나가는 지출. 실제 거래가 들어오기 전에는 「예정」으로만 보이고 손익에 넣지 않는다.
 * 지우면 물리 삭제하고, 이미 짝지어진 거래·분개는 남긴다(easy_transactions.fixed_expense_id ON DELETE SET NULL).
 */
@Entity
@Table(name = "easy_fixed_expenses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EasyFixedExpense {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "fixed_expense_id")
  private Long fixedExpenseId;

  @Column(name = "business_id", nullable = false)
  private Long businessId;

  @Column(name = "name", nullable = false, length = 60)
  private String name;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "account_id", nullable = false)
  private EasyAccount account;

  @Column(name = "amount", nullable = false)
  private long amount;

  /** 매달 며칠(1~31). 그 달에 없는 날이면 말일로 본다. */
  @Column(name = "day_of_month", nullable = false, columnDefinition = "TINYINT")
  private int dayOfMonth;

  /** 은행 적요·거래처에 들어 있는 단서(예: 월세). 없으면 계정이 같은 거래만 짝짓는다. */
  @Column(name = "match_hint", length = 100)
  private String matchHint;

  /** YYYY-MM. 이 달부터 예정으로 본다. */
  @Column(name = "start_month", nullable = false, length = 7)
  private String startMonth;

  public EasyFixedExpense(Long businessId, String name, EasyAccount account, long amount, int dayOfMonth,
      String matchHint, YearMonth startMonth) {
    this.businessId = businessId;
    change(name, account, amount, dayOfMonth, matchHint, startMonth);
  }

  public void change(String name, EasyAccount account, long amount, int dayOfMonth, String matchHint,
      YearMonth startMonth) {
    this.name = name;
    this.account = account;
    this.amount = amount;
    this.dayOfMonth = dayOfMonth;
    this.matchHint = matchHint;
    this.startMonth = startMonth.toString();
  }

  public YearMonth startYearMonth() {
    return YearMonth.parse(startMonth);
  }

  /** 그 달의 예정일. 31일 등록이면 30일까지인 달은 말일. */
  public LocalDate dueDate(YearMonth month) {
    return month.atDay(Math.min(dayOfMonth, month.lengthOfMonth()));
  }

  public boolean activeIn(YearMonth month) {
    return !month.isBefore(startYearMonth());
  }
}
