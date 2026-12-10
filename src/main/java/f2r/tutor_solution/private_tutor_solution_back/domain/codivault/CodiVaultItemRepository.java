package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 모든 조회는 academyId를 함께 받는다(학원 격리). */
public interface CodiVaultItemRepository extends JpaRepository<CodiVaultItem, String> {
  @org.springframework.data.jpa.repository.Query(value = "SELECT academy_id FROM academies WHERE academy_id = :academy FOR UPDATE", nativeQuery = true)
  Long lockAcademy(long academy);

  interface NoticeTarget {
    Long getAcademyId();
    String getSite();
    String getSiteCode();
  }

  @org.springframework.data.jpa.repository.Query("""
      select i.academyId as academyId, i.site as site, i.siteCode as siteCode from CodiVaultItem i where i.id = :id
      """)
  Optional<NoticeTarget> findNoticeTarget(@org.springframework.data.repository.query.Param("id") String id);

  List<CodiVaultItem> findByAcademyIdOrderByCreatedAtDesc(Long academyId);
  Optional<CodiVaultItem> findByIdAndAcademyId(String id, Long academyId);
  List<CodiVaultItem> findByAcademyIdAndKindOrderByCreatedAtAsc(Long academyId, CodiVaultKind kind);
  List<CodiVaultItem> findByAcademyIdAndKindAndField(Long academyId, CodiVaultKind kind, String field);
  Optional<CodiVaultItem> findFirstByAcademyIdAndKindAndSite(Long academyId, CodiVaultKind kind, String site);
  /** 만료된 로그인 유지 정리용(모든 학원). */
  List<CodiVaultItem> findByKindAndExpiresAtLessThanEqual(CodiVaultKind kind, java.time.LocalDateTime now);
}
