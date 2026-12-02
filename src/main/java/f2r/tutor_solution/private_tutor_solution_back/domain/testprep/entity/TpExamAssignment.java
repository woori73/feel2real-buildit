package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "tp_exam_assignments")
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class TpExamAssignment {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long assignmentId;
  private Long versionId;
  private Long businessId;
  private Long classId;
  private String cohortName;
  private LocalDateTime opensAt;
  private LocalDateTime closesAt;
  private Long createdBy;
  private LocalDateTime createdAt;

  @Column(length = 36)
  private String webRequestId;

  @Column(length = 64)
  private String webRequestHash;

  public TpExamAssignment(Long versionId, Long businessId, Long classId, String cohortName,
      LocalDateTime opensAt, LocalDateTime closesAt, Long createdBy, LocalDateTime createdAt,
      String webRequestId, String webRequestHash) {
    this.versionId = versionId;
    this.businessId = businessId;
    this.classId = classId;
    this.cohortName = cohortName;
    this.opensAt = opensAt;
    this.closesAt = closesAt;
    this.createdBy = createdBy;
    this.createdAt = createdAt;
    this.webRequestId = webRequestId;
    this.webRequestHash = webRequestHash;
  }
}
