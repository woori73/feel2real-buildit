package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentCodiPushTargetRepository extends JpaRepository<StudentCodiPushTarget, Long> {
  java.util.List<StudentCodiPushTarget> findByBusinessIdAndStudentId(Long businessId, Long studentId);
  Optional<StudentCodiPushTarget> findByEndpointHash(String endpointHash);
}
