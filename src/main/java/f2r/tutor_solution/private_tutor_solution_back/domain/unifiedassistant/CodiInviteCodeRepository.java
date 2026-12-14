package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodiInviteCodeRepository extends JpaRepository<CodiInviteCode, Long> {
  Optional<CodiInviteCode> findByCode(String code);
  boolean existsByCode(String code);
}
