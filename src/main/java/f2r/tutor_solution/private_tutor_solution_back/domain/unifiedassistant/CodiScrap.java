package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 코디 스크랩 한 건: 원장이 기억하라고 한 화면의 캡처·요약. */
@Entity
@Table(name = "codi_scraps")
class CodiScrap {
  @Id
  @Column(length = 36)
  String id;

  long ownerId;
  long academyId;

  @Column(length = 120)
  String sourceApp;

  @Column(length = 200)
  String title;

  @Column(columnDefinition = "TEXT")
  String summary;

  boolean hasImage;

  Instant createdAt;
}

/** 스크랩 화면 사진(목록을 가볍게 하려고 따로 둔다). */
@Entity
@Table(name = "codi_scrap_images")
class CodiScrapImage {
  @Id
  @Column(length = 36)
  String scrapId;

  @Column(columnDefinition = "MEDIUMBLOB")
  byte[] jpeg;
}

interface CodiScrapImageRepository extends JpaRepository<CodiScrapImage, String> {}

interface CodiScrapRepository extends JpaRepository<CodiScrap, String> {
  List<CodiScrap> findTop200ByOwnerIdAndAcademyIdOrderByCreatedAtDesc(long ownerId, long academyId);
}
