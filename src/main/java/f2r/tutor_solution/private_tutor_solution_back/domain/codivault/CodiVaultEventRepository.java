package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodiVaultEventRepository extends JpaRepository<CodiVaultEvent, Long> {
  List<CodiVaultEvent> findByAcademyIdOrderByCreatedAtDescIdDesc(Long academyId, Pageable page);
  long countByAcademyIdAndActionAndCreatedAtGreaterThanEqual(Long academyId, String action, java.time.LocalDateTime since);
}
