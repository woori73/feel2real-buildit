package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 금고 사용·삭제 기록. 값은 남기지 않고 무엇을·누가·왜만 남긴다. 전체 삭제 뒤에도 기록은 남는다. */
@Entity
@Table(name = "codi_vault_events")
public class CodiVaultEvent {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @Column(name = "academy_id", nullable = false)
  private Long academyId;
  @Column(name = "item_id", length = 36)
  private String itemId;
  @Enumerated(EnumType.STRING)
  @Column(length = 16)
  private CodiVaultKind kind;
  @Column(length = 60)
  private String label;
  @Column(nullable = false, length = 16)
  private String action;
  @Column(length = 40)
  private String purpose;
  @Column(name = "job_id", length = 36)
  private String jobId;
  @Column(nullable = false, length = 80)
  private String actor;
  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @jakarta.persistence.Transient
  private String noticeSite = CodiVaultSecurityNotices.VAULT;

  protected CodiVaultEvent() {}

  CodiVaultEvent(long academyId, CodiVaultItem item, String action, String purpose, String jobId, String actor,
      LocalDateTime now) {
    this.academyId = academyId;
    if (item != null) {
      this.itemId = item.getId();
      this.kind = item.getKind();
      this.label = item.getLabel();
      this.noticeSite = CodiVaultSecurityNotices.site(item.getSiteCode(), item.getSite());
    }
    this.action = action;
    this.purpose = purpose;
    this.jobId = jobId;
    this.actor = actor;
    this.createdAt = now;
  }

  /** 항목 하나가 아닌 묶음(「내 정보」 전체 읽기 등) 기록. */
  CodiVaultEvent(long academyId, CodiVaultKind kind, String label, String action, String purpose, String jobId,
      String actor, LocalDateTime now) {
    this(academyId, null, action, purpose, jobId, actor, now);
    this.kind = kind;
    this.label = label;
  }

  CodiVaultEvent forNotice(String site) {
    noticeSite = site;
    return this;
  }

  String noticeSite() { return noticeSite; }
  Long getAcademyId() { return academyId; }
  public Long getId() { return id; }
  public String getItemId() { return itemId; }
  public CodiVaultKind getKind() { return kind; }
  public String getLabel() { return label; }
  public String getAction() { return action; }
  public String getPurpose() { return purpose; }
  public String getJobId() { return jobId; }
  public String getActor() { return actor; }
  public LocalDateTime getCreatedAt() { return createdAt; }
}
