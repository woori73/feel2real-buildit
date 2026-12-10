package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;

@Entity
@Table(name = "codi_vault_daily_notices")
@Getter
class CodiVaultDailyNotice {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @Column(nullable = false)
  private Long academyId;
  @Column(nullable = false, length = 253)
  private String site;
  @Column(nullable = false)
  private LocalDate noticeDay;
  @Column(nullable = false)
  private long eventCount;
  @Column(nullable = false)
  private long blockedCount;
  @Column(nullable = false)
  private LocalDateTime nextAttemptAt;
  @Column
  private LocalDateTime sentAt;

  protected CodiVaultDailyNotice() {}

  void sent(LocalDateTime now) {
    sentAt = now;
  }

  void defer(LocalDateTime now) {
    nextAttemptAt = now.plusMinutes(10);
  }
}
