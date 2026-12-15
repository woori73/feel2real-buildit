package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 카톡 청구 시연 화면(원장 전용, 시연 학원의 시연 학생 청구만). 학부모가 받는 카톡 청구 모습을 보여 주고,
 * [결제하기]는 외부 호출 없이 가짜 결제 알림과 같은 경로(markPaid)로 납부를 기록한다. 돈이 움직이지 않는다.
 */
@Service
@RequiredArgsConstructor
public class TuitionTalkPayDemo {

  public record View(long id, String academyName, String productName, long amount, String maskedPhone,
      boolean paid, boolean failed) {}

  private final CodiAppAccess access;
  private final CodiDemoTuition demo;
  private final EasyTuitionTalkBillRepository bills;
  private final TuitionTalkPayService talkPay;

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND);
  }

  private EasyTuitionTalkBill bill(AuthenticatedPrincipal owner, long id) {
    if (owner == null) throw missing();
    long academy = access.requireAcademy(owner);
    if (!demo.available(academy)) throw missing();
    return bills.findById(id)
        .filter(b -> FakeTuitionTalkPaySender.CODE.equals(b.getProvider()))
        .filter(b -> CodiDemoTuition.STUDENT.equals(b.getPayment().getStudent().getName()))
        .filter(b -> demo.isDemoBusiness(b.getPayment().getBusiness().getBusinessId()))
        .orElseThrow(TuitionTalkPayDemo::missing);
  }

  @Transactional(readOnly = true)
  public View view(AuthenticatedPrincipal owner, long id) {
    var b = bill(owner, id);
    return new View(b.getTalkBillId(), b.getPayment().getBusiness().getName(),
        TuitionTalkPayService.productName(b.getPayment().getTargetMonth()), b.getAmount(),
        "****-" + b.getPhoneLast4(), b.getStatus() == EasyTuitionTalkBill.Status.PAID,
        b.getStatus() == EasyTuitionTalkBill.Status.FAILED);
  }

  /** 학부모의 앱카드 결제를 흉내 낸다: 가짜 연결 알림과 같은 markPaid를 부른다. */
  @Transactional
  public TuitionTalkPayService.Outcome pay(AuthenticatedPrincipal owner, long id, LocalDateTime now) {
    var b = bill(owner, id);
    return talkPay.markPaid(b.getProvider(), b.getOrderId(), b.getAmount(), "fake_pay_" + b.getOrderId(), now);
  }
}
