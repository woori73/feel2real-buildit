package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExamAssignment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TpExamAssignmentRepository extends JpaRepository<TpExamAssignment, Long> {
  Optional<TpExamAssignment> findByAssignmentIdAndBusinessId(Long assignmentId, Long businessId);
  List<TpExamAssignment> findByBusinessIdOrderByAssignmentIdDesc(Long businessId);
  Optional<TpExamAssignment> findByBusinessIdAndCreatedByAndWebRequestId(Long businessId, Long createdBy, String webRequestId);
}
