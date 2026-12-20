package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 학원 전용 코디 학생 설정(V1202 student_codi_profiles). 학생 번호와 익명 ID를 잇는 유일한 표다.
 * 나머지 기록(사용·제안·투표)은 익명 ID로만 남는다.
 */
@Entity
@Table(name = "student_codi_profiles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentCodiProfile {

  /** 동의 종류: 본인(만 14세 이상) · 보호자(학생 휴대폰에서 보호자 확인) · 학원 서면(원장이 동의서 받음). */
  public static final String SELF = "SELF";
  public static final String GUARDIAN = "GUARDIAN";
  public static final String ACADEMY_PAPER = "ACADEMY_PAPER";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "profile_id")
  private Long profileId;

  @Column(name = "business_id", nullable = false)
  private Long businessId;

  @Column(name = "student_id", nullable = false)
  private Long studentId;

  @Column(name = "anon_id", nullable = false, length = 16)
  private String anonId;

  @Column(name = "nickname", length = 20)
  private String nickname;

  /** 반영된 기능에 「○○ 학생 제안」으로 별명을 보여도 된다는 동의. */
  @Column(name = "credit_ok", nullable = false)
  private boolean creditOk;

  /** 새 기능 시험(베타) 참여. */
  @Column(name = "beta_ok", nullable = false)
  private boolean betaOk;

  /** 홍보용 성과 요약(숫자·사례만)에 포함해도 된다는 동의. */
  @Column(name = "promo_ok", nullable = false)
  private boolean promoOk;

  @Column(name = "consent_kind", length = 16)
  private String consentKind;

  @Column(name = "consent_at")
  private LocalDateTime consentAt;

  @Column(name = "exam_title", length = 60)
  private String examTitle;

  @Column(name = "exam_date")
  private LocalDate examDate;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "first_use_at")
  private LocalDateTime firstUseAt;

  /** 원장이 학생별로 켜고 끈 기능("+KEY,-KEY", 기본값과 다른 것만). null이면 모두 기본값. */
  @Column(name = "feature_flags", length = 200)
  private String featureFlags;

  public StudentCodiProfile(Long businessId, Long studentId, String anonId, LocalDateTime now) {
    this.businessId = businessId;
    this.studentId = studentId;
    this.anonId = anonId;
    this.createdAt = now;
  }

  public boolean consented() {
    return consentKind != null;
  }

  public void consent(String kind, LocalDateTime now) {
    this.consentKind = kind;
    this.consentAt = now;
  }

  public void markFirstUse(LocalDateTime now) {
    if (firstUseAt == null) firstUseAt = now;
  }

  public void update(String nickname, boolean creditOk, boolean betaOk, boolean promoOk, String examTitle, LocalDate examDate) {
    this.nickname = nickname;
    this.promoOk = promoOk;
    this.creditOk = creditOk && nickname != null;
    this.betaOk = betaOk;
    this.examTitle = examTitle;
    this.examDate = examDate;
  }

  public boolean featureOn(String key) {
    return StudentCodiFeatures.on(featureFlags, key);
  }

  public void setFeature(String key, boolean on) {
    this.featureFlags = StudentCodiFeatures.withSwitch(featureFlags, key, on);
  }

  /** 학생이 기록을 지우면 새 익명 ID로 바꿔 지운 기록과 이어지지 않게 한다. */
  public void rotateAnonId(String anonId) {
    this.anonId = anonId;
  }
}
