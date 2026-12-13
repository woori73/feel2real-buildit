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

  /** 대화의 「승인 기다리는 초안 보여 줘」: 만료 전 승인 대기 초안(오래된 것부터). */
  List<CoordJob> findTop20ByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtAsc(Long userId, String status,
      java.time.LocalDateTime now);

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


  /**
   * 클라우드 작업자 호출이 아직 성공하지 못한 작업(호출 재시도용): 클라우드·아무 기기가 바로 가져갈 대기 제작 작업과 승인된 인강.
   * 성공 호출은 coord_job_events(actor DISPATCH)로 남는다.
   */
  @org.springframework.data.jpa.repository.Query(value = """
      SELECT j.* FROM coord_jobs j
      WHERE ((j.kind='PC_TASK' AND j.status='queued' AND j.source <> 'HOMETAX_DEMO'
              AND JSON_UNQUOTE(JSON_EXTRACT(j.plan_json, '$.preferredWorker')) IN ('CLOUD', 'ANY'))
          OR (j.kind='LECTURE' AND j.status='approved'))
        AND j.expires_at > :now
        AND NOT EXISTS (SELECT 1 FROM coord_job_events e WHERE e.job_id=j.job_id AND e.actor='DISPATCH')
      ORDER BY j.created_at, j.job_id LIMIT 20
      """, nativeQuery = true)
  List<CoordJob> findUndispatchedCloudJobs(@org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);

  /** 다시 연결·시험 성공 뒤 다시 부를 작업: 위와 같은 대상 중 아직 대기(인강은 승인) 상태인 것 전부(예전 호출 기록과 상관없이). */
  @org.springframework.data.jpa.repository.Query(value = """
      SELECT j.* FROM coord_jobs j
      WHERE ((j.kind='PC_TASK' AND j.status='queued' AND j.source <> 'HOMETAX_DEMO'
              AND JSON_UNQUOTE(JSON_EXTRACT(j.plan_json, '$.preferredWorker')) IN ('CLOUD', 'ANY'))
          OR (j.kind='LECTURE' AND j.status='approved'))
        AND j.expires_at > :now
      ORDER BY j.created_at, j.job_id LIMIT 20
      """, nativeQuery = true)
  List<CoordJob> findOpenCloudJobs(@org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);

  /** 제작 현황판: 최근에 맡긴 것부터 100건. */
  List<CoordJob> findTop100ByUserIdAndKindOrderByCreatedAtDesc(Long userId, String kind);

  /** 서버 작업자: 종류·상태별 오래된 순 작업(대기 작업 다시 시작·멈춘 작업 정리). */
  List<CoordJob> findTop20ByKindAndStatusAndUpdatedAtBeforeOrderByUpdatedAtAsc(String kind, String status,
      java.time.LocalDateTime before);
}
