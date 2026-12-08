package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodiVaultSiteRepository extends JpaRepository<CodiVaultSite, Long> {
  Optional<CodiVaultSite> findByAcademyIdAndSite(Long academyId, String site);
  List<CodiVaultSite> findByAcademyIdOrderBySiteAsc(Long academyId);
  List<CodiVaultSite> findByAcademyIdAndOfferState(Long academyId, String offerState);
  /** 「아니요」 뒤 작업 끝 신호가 오지 않은 사이트(모든 학원). */
  List<CodiVaultSite> findByDropJobIdIsNotNullAndAnsweredAtLessThanEqual(java.time.LocalDateTime before);
}
