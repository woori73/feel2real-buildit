package f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelSchedule;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChannelScheduleRepository extends JpaRepository<ChannelSchedule, Long> {
  List<ChannelSchedule> findByEnabledTrue();

  List<ChannelSchedule> findByOwnerUserIdOrderByIdAsc(Long ownerUserId);

  /** 같은 예약은 하루 한 번만 돈다(서버가 여러 대여도). 1이면 이번 호출이 차지했다. */
  @Modifying
  @Query("UPDATE ChannelSchedule s SET s.lastRunOn = :today WHERE s.id = :id AND (s.lastRunOn IS NULL OR s.lastRunOn < :today)")
  int claimRun(@Param("id") Long id, @Param("today") LocalDate today);
}
