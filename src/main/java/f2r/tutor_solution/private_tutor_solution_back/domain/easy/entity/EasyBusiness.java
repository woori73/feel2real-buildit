package f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity;

import f2r.tutor_solution.private_tutor_solution_back.domain.BaseEntity;
import jakarta.persistence.Access;
import jakarta.persistence.AccessType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Easy 회계 사업체 — 학원/출판사 등. code UNIQUE로 참조하며 이름 하드코딩을 피한다.
 */
@Entity
@Table(name = "easy_businesses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
public class EasyBusiness extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "business_id")
  private Long businessId;

  @Column(name = "code", nullable = false, unique = true, length = 40)
  private String code;

  @Column(name = "name", nullable = false, length = 100)
  private String name;

  @Column(name = "active", nullable = false)
  private boolean active = true;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  @Column(name = "auto_ledger", nullable = false)
  private boolean autoLedger = true;

  @Column(name = "tax_industry_code", nullable = false, length = 40)
  private String taxIndustryCode = "education";

  @Column(name = "tax_partner_interest", nullable = false)
  private boolean taxPartnerInterest;

  @Column(length = 40) private String billingBankName;
  @Column(length = 40) private String billingAccountNo;
  @Column(length = 40) private String billingAccountHolder;

  public void configureBillingAccount(String bank, String account, String holder) {
    if (bank == null || bank.isBlank() || bank.length() > 40 || holder == null || holder.isBlank() || holder.length() > 40
        || account == null || !account.matches("[0-9-]{6,40}") || account.replace("-", "").length() < 4)
      throw new IllegalArgumentException("은행·계좌번호·예금주를 확인해 주세요.");
    billingBankName = bank.strip();
    billingAccountNo = account;
    billingAccountHolder = holder.strip();
  }

  public void configureAutoLedger(boolean enabled) {
    this.autoLedger = enabled;
  }

  public void expressTaxPartnerInterest() {
    this.taxPartnerInterest = true;
  }

  @Builder
  public EasyBusiness(String code, String name, boolean active, int sortOrder) {
    this.code = code;
    this.name = name;
    this.active = active;
    this.sortOrder = sortOrder;
  }
}
