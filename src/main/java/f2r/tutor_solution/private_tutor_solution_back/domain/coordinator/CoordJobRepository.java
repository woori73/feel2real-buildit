package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoordJobRepository extends JpaRepository<CoordJob, String> {
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  Optional<CoordJob> findLockedByJobIdAndUserIdAndKindAndSource(String jobId, Long userId, String kind, String source);

  @org.springframework.data.jpa.repository.Query(value = "SELECT user_id FROM users WHERE user_id=:id FOR UPDATE", nativeQuery = true)
  Long lockDraftOwner(@org.springframework.data.repository.query.Param("id") Long id);

  Optional<CoordJob> findByUserIdAndRequestId(Long userId, String requestId);
  boolean existsByBusinessIdAndRequestIdAndKindAndSourceAndStatus(
      Long businessId, String requestId, String kind, String source, String status);

  List<CoordJob> findTop50ByUserIdOrderByCreatedAtDesc(Long userId);

  List<CoordJob> findTop50ByUserIdAndKindOrderByCreatedAtAsc(Long userId, String kind);

  /** 제작 현황판: 최근에 맡긴 것부터 100건. */
  List<CoordJob> findTop100ByUserIdAndKindOrderByCreatedAtDesc(Long userId, String kind);
}
