package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "tp_exam_versions")
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class TpExamVersion {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long versionId;
  private Long examId;
  private int versionNo;

  @Column(length = 64, columnDefinition = "CHAR(64)")
  private String contentHash;

  @Column(columnDefinition = "LONGTEXT")
  private String snapshotJson;
  private LocalDateTime createdAt;

  public TpExamVersion(Long examId, int versionNo, String contentHash, String snapshotJson,
      LocalDateTime createdAt) {
    this.examId = examId;
    this.versionNo = versionNo;
    this.contentHash = contentHash;
    this.snapshotJson = snapshotJson;
    this.createdAt = createdAt;
  }
}
