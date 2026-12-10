package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CodiVaultDailyNoticeRepository extends JpaRepository<CodiVaultDailyNotice, Long> {
  @Modifying
  @Query(value = """
      INSERT INTO codi_vault_daily_notices
        (academy_id, site, notice_day, event_count, blocked_count, next_attempt_at)
        VALUES (:academy, :site, :day, 1, :blocked, :at)
      ON DUPLICATE KEY UPDATE event_count = event_count + 1, blocked_count = blocked_count + :blocked
      """, nativeQuery = true)
  void countEvent(long academy, String site, LocalDate day, int blocked, LocalDateTime at);

  @Query(value = """
      SELECT * FROM codi_vault_daily_notices WHERE sent_at IS NULL AND next_attempt_at <= :now
      ORDER BY next_attempt_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
      """, nativeQuery = true)
  Optional<CodiVaultDailyNotice> claim(LocalDateTime now);
}
