package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

interface CodiAbsenceScheduleRepository extends JpaRepository<CodiAbsenceSchedule, Long> {
  Optional<CodiAbsenceSchedule> findByOwnerIdAndAcademyId(long owner, long academy);
  void deleteByOwnerIdAndAcademyId(long owner, long academy);

  @Query("select s.id from CodiAbsenceSchedule s where s.academyId=:academy and s.nextRun<=:now order by s.nextRun,s.id")
  List<Long> due(long academy, LocalDateTime now);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from CodiAbsenceSchedule s where s.id=:id")
  Optional<CodiAbsenceSchedule> lock(long id);

  @Modifying
  @Query(value = """
      INSERT INTO codi_absence_schedules(owner_id,academy_id,minute_of_day,next_run)
      VALUES (:owner,:academy,:minute,:next)
      ON DUPLICATE KEY UPDATE minute_of_day=:minute,next_run=:next
      """, nativeQuery = true)
  void schedule(long owner, long academy, int minute, LocalDateTime next);
}
