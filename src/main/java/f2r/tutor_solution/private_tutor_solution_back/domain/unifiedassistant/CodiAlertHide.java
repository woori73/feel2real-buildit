package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.LocalDate;

/** V1208 codi_alert_hides: 「다음에」(DAY)·「다시 보지 않기」(KIND)로 숨긴 먼저 알리기 카드. 알림 내용은 없다. */
@Entity
@Table(name = "codi_alert_hides")
class CodiAlertHide {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  long ownerId;
  long academyId;
  @Column(length = 8) String scope;
  @Column(length = 64) String hideKey;
  LocalDate hiddenOn;
}
