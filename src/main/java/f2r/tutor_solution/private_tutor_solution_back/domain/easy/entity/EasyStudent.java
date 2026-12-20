package f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity;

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
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Easy 학생 원장 — 회계 내부 독립 운영. Wiki users와 연결하지 않는다.
 */
@Entity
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

  /** 옛 평문 칸. 암호화 키가 있으면 비어 있고(→ parent_phone_enc), 다음 마이그레이션에서 지운다. */
  @Column(name = "parent_phone", length = 20)
  private String parentPhone;

  @Column(name = "parent_phone_enc", length = 256)
  private byte[] parentPhoneEnc;

  @Column(name = "parent_phone_last4", length = 4)
  private String parentPhoneLast4;

  /** 같은 번호 찾기용(HMAC, 번호로 되돌릴 수 없음). */
  @Column(name = "parent_phone_hash", length = 64)
  private String parentPhoneHash;

  /** TUTOR(원장 입력)·PARENT(학부모 입력)·LEGACY(옛 평문에서 옮김). */
  @Column(name = "parent_phone_source", length = 10)
  private String parentPhoneSource;

  /** 학부모가 동의한 목적. 예: "BILLING,ATTENDANCE". */
  @Column(name = "parent_phone_consent", length = 40)
  private String parentPhoneConsent;

  @Column(name = "parent_phone_consent_at")
  private LocalDateTime parentPhoneConsentAt;

  @Column(name = "parent_phone_updated_at")
  private LocalDateTime parentPhoneUpdatedAt;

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
      String parentPhone, EasyStudentStatus status, LocalDate enrolledOn, String memo, Long monthlyFee) {
    this.monthlyFee = monthlyFee;
    this.name = name;
    this.school = school == null ? "" : school;
    this.grade = grade;
    this.phone = phone;
    this.parentPhone = parentPhone;
    this.status = status == null ? EasyStudentStatus.ENROLLED : status;
    this.enrolledOn = enrolledOn;
    this.memo = memo;
  }

  public void changeMonthlyFee(Long fee) {
    this.monthlyFee = fee;
  }

  /** 학부모 번호는 여기서 바꾸지 않는다(→ ParentPhones). 퇴원하면 학부모 번호를 지운다. */
  public void update(String name, String school, Byte grade, String phone,
      EasyStudentStatus status, LocalDate enrolledOn, String memo) {
    this.name = name;
    this.school = school == null ? "" : school;
    this.grade = grade;
    this.phone = phone;
    if (status != null) {
      this.status = status;
    }
    if (this.status == EasyStudentStatus.WITHDRAWN) {
      clearParentPhone();
    }
    this.enrolledOn = enrolledOn;
    this.memo = memo;
  }

  public boolean hasParentPhone() {
    return parentPhoneEnc != null || (parentPhone != null && !parentPhone.isBlank());
  }

  /** 화면·응답용 가린 번호. 없으면 null. */
  public String maskedParentPhone() {
    String last4 = parentPhoneLast4;
    if (last4 == null && parentPhone != null) {
      String digits = parentPhone.replaceAll("\\D", "");
      last4 = digits.length() >= 4 ? digits.substring(digits.length() - 4) : null;
    }
    return last4 == null ? null : "****-" + last4;
  }

  /** 암호화해 저장(평문 칸은 비움). */
  public void storeParentPhone(byte[] enc, String last4, String hash, String source,
      String consent, LocalDateTime consentAt, LocalDateTime now) {
    this.parentPhone = null;
    this.parentPhoneEnc = enc;
    this.parentPhoneLast4 = last4;
    this.parentPhoneHash = hash;
    this.parentPhoneSource = source;
    this.parentPhoneConsent = consent;
    this.parentPhoneConsentAt = consentAt;
    this.parentPhoneUpdatedAt = now;
  }

  /** 암호화 키가 아직 없을 때만: 예전처럼 평문(숫자만) 저장. 키를 넣으면 시작할 때 암호화로 옮긴다. */
  public void storeParentPhonePlain(String digits, String source, String consent,
      LocalDateTime consentAt, LocalDateTime now) {
    storeParentPhone(null, null, null, source, consent, consentAt, now);
    this.parentPhone = digits;
  }

  public void clearParentPhone() {
    this.parentPhone = null;
    this.parentPhoneEnc = null;
    this.parentPhoneLast4 = null;
    this.parentPhoneHash = null;
    this.parentPhoneSource = null;
    this.parentPhoneConsent = null;
    this.parentPhoneConsentAt = null;
  }
}
