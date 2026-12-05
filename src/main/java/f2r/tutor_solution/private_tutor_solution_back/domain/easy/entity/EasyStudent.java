package f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity;

import org.hibernate.annotations.DynamicUpdate;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonIgnore;
import f2r.tutor_solution.private_tutor_solution_back.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Easy 학생 원장 — 회계 내부 독립 운영. Wiki users와 연결하지 않는다.
 */
@Entity
@DynamicUpdate
@Table(name = "easy_students")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
public class EasyStudent extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "student_id")
  private Long studentId;

  @Column(name = "name", nullable = false, length = 30)
  private String name;

  @Column(name = "school", nullable = false, length = 100)
  private String school = "";

  @Column(name = "grade", nullable = false)
  private Byte grade;

  @Column(name = "phone", length = 20)
  private String phone;

  @Column(name = "parent_phone", length = 20)
  @Getter(AccessLevel.NONE)
  @JsonIgnore
  private String parentPhone; // Legacy column, cleared on migration or erasure.

  @Column(name="parent_phone_enc", columnDefinition="VARBINARY(256)")
  @Getter(AccessLevel.NONE)
  @JsonIgnore
  private byte[] parentPhoneEnc;
  @Column(name="parent_phone_last4", length=4, columnDefinition="CHAR(4)")
  private String parentPhoneLast4;
  @Column(name="parent_phone_source", length=10)
  private String parentPhoneSource;
  @Column(name="parent_phone_consent_at")
  private LocalDateTime parentPhoneConsentAt;
  @Column(name="parent_phone_updated_at")
  private LocalDateTime parentPhoneUpdatedAt;

  public String maskedParentPhone() { return parentPhoneLast4 == null ? null : "010-****-" + parentPhoneLast4; }
  public void confirmLegacyPhone(LocalDateTime now) {
    parentPhoneSource = "TUTOR";
    parentPhoneUpdatedAt = now;
  }

  public boolean hasParentPhone() { return parentPhoneEnc != null || parentPhone != null; }

  public void setBillingPhone(byte[] encrypted, String last4, String source, LocalDateTime consent,
      LocalDateTime updated) {
    parentPhone = null;
    parentPhoneEnc = encrypted;
    parentPhoneLast4 = last4;
    parentPhoneSource = source;
    parentPhoneConsentAt = consent;
    parentPhoneUpdatedAt = updated;
  }


  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 10)
  private EasyStudentStatus status = EasyStudentStatus.ENROLLED;

  @Column(name = "enrolled_on")
  private LocalDate enrolledOn;

  @Column(name = "monthly_fee")
  private Long monthlyFee;

  @Column(name = "memo", length = 500)
  private String memo;

  @Builder
  public EasyStudent(String name, String school, Byte grade, String phone,
      EasyStudentStatus status, LocalDate enrolledOn, String memo, Long monthlyFee) {
    this.monthlyFee = monthlyFee;
    this.name = name;
    this.school = school == null ? "" : school;
    this.grade = grade;
    this.phone = phone;
    this.status = status == null ? EasyStudentStatus.ENROLLED : status;
    this.enrolledOn = enrolledOn;
    this.memo = memo;
  }

  public void changeMonthlyFee(Long fee) {
    this.monthlyFee = fee;
  }

  public void update(String name, String school, Byte grade, String phone,
      EasyStudentStatus status, LocalDate enrolledOn, String memo) {
    this.name = name;
    this.school = school == null ? "" : school;
    this.grade = grade;
    this.phone = phone;
    if (status != null) {
      this.status = status;
      if (status == EasyStudentStatus.WITHDRAWN) setBillingPhone(null, null, null, null, null);
    }
    this.enrolledOn = enrolledOn;
    this.memo = memo;
  }
}
