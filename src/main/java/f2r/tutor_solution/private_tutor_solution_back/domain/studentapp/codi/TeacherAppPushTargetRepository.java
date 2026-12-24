package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeacherAppPushTargetRepository extends JpaRepository<TeacherAppPushTarget, Long> {
  List<TeacherAppPushTarget> findByBusinessId(Long businessId);

  List<TeacherAppPushTarget> findByEndpointHash(String endpointHash);
}
