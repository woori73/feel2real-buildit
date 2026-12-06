package f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "easy_ledger_merchant_rules")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EasyLedgerMerchantRule {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long ruleId;
  private Long businessId;
  @Enumerated(EnumType.STRING)
  private EasyTxnDirection direction;
  private String merchantKey;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "account_id")
  private EasyAccount account;
  private boolean privateUse;

  public EasyLedgerMerchantRule(Long businessId, EasyTxnDirection direction, String merchantKey) {
    this.businessId = businessId;
    this.direction = direction;
    this.merchantKey = merchantKey;
  }

  public void select(EasyAccount account, boolean privateUse) {
    this.account = account;
    this.privateUse = privateUse;
  }
}
