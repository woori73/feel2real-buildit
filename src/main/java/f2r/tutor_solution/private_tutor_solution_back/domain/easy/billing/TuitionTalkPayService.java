package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.ParentPhones;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTuitionPayment;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTuitionPaymentRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 카톡 결제 청구(1단계: 가짜 연결). 원장이 승인한 청구를 학부모 휴대폰으로 보내고, 결제 알림이 오면 납부로 기록한다.
 * 금액은 서버의 청구 잔액으로만 정하고, 알림이 보낸 금액은 같은지 확인하는 데만 쓴다. 같은 알림이 여러 번 와도 한 번만 기록한다.
 * 받는 번호는 학생 기록(easy_students 학부모 번호, 암호화)에서 서버가 읽고, 끝 4자리만 남긴다.
 */
@Service
@RequiredArgsConstructor
public class TuitionTalkPayService {

  static final String PAY_METHOD = "카드(카톡 청구)";
  static final int EXPIRES_DAYS = 14;
  public static final String NOT_CONNECTED =
      "카톡 청구가 아직 연결되지 않았어요. 연결되면 바로 보낼 수 있어요. 지금은 청구 링크로 보내 주세요.";

  public enum Outcome { PAID, ALREADY_PAID, AMOUNT_MISMATCH, BILL_CHANGED, NOT_SENT, NOT_FOUND }

  /** 보낸 결과. phoneMissing이면 보내지 않았고 talkBillId는 null이다. */
  public record Result(Long talkBillId, EasyTuitionTalkBill.Status status, String maskedPhone, boolean phoneMissing) {}

  private final TuitionTalkPaySwitch talkPaySwitch;
  private final TuitionTalkPaySender sender;
  private final EasyTuitionTalkBillRepository bills;
  private final EasyTuitionPaymentRepository payments;
  private final ParentPhones parentPhones;

  /** 실제 학원은 스위치가 FAKE일 때만, 시연 학원의 시연 청구는 스위치와 상관없이 가짜 연결로 보낸다. */
  public boolean allowed(boolean demo) {
    return demo || talkPaySwitch.isFake();
  }

  /** 「12월 수강료」 */
  static String productName(String targetMonth) {
    return Integer.parseInt(targetMonth.substring(5)) + "월 수강료";
  }

  /** 수납 한 건의 남은 청구액을 카톡 청구로 보낸다. 번호가 없으면 보내지 않고 phoneMissing을 돌려준다. */
  @Transactional
  public Result send(long paymentId, boolean demo, LocalDateTime now) {
    if (!allowed(demo)) throw new IllegalStateException(NOT_CONNECTED);
    EasyTuitionPayment payment = payments.findById(paymentId)
        .orElseThrow(() -> new IllegalArgumentException("수납을 찾을 수 없습니다."));
    long amount = payment.getBalance();
    if (amount <= 0) throw new IllegalStateException("남은 청구액이 없습니다.");
    String phone = demo ? TuitionTalkPayPhones.DEMO_PHONE : parentPhones.read(payment.getStudent()).orElse(null);
    String last4 = TuitionTalkPayPhones.last4(phone);
    if (last4 == null) return new Result(null, null, null, true);
    String orderId = TuitionBillTokens.newOrderId();
    TuitionTalkPaySender.Sent sent;
    try {
      sent = sender.send(new TuitionTalkPaySender.SendRequest(orderId, amount,
          productName(payment.getTargetMonth()), payment.getBusiness().getName(), phone,
          now.plusDays(EXPIRES_DAYS)));
    } catch (RuntimeException e) {
      // 연결 회사 오류 문구에 번호가 섞일 수 있어 코드만 남긴다.
      sent = new TuitionTalkPaySender.Sent(false, null, "SEND_ERROR");
    }
    EasyTuitionTalkBill bill = bills.save(EasyTuitionTalkBill.builder()
        .payment(payment).provider(sender.code()).orderId(orderId).amount(amount)
        .phoneLast4(last4).sent(sent).now(now).build());
    return new Result(bill.getTalkBillId(), bill.getStatus(), "****-" + last4, false);
  }

  /**
   * 학부모 결제 알림을 납부로 기록한다(결제창 주문 확인과 같은 방식: 잠근 수납에 applyDeposit).
   * 이미 PAID면 아무것도 바꾸지 않는다. 금액이 다르거나 청구가 바뀌었으면 기록하지 않는다.
   */
  @Transactional
  public Outcome markPaid(String provider, String orderId, Long amount, String externalId, LocalDateTime now) {
    if (provider == null || orderId == null || amount == null
        || externalId != null && externalId.length() > 200) {
      return Outcome.NOT_FOUND;
    }
    EasyTuitionTalkBill bill = bills.findLockedByOrderId(orderId).orElse(null);
    if (bill == null || !bill.getProvider().equalsIgnoreCase(provider)) {
      return Outcome.NOT_FOUND;
    }
    if (bill.getStatus() == EasyTuitionTalkBill.Status.PAID) return Outcome.ALREADY_PAID;
    if (bill.getStatus() != EasyTuitionTalkBill.Status.SENT) return Outcome.NOT_SENT;
    if (amount != bill.getAmount()) return Outcome.AMOUNT_MISMATCH;
    EasyTuitionPayment payment = payments
        .findLockedByPaymentId(bill.getPayment().getPaymentId()).orElse(null);
    if (payment == null || payment.getBalance() != bill.getAmount()) {
      // 보낸 뒤 청구가 바뀌었거나 다른 경로로 이미 납부됐다.
      return Outcome.BILL_CHANGED;
    }
    bill.markPaid(externalId, now);
    payment.applyDeposit(bill.getAmount(), now.toLocalDate(), PAY_METHOD);
    return Outcome.PAID;
  }

  /** 월 청구처럼 여러 학생 번호를 한 번에 읽는 곳에서 같은 복호화를 쓰게 한다. */
  public ParentPhones parentPhones() {
    return parentPhones;
  }
}
