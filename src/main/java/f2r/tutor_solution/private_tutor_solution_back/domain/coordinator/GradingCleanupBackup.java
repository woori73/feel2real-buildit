package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 채점 기록 정리(V1208 grading_cleanup_backups) 전 값 한 줄. 되돌리기에만 쓴다. */
@Entity
@Table(name = "grading_cleanup_backups")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GradingCleanupBackup {

  public static final String GRADING = "easy_grading_records";
  public static final String EXAM_RESULT = "student_exam_results";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "backup_id")
  private Long backupId;

  @Column(name = "batch_id", nullable = false, length = 36)
  private String batchId;

  @Column(name = "business_id", nullable = false)
  private Long businessId;

  @Column(name = "target_table", nullable = false, length = 30)
  private String targetTable;

  @Column(name = "row_id", nullable = false)
  private Long rowId;

  @Column(name = "status", length = 10)
  private String status;

  @Column(name = "total_count")
  private Integer totalCount;

  @Column(name = "correct_count")
  private Integer correctCount;

  @Column(name = "wrong_items", columnDefinition = "MEDIUMTEXT")
  private String wrongItems;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public GradingCleanupBackup(String batchId, Long businessId, String targetTable, Long rowId, String status,
      Integer totalCount, Integer correctCount, String wrongItems, LocalDateTime createdAt) {
    this.batchId = batchId;
    this.businessId = businessId;
    this.targetTable = targetTable;
    this.rowId = rowId;
    this.status = status;
    this.totalCount = totalCount;
    this.correctCount = correctCount;
    this.wrongItems = wrongItems;
    this.createdAt = createdAt;
  }
}
