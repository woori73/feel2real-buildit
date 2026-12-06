package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 정부 지원 공고 수집 1회의 결과(받은 건수·새 건수·결과·실패 사유). 키·요청 주소는 남기지 않는다. */
@Entity
@Table(name = "gov_support_collection_runs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GovSupportCollectionRun {

  public enum Status { OK, FAILED, SKIPPED }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 20)
  private String source;

  @Column(name = "started_at", nullable = false)
  private LocalDateTime startedAt;

  @Column(name = "finished_at")
  private LocalDateTime finishedAt;

  @Column(name = "received_count", nullable = false)
  private int receivedCount;

  @Column(name = "new_count", nullable = false)
  private int newCount;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private Status status;

  @Column(name = "error_message", length = 500)
  private String errorMessage;

  public GovSupportCollectionRun(String source, LocalDateTime startedAt, LocalDateTime finishedAt, Status status,
      int receivedCount, int newCount, String errorMessage) {
    this.source = source;
    this.startedAt = startedAt;
    this.finishedAt = finishedAt;
    this.status = status;
    this.receivedCount = receivedCount;
    this.newCount = newCount;
    this.errorMessage = GovSupportAnnouncement.cut(errorMessage, 500);
  }
}
