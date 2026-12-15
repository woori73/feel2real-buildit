package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import org.springframework.stereotype.Component;

/** 시험용 카톡 청구 — 외부 호출이 없고 돈이 움직이지 않는다. 번호가 0000으로 끝나면 실패로 본다(시험용 실패 경로). */
@Component
public class FakeTuitionTalkPaySender implements TuitionTalkPaySender {

  public static final String CODE = "FAKE";
  static final String FAIL_SUFFIX = "0000";

  @Override
  public String code() {
    return CODE;
  }

  @Override
  public Sent send(SendRequest request) {
    String digits = TuitionTalkPayPhones.digits(request.recipientPhone());
    if (digits.endsWith(FAIL_SUFFIX)) {
      return new Sent(false, null, "TEST_REJECTED");
    }
    return new Sent(true, "fake_" + request.orderId(), null);
  }
}
