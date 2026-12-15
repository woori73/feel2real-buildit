package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "hit_reports")
class HitReport {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;
  Long businessId;
  String school;
  int grade;
  int examYear;
  int semester;
  @Enumerated(EnumType.STRING)
  HitReports.ExamType examType;
  String subject;
  int totalQuestions;
  @Enumerated(EnumType.STRING)
  HitReports.BasisType basisType = HitReports.BasisType.ALL;
  String basisNote;
  @Enumerated(EnumType.STRING)
  HitReports.Status status = HitReports.Status.DRAFT;
  String shareToken;
  @Column(columnDefinition = "TEXT")
  String trendSummary;
  @Column(columnDefinition = "TEXT")
  String preparedSummary;
  int preparedRounds;
  int preparedQuestions;
  @JdbcTypeCode(SqlTypes.JSON)
  HitReports.StudentSummary studentSummary;
  LocalDateTime confirmedAt;
  /** 원장이 「홈페이지에 공개」를 고른 시각. null이면 비공개(기본). */
  LocalDateTime publishedAt;
  Long confirmedBy;
  boolean deleted;
  @Version
  long revision;
  LocalDateTime createdAt;
  LocalDateTime updatedAt;
}
