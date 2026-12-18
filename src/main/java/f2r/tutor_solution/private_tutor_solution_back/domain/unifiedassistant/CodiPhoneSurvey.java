package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 사용자별 「휴대폰 알아보기」 최신 한 벌(V1243). 기종·OS·설치 앱 이름 JSON과 Galaxy AI 기능 목록 JSON은 암호문으로만 둔다.
 * 사용자 본인만 읽고 지운다. 다른 비서·외부로 내보내지 않는다.
 */
@Entity
@Table(name = "codi_phone_surveys")
class CodiPhoneSurvey {
  @Id
  Long userId;

  @Column(columnDefinition = "MEDIUMBLOB")
  byte[] surveyEnc;

  @Column(columnDefinition = "BLOB")
  byte[] galaxyAiEnc;

  Instant collectedAt;

  Instant galaxyAiAt;
}

interface CodiPhoneSurveyRepository extends JpaRepository<CodiPhoneSurvey, Long> {}
