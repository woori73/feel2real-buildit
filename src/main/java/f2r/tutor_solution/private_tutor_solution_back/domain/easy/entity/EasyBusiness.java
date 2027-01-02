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
import java.time.LocalDate;
import java.time.LocalDateTime;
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

  @Column private LocalDateTime billingAccountEffectiveAt;
  @Column(length = 40) private String pendingBillingBankName;
  @Column(length = 40) private String pendingBillingAccountNo;
  @Column(length = 40) private String pendingBillingAccountHolder;
  @Column private LocalDateTime pendingBillingEffectiveAt;

  public void rename(String name) {
    this.name = name;
  }

  public record BillingAccount(String bank, String number, String holder) {
    public static BillingAccount validated(String bank, String number, String holder) {
      if (bank == null || bank.isBlank() || bank.length() > 40
          || holder == null || holder.isBlank() || holder.length() > 40
          || number == null || !number.matches("[0-9-]{6,40}") || number.replace("-", "").length() < 4) {
        throw new IllegalArgumentException("은행·계좌번호·예금주를 확인해 주세요.");
      }
      return new BillingAccount(bank.strip(), number, holder.strip());
    }

    public String maskedNumber() {
      String digits = number.replace("-", "");
      return "****" + digits.substring(Math.max(0, digits.length() - 4));
    }

    public boolean matches(BillingAccount other) {
      return other != null && bank.equals(other.bank) && holder.equals(other.holder)
          && number.replace("-", "").equals(other.number.replace("-", ""));
    }

    @Override
    public String toString() {
      return "BillingAccount[redacted]";
    }
  }

  public BillingAccount billingAccountAt(LocalDateTime now) {
    if (pendingBillingEffectiveAt != null && !now.isBefore(pendingBillingEffectiveAt)) {
      return pendingBillingAccount();
    }
    return billingAccountNo == null ? null
        : new BillingAccount(billingBankName, billingAccountNo, billingAccountHolder);
  }

  public LocalDateTime billingAccountEffectiveAt(LocalDateTime now) {
    return pendingBillingEffectiveAt != null && !now.isBefore(pendingBillingEffectiveAt)
        ? pendingBillingEffectiveAt : billingAccountEffectiveAt;
  }

  public BillingAccount pendingBillingAccount() {
    return pendingBillingEffectiveAt == null ? null
        : new BillingAccount(pendingBillingBankName, pendingBillingAccountNo, pendingBillingAccountHolder);
  }

  public void scheduleBillingAccount(BillingAccount account, LocalDateTime now) {
    if (pendingBillingEffectiveAt != null && !now.isBefore(pendingBillingEffectiveAt)) {
      billingBankName = pendingBillingBankName;
      billingAccountNo = pendingBillingAccountNo;
      billingAccountHolder = pendingBillingAccountHolder;
      billingAccountEffectiveAt = pendingBillingEffectiveAt;
    }
    pendingBillingBankName = account.bank();
    pendingBillingAccountNo = account.number();
    pendingBillingAccountHolder = account.holder();
    pendingBillingEffectiveAt = now.plusHours(24);
  }

  public void cancelBillingAccountChange(LocalDateTime now) {
    if (pendingBillingEffectiveAt == null || !now.isBefore(pendingBillingEffectiveAt)) {
      throw new IllegalStateException("취소할 수납 계좌 변경 요청이 없습니다.");
    }
    pendingBillingBankName = null;
    pendingBillingAccountNo = null;
    pendingBillingAccountHolder = null;
    pendingBillingEffectiveAt = null;
  }

  /** 부가세 구분: EXEMPT(나누지 않음, 기본) | GENERAL(일반과세). */
  @Column(name = "vat_type", nullable = false, length = 10)
  private String vatType = "EXEMPT";

  /** 부가세를 나눠 분개하기 시작하는 날. EXEMPT면 비어 있다. */
  @Column(name = "vat_from")
  private LocalDate vatFrom;

  public void configureVat(boolean general, LocalDate from) {
    this.vatType = general ? "GENERAL" : "EXEMPT";
    this.vatFrom = general ? from : null;
  }

  /** 이 날짜의 거래에서 부가세를 나누는지. */
  public boolean vatOn(LocalDate date) {
    return "GENERAL".equals(vatType) && vatFrom != null && !date.isBefore(vatFrom);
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
