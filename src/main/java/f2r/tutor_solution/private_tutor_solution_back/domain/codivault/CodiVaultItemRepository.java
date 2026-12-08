package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 모든 조회는 academyId를 함께 받는다(학원 격리). */
public interface CodiVaultItemRepository extends JpaRepository<CodiVaultItem, String> {
  List<CodiVaultItem> findByAcademyIdOrderByCreatedAtDesc(Long academyId);
  Optional<CodiVaultItem> findByIdAndAcademyId(String id, Long academyId);
}
