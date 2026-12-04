package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface GovSupportAnnouncementRepository extends JpaRepository<GovSupportAnnouncement, Long> {

  List<GovSupportAnnouncement> findBySourceAndExternalIdIn(String source, Collection<String> externalIds);

  List<GovSupportAnnouncement> findByFirstSeenAtGreaterThanEqualAndMatchedProfilesIsNotNull(LocalDateTime since);

  /** 마감일이 cutoff보다 이전인 공고를 물리 삭제한다(마감일을 모르는 공고는 지우지 않는다). */
  @Transactional
  @Modifying
  @Query("delete from GovSupportAnnouncement a where a.applyEndDate < :cutoff")
  int deleteClosedBefore(@Param("cutoff") LocalDate cutoff);
}
