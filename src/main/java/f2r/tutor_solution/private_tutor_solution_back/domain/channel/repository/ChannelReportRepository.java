package f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelReport;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelReportRepository extends JpaRepository<ChannelReport, Long> {
  Optional<ChannelReport> findFirstByOwnerUserIdOrderByWeekStartDesc(Long ownerUserId);

  Optional<ChannelReport> findByOwnerUserIdAndWeekStart(Long ownerUserId, LocalDate weekStart);
}
