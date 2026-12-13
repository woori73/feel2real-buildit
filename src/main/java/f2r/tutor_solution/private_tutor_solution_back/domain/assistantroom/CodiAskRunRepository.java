package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface CodiAskRunRepository extends JpaRepository<CodiAskRun, Long> {
  Optional<CodiAskRun> findByIdAndOwnerUserId(Long id, Long ownerUserId);

  Optional<CodiAskRun> findByOwnerUserIdAndRequestId(Long ownerUserId, String requestId);

  boolean existsByOwnerUserIdAndCode(Long ownerUserId, String code);
}
