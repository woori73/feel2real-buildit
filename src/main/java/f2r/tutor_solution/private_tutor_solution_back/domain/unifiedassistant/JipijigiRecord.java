package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 연결한 비서가 지피지기에서 찾은 질문 하나(SEARCH), 또는 해결됐는지 남긴 결과 하나(RESULT). V1261. 글은 가린 뒤에만 들어온다. */
@Entity
@Table(name = "codi_jipijigi_records")
class JipijigiRecord {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  Long userId;
  @Column(length = 80) String assistant;
  @Column(length = 10) String kind;
  @Column(length = 400) String question;
  /** 찾았거나 답에 쓴 지피지기 번호(쉼표). 비어 있는 SEARCH는 못 찾은 질문이다. */
  @Column(length = 200) String knowledgeIds;
  @Column(length = 10) String outcome;
  @Column(length = 1200) String note;
  Instant createdAt;

  protected JipijigiRecord() {}

  JipijigiRecord(long userId, String assistant, String kind, String question, String knowledgeIds, String outcome, String note, Instant createdAt) {
    this.userId = userId;
    this.assistant = assistant;
    this.kind = kind;
    this.question = question;
    this.knowledgeIds = knowledgeIds;
    this.outcome = outcome;
    this.note = note;
    this.createdAt = createdAt;
  }
}

interface JipijigiRecordRepository extends JpaRepository<JipijigiRecord, Long> {
  List<JipijigiRecord> findTop200ByCreatedAtAfterOrderByIdDesc(Instant after);

  long deleteByUserId(Long userId);

  /** 3년이 지난 줄과, 마지막으로 동의한 날에서 3년이 지난 회원의 줄을 지운다. */
  @Modifying
  @Query("DELETE FROM JipijigiRecord r WHERE r.createdAt < :before OR (EXISTS (SELECT 1 FROM CodiMemberConsent c WHERE c.userId = r.userId)"
      + " AND NOT EXISTS (SELECT 1 FROM CodiMemberConsent c WHERE c.userId = r.userId AND c.improveOk = true AND c.answeredAt >= :before))")
  int deleteExpired(@Param("before") Instant before);
}
