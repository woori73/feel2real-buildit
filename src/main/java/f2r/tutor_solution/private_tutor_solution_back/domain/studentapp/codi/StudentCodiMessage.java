package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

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

/** 학원과 학생 한 명이 주고받는 글(V1271, 한 일 V1272). 보낸 쪽만 지울 수 있다. */
@Entity
@Table(name = "student_codi_messages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentCodiMessage {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "message_id")
  private Long messageId;

  @Column(name = "business_id", nullable = false)
  private Long businessId;

  @Column(name = "student_id", nullable = false)
  private Long studentId;

  @Column(name = "from_academy", nullable = false)
  private boolean fromAcademy;

  @Column(name = "body", nullable = false, length = 1000)
  private String body;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  /** 받는 쪽이 대화를 연 시각. */
  @Column(name = "read_at")
  private LocalDateTime readAt;

  /** 학생 휴대폰에 알린 시각(학원이 보낸 글만). */
  @Column(name = "notified_at")
  private LocalDateTime notifiedAt;

  /** 이 글이 알리는 일(HOMEWORK 등). 보통 글은 null. */
  @Column(name = "task_kind", length = 20)
  private String taskKind;

  /** 그 일을 적은 기록 번호(HOMEWORK = 숙제를 낸 수업 기록). */
  @Column(name = "task_ref_id")
  private Long taskRefId;

  /** 학원이 확인한 결과(DONE·PARTIAL). 확인 전이면 null. */
  @Column(name = "task_result", length = 20)
  private String taskResult;

  /** 코디가 쓴 글(V1275). 학원 쪽 글로 두어 학생에게 안 읽은 글로 세고, 화면에는 코디로 보인다. */
  @Column(name = "by_codi", nullable = false)
  private boolean byCodi;

  StudentCodiMessage(Long businessId, Long studentId, boolean fromAcademy, String body, LocalDateTime now) {
    this.businessId = businessId;
    this.studentId = studentId;
    this.fromAcademy = fromAcademy;
    this.body = body;
    this.createdAt = now;
  }

  StudentCodiMessage about(String kind, Long refId) {
    this.taskKind = kind;
    this.taskRefId = refId;
    return this;
  }

  /** 학생이 방금 쓴 글에 이어지는 답이라 휴대폰 알림은 따로 보내지 않는다. */
  static StudentCodiMessage fromCodi(Long businessId, Long studentId, String body, LocalDateTime now) {
    var m = new StudentCodiMessage(businessId, studentId, true, body, now);
    m.byCodi = true;
    m.notifiedAt = now;
    return m;
  }

  void checked(String result) { taskResult = result; }

  void read(LocalDateTime now) { if (readAt == null) readAt = now; }

  void notified(LocalDateTime now) { notifiedAt = now; }
}
