package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface CodiOwnerAssistantRepository extends JpaRepository<CodiOwnerAssistant, Long> {
  List<CodiOwnerAssistant> findByOwnerUserIdOrderByIdAsc(Long ownerUserId);

  Optional<CodiOwnerAssistant> findByOwnerUserIdAndCatalogId(Long ownerUserId, String catalogId);

  Optional<CodiOwnerAssistant> findByIdAndOwnerUserId(Long id, Long ownerUserId);
}
