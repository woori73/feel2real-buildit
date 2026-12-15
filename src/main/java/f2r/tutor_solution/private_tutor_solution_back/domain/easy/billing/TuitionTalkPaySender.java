package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import java.time.LocalDateTime;

/**
 * 카톡 결제 청구를 보내는 연결 자리. 학부모 휴대폰으로 청구서를 보내고, 학부모가 결제하면 연결 회사가
 * F2R 콜백으로 알린다. 1단계 구현은 돈이 움직이지 않는 {@link FakeTuitionTalkPaySender}뿐이다.
 */
public interface TuitionTalkPaySender {

  /** 청구 기록에 남길 연결 코드. */
  String code();

  /** 청구서를 보낸다. 번호는 이 호출에만 쓰고 저장·기록하지 않는다. */
  Sent send(SendRequest request);

  record SendRequest(String orderId, long amount, String productName, String academyName,
      String recipientPhone, LocalDateTime expiresAt) {
    /** 번호가 로그·예외에 찍히지 않도록 끝 4자리만 보인다. */
    @Override
    public String toString() {
      return "SendRequest[orderId=%s, amount=%d, productName=%s, recipient=%s]"
          .formatted(orderId, amount, productName, TuitionTalkPayPhones.mask(recipientPhone));
    }
  }

  record Sent(boolean accepted, String externalId, String failureCode) {}
}
