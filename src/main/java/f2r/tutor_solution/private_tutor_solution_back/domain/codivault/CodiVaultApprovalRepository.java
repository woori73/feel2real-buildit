package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 모든 학원 조회는 academyId를 함께 받는다(학원 격리). */
public interface CodiVaultApprovalRepository extends JpaRepository<CodiVaultApproval, String> {
  Optional<CodiVaultApproval> findByIdAndAcademyId(String id, Long academyId);
  Optional<CodiVaultApproval> findFirstByAcademyIdAndJobIdAndSiteAndPurposeAndItemIdIsNullOrderByCreatedAtDesc(
      Long academyId, String jobId, String site, String purpose);
  List<CodiVaultApproval> findByAcademyIdAndStatusOrderByCreatedAtAsc(Long academyId, String status);
  List<CodiVaultApproval> findTop30ByAcademyIdOrderByCreatedAtDesc(Long academyId);
  /** 오늘 원장이 직접 승인한 기록(자동 승인 제외). site를 빼면 그날 첫 승인인지 본다. */
  boolean existsByAcademyIdAndSiteAndStatusAndAutoApprovedFalseAndDecidedAtGreaterThanEqual(Long academyId, String site,
      String status, LocalDateTime since);
  boolean existsByAcademyIdAndStatusAndAutoApprovedFalseAndDecidedAtGreaterThanEqual(Long academyId, String status,
      LocalDateTime since);
  /** 15분이 지난 PENDING 정리(모든 학원). */
  List<CodiVaultApproval> findByStatusAndExpiresAtLessThanEqual(String status, LocalDateTime now);
}
