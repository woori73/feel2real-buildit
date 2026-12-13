package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 틀린 문항 함께 점검(V1212 student_exam_item_checks). 응시 기록 한 줄의 틀린 문항마다 한 줄.
 * 오답 이유·메모·점검 완료를 강사가 남기고, 학생은 자기 응시 해설에서 읽기만 한다. 지우는 기능은 없다.
 */
@Entity
@Table(name = "student_exam_item_checks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentExamItemCheck {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "check_id")
  private Long checkId;

  @Column(name = "result_id", nullable = false)
  private Long resultId;

  @Column(name = "question_id", nullable = false)
  private Long questionId;

  @Column(name = "order_no")
  private Integer orderNo;

  @Column(name = "reason", length = 16)
  private String reason;

  @Column(name = "memo", length = 300)
  private String memo;

  @Column(name = "done_by")
  private Long doneBy;

  @Column(name = "done_at")
  private LocalDateTime doneAt;

  @Column(name = "updated_by", nullable = false)
  private Long updatedBy;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  public StudentExamItemCheck(Long resultId, Long questionId, Integer orderNo, Long by, LocalDateTime now) {
    this.resultId = resultId;
    this.questionId = questionId;
    this.orderNo = orderNo;
    this.updatedBy = by;
    this.createdAt = now;
    this.updatedAt = now;
  }

  /** 이유·메모를 바꾼다(null이면 그대로 둔다). */
  public void note(String reason, String memo, Long by, LocalDateTime now) {
    if (reason != null) this.reason = reason;
    if (memo != null) this.memo = memo;
    this.updatedBy = by;
    this.updatedAt = now;
  }

  /** 점검 완료 표시를 켜거나 끈다. */
  public void markDone(boolean done, Long by, LocalDateTime now) {
    if (done && doneAt == null) {
      this.doneAt = now;
      this.doneBy = by;
    } else if (!done) {
      this.doneAt = null;
      this.doneBy = null;
    }
    this.updatedBy = by;
    this.updatedAt = now;
  }

  public boolean isDone() {
    return doneAt != null;
  }
}
