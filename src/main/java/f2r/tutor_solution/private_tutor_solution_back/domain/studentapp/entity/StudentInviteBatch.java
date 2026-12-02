package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "student_invite_batches")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentInviteBatch {
  @Id @Column(name = "batch_id", length = 36, columnDefinition = "CHAR(36)")
  private String batchId;
  @Column(name = "business_id", nullable = false)
  private Long businessId;
  @Column(name = "assignment_id")
  private Long assignmentId;
  @Column(name = "exam_title")
  private String examTitle;
  @Column(name = "closes_at")
  private LocalDateTime closesAt;
  @Column(name = "expires_at", nullable = false)
  private LocalDateTime expiresAt;

  @Column(name = "link_expires_at", nullable = false)
  private LocalDateTime linkExpiresAt;

  public StudentInviteBatch(String batchId, Long businessId, Long assignmentId, String examTitle,
      LocalDateTime closesAt, LocalDateTime expiresAt, LocalDateTime linkExpiresAt) {
    this.batchId = batchId;
    this.businessId = businessId;
    this.assignmentId = assignmentId;
    this.examTitle = examTitle;
    this.closesAt = closesAt;
    this.expiresAt = expiresAt;
    this.linkExpiresAt = linkExpiresAt;
  }
}
