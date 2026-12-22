package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * 카페 감사회원이 「사용 기록 이용」에 답한 한 번(V1258). 고치지 않고 새 줄을 쌓으며, 가장 최근 줄이 지금 상태다.
 * 세 가지 모두 선택 동의이고, 하나도 고르지 않아도 코디는 똑같이 쓸 수 있다.
 */
@Entity
@Table(name = "codi_member_consents")
class CodiMemberConsent {
  /** 안내문의 뜻(쓰는 곳·항목·기간)이 바뀌면 올린다. 그러면 모든 회원에게 다시 묻는다. */
  static final int NOTICE_VERSION = 1;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  Long userId;
  int noticeVersion;
  /** 막힌 대화를 읽고 코디를 고치는 데. */
  boolean improveOk;
  /** 지원사업 신청서와 성과 자료에. */
  boolean reportOk;
  /** 코디 전용 AI를 가르치는 데. */
  boolean trainOk;
  Instant answeredAt;

  protected CodiMemberConsent() {}

  CodiMemberConsent(long userId, boolean improveOk, boolean reportOk, boolean trainOk, Instant answeredAt) {
    this.userId = userId;
    this.noticeVersion = NOTICE_VERSION;
    this.improveOk = improveOk;
    this.reportOk = reportOk;
    this.trainOk = trainOk;
    this.answeredAt = answeredAt;
  }

  /** 고른 칸 이름(화면의 체크 칸 name과 같다). */
  List<String> picked() {
    return Stream.of(improveOk ? "improve" : null, reportOk ? "report" : null, trainOk ? "train" : null)
        .filter(Objects::nonNull).toList();
  }
}

interface CodiMemberConsentRepository extends JpaRepository<CodiMemberConsent, Long> {
  Optional<CodiMemberConsent> findFirstByUserIdOrderByIdDesc(Long userId);

  /** 회원별 가장 최근 답만 센 수. */
  @Query("""
      SELECT COUNT(c) AS answered, COALESCE(SUM(CASE WHEN c.improveOk = true THEN 1 ELSE 0 END), 0) AS improve,
        COALESCE(SUM(CASE WHEN c.reportOk = true THEN 1 ELSE 0 END), 0) AS report,
        COALESCE(SUM(CASE WHEN c.trainOk = true THEN 1 ELSE 0 END), 0) AS train
      FROM CodiMemberConsent c WHERE c.id IN (SELECT MAX(l.id) FROM CodiMemberConsent l GROUP BY l.userId)""")
  Summary summary();

  interface Summary {
    long getAnswered();
    long getImprove();
    long getReport();
    long getTrain();
  }
}
