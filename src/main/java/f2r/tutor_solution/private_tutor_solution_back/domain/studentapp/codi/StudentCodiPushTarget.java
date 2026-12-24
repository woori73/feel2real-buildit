package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 학생 휴대폰 하나의 알림 주소(V1263). 같은 휴대폰을 다른 학생이 쓰면 새 학생으로 바뀐다. */
@Entity
@Table(name = "student_codi_push")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentCodiPushTarget {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "push_id")
  private Long pushId;

  @Column(name = "business_id", nullable = false)
  private Long businessId;

  @Column(name = "student_id", nullable = false)
  private Long studentId;

  @Column(name = "endpoint", nullable = false, length = 1000)
  private String endpoint;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "endpoint_hash", nullable = false, length = 64)
  private String endpointHash;

  /** 마지막으로 알린 숙제(내용은 두지 않고 해시만). */
  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "homework_hash", length = 64)
  private String homeworkHash;

  @Column(name = "reminded_on")
  private LocalDate remindedOn;

  /** 마지막으로 알린 학원 예상문제의 배정 시각(V1267). 이보다 늦게 배정된 것이 있으면 알린다. */
  @Column(name = "exam_told_at")
  private LocalDateTime examToldAt;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  StudentCodiPushTarget(String endpoint, String endpointHash, LocalDateTime now) {
    this.endpoint = endpoint;
    this.endpointHash = endpointHash;
    this.createdAt = now;
  }

  boolean ownedBy(Long businessId, Long studentId) {
    return businessId.equals(this.businessId) && studentId.equals(this.studentId);
  }

  void owner(Long businessId, Long studentId, String homeworkHash, LocalDateTime examToldAt) {
    this.businessId = businessId;
    this.studentId = studentId;
    this.homeworkHash = homeworkHash;
    this.remindedOn = null;
    this.examToldAt = examToldAt;
  }

  void told(String homeworkHash) { this.homeworkHash = homeworkHash; }

  void examTold(LocalDateTime assignedAt) { this.examToldAt = assignedAt; }

  void reminded(LocalDate day) { this.remindedOn = day; }
}
