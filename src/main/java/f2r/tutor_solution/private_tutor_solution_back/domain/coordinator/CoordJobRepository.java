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


  @org.springframework.data.jpa.repository.Query(value =
      "SELECT academy_id FROM academies WHERE academy_id=:academy FOR UPDATE", nativeQuery = true)
  Long lockCloudAcademy(@org.springframework.data.repository.query.Param("academy") long academy);

  @org.springframework.data.jpa.repository.Query(value = """
      SELECT COUNT(*) FROM coord_jobs
      WHERE kind='CLOUD_BROWSER' AND source='CODI_APPROVAL' AND status='running'
        AND JSON_EXTRACT(plan_json, '$.academyId')=:academy AND updated_at>:stale
      """, nativeQuery = true)
  long cloudRunning(@org.springframework.data.repository.query.Param("academy") long academy,
      @org.springframework.data.repository.query.Param("stale") java.time.LocalDateTime stale);

  @org.springframework.data.jpa.repository.Query(value = """
      SELECT * FROM coord_jobs
      WHERE kind='CLOUD_BROWSER' AND source='CODI_APPROVAL' AND expires_at>:now
        AND status='approved'
        AND JSON_EXTRACT(plan_json, '$.academyId')=:academy
        AND JSON_UNQUOTE(JSON_EXTRACT(plan_json, '$.preferredWorker'))='CLOUD_BROWSER'
      ORDER BY created_at, job_id LIMIT 1 FOR UPDATE
      """, nativeQuery = true)
  Optional<CoordJob> nextCloudJob(@org.springframework.data.repository.query.Param("academy") long academy,
      @org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);

  @org.springframework.data.jpa.repository.Modifying
  @org.springframework.data.jpa.repository.Query(value = """
      UPDATE coord_jobs
      SET status='failed', cloud_worker_claim_hash=NULL, result_json='{"outcome":"FAILED"}',
          error='클라우드 워커 임대 시간이 지났습니다.', version=version+1, updated_at=:now
      WHERE kind='CLOUD_BROWSER' AND source='CODI_APPROVAL' AND status='running'
        AND updated_at<=:stale
        AND (:academy IS NULL OR JSON_EXTRACT(plan_json, '$.academyId')=:academy)
      """, nativeQuery = true)
  int failStaleCloudJobs(@org.springframework.data.repository.query.Param("academy") Long academy,
      @org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now,
      @org.springframework.data.repository.query.Param("stale") java.time.LocalDateTime stale);

  /** 제작 현황판: 최근에 맡긴 것부터 100건. */
  List<CoordJob> findTop100ByUserIdAndKindOrderByCreatedAtDesc(Long userId, String kind);
}
