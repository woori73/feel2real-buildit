package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import f2r.tutor_solution.private_tutor_solution_back.domain.BaseEntity;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTuitionPayment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 카톡 결제 청구 한 건. 받는 번호는 끝 4자리만 둔다. 수납이 지워지면 같이 지워진다(CASCADE). */
@Entity
@Table(name = "easy_tuition_talk_bills")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EasyTuitionTalkBill extends BaseEntity {

  public enum Status { SENT, FAILED, PAID }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "talk_bill_id")
  private Long talkBillId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "payment_id", nullable = false)
  private EasyTuitionPayment payment;

  @Column(name = "provider", nullable = false, length = 20)
  private String provider;

  @Column(name = "order_id", nullable = false, length = 40, unique = true)
  private String orderId;

  @Column(name = "amount", nullable = false)
  private long amount;

  @Column(name = "phone_last4", nullable = false, length = 4)
  private String phoneLast4;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private Status status;

  @Column(name = "external_id", length = 200)
  private String externalId;

  @Column(name = "failure_code", length = 60)
  private String failureCode;

  @Column(name = "sent_at")
  private LocalDateTime sentAt;

  @Column(name = "paid_at")
  private LocalDateTime paidAt;

  @Builder
  public EasyTuitionTalkBill(EasyTuitionPayment payment, String provider, String orderId, long amount,
      String phoneLast4, TuitionTalkPaySender.Sent sent, LocalDateTime now) {
    this.payment = payment;
    this.provider = provider;
    this.orderId = orderId;
    this.amount = amount;
    this.phoneLast4 = phoneLast4;
    this.status = sent.accepted() ? Status.SENT : Status.FAILED;
    this.externalId = sent.externalId();
    this.failureCode = sent.failureCode();
    this.sentAt = sent.accepted() ? now : null;
  }

  public void markPaid(String externalId, LocalDateTime now) {
    this.status = Status.PAID;
    if (externalId != null && !externalId.isBlank()) this.externalId = externalId;
    this.paidAt = now;
  }
}
