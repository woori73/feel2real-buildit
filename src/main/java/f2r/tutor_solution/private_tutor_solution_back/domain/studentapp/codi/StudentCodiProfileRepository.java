package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentCodiProfileRepository extends JpaRepository<StudentCodiProfile, Long> {
  Optional<StudentCodiProfile> findByBusinessIdAndStudentId(Long businessId, Long studentId);

  List<StudentCodiProfile> findByBusinessId(Long businessId);

  List<StudentCodiProfile> findByAnonIdIn(List<String> anonIds);
}
