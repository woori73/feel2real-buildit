package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface HitReportRepository extends JpaRepository<HitReport, Long> {
  List<HitReport> findByDeletedFalseAndBusinessIdInOrderByIdDesc(Collection<Long> businessIds);
  Optional<HitReport> findByIdAndDeletedFalse(Long id);
  Optional<HitReport> findByShareTokenAndStatusAndDeletedFalse(String token, HitReports.Status status);

  List<HitReport> findTop50ByPublishedAtIsNotNullAndStatusAndDeletedFalseOrderByPublishedAtDesc(HitReports.Status status);
  Optional<HitReport> findByIdAndPublishedAtIsNotNullAndStatusAndDeletedFalse(Long id, HitReports.Status status);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<HitReport> findLockedByIdAndDeletedFalse(Long id);
}
