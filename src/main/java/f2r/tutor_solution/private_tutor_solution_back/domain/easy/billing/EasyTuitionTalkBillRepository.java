package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface EasyTuitionTalkBillRepository extends JpaRepository<EasyTuitionTalkBill, Long> {

  /** 같은 결제 알림이 동시에 두 번 와도 한 번만 기록하도록 청구 행을 잠근다. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<EasyTuitionTalkBill> findLockedByOrderId(String orderId);
}
