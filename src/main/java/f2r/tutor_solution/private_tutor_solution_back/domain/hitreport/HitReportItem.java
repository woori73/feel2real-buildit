package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "hit_report_items")
class HitReportItem {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;
  Long reportId;
  int questionNo;
  String questionType;
  String note;
  boolean inBasis = true;
  @Enumerated(EnumType.STRING)
  HitReports.Verdict verdict = HitReports.Verdict.UNVERIFIED;
  @Enumerated(EnumType.STRING)
  HitReports.Verdict suggestedVerdict;
  Integer suggestedRound;
  Integer suggestedQuestion;
  String suggestedType;
  Integer evidenceRound;
  Integer evidenceQuestion;
  String evidenceType;
  Long decidedBy;
  LocalDateTime decidedAt;
}
