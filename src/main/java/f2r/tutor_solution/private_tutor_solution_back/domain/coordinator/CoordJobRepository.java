package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoordJobRepository extends JpaRepository<CoordJob, String> {
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  Optional<CoordJob> findLockedByJobIdAndUserIdAndKindAndSource(String jobId, Long userId, String kind, String source);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  Optional<CoordJob> findLockedByJobIdAndKind(String jobId, String kind);

  @org.springframework.data.jpa.repository.Query(value = "SELECT user_id FROM users WHERE user_id=:id FOR UPDATE", nativeQuery = true)
  Long lockDraftOwner(@org.springframework.data.repository.query.Param("id") Long id);

  Optional<CoordJob> findByUserIdAndRequestId(Long userId, String requestId);
  boolean existsByBusinessIdAndRequestIdAndKindAndSourceAndStatus(
      Long businessId, String requestId, String kind, String source, String status);

  Optional<CoordJob> findFirstByUserIdAndBusinessIdAndKindAndStatusAndUpdatedAtGreaterThanEqualOrderByUpdatedAtDesc(
      Long userId, Long businessId, String kind, String status, java.time.LocalDateTime cutoff);

  List<CoordJob> findTop50ByUserIdOrderByCreatedAtDesc(Long userId);

  /** 코디 「먼저 알리기」: 아직 만료되지 않은 승인 대기 초안 수. */
  long countByUserIdAndStatusAndExpiresAtAfter(Long userId, String status, java.time.LocalDateTime now);

  List<CoordJob> findTop50ByUserIdAndKindOrderByCreatedAtAsc(Long userId, String kind);

  List<CoordJob> findTop50ByUserIdAndKindAndStatusInOrderByCreatedAtAsc(Long userId, String kind, List<String> status);

  List<CoordJob> findTop10ByUserIdAndKindAndStatusNotInOrderByCreatedAtDesc(Long userId, String kind, List<String> status);

  @org.springframework.data.jpa.repository.Query(value = """
      SELECT * FROM coord_jobs
      WHERE kind='PC_TASK' AND status IN ('queued', 'running')
        AND source <> 'HOMETAX_DEMO'
        AND (user_id=:workerId OR JSON_EXTRACT(plan_json, '$.academyId') > 0)
      ORDER BY created_at, job_id LIMIT 50
      """, nativeQuery = true)
  List<CoordJob> findCloudQueue(@org.springframework.data.repository.query.Param("workerId") Long workerId);
  @org.springframework.data.jpa.repository.Query(value = """
      SELECT * FROM coord_jobs WHERE kind='PC_TASK' AND source='HOMETAX_DEMO'
        AND status IN ('queued', 'running') AND JSON_EXTRACT(plan_json, '$.academyId')=:academy
        AND expires_at>:now ORDER BY created_at, job_id LIMIT 50
      """, nativeQuery=true)
  List<CoordJob> findHometaxQueue(@org.springframework.data.repository.query.Param("academy") long academy,
      @org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);


  /** 제작 현황판: 최근에 맡긴 것부터 100건. */
  List<CoordJob> findTop100ByUserIdAndKindOrderByCreatedAtDesc(Long userId, String kind);
}
