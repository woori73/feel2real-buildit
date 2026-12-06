package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface HitReportItemRepository extends JpaRepository<HitReportItem, Long> {
  List<HitReportItem> findByReportIdOrderByQuestionNo(Long reportId);
}
