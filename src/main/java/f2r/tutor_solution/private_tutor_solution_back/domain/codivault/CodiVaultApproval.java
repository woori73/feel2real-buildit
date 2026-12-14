package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 학원 PC가 인증서·홈택스·카드사 값을 꺼내기 전 원장 승인 한 번. 값은 없고 무엇을·어디서·왜만 있다.
 * PENDING → APPROVED / DENIED / EXPIRED(15분 무응답). 같은 날(KST) 같은 site는 자동 승인(autoApproved).
 */
@Entity
@Table(name = "codi_vault_approvals")
public class CodiVaultApproval {
  static final String PENDING = "PENDING";
  static final String APPROVED = "APPROVED";
  static final String DENIED = "DENIED";
  static final String EXPIRED = "EXPIRED";
  static final Duration WAIT = Duration.ofMinutes(15);

  @Id
  private String id;
  @Column(name = "academy_id", nullable = false)
  private Long academyId;
  @Column(name = "item_id", length = 36)
  private String itemId;
  @Column(nullable = false, length = 24)
  private String site;
  @Column(nullable = false, length = 40)
  private String purpose;
  @Column(name = "job_id", length = 36)
  private String jobId;
  @Column(nullable = false, length = 8)
  private String status;
  @Column(name = "auto_approved", nullable = false)
  private boolean autoApproved;
  @Column(nullable = false, length = 120)
  private String question;
  @Column(name = "requested_by", nullable = false, length = 80)
  private String requestedBy;
  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;
  @Column(name = "expires_at", nullable = false)
  private LocalDateTime expiresAt;
  @Column(name = "decided_at")
  private LocalDateTime decidedAt;
  @Column(name = "decided_by", length = 80)
  private String decidedBy;

  protected CodiVaultApproval() {}

  CodiVaultApproval(long academyId, String itemId, String site, String purpose, String jobId, String question,
      String requestedBy, LocalDateTime now) {
    this.id = UUID.randomUUID().toString();
    this.academyId = academyId;
    this.itemId = itemId;
    this.site = site;
    this.purpose = purpose;
    this.jobId = jobId;
    this.question = question;
    this.requestedBy = requestedBy;
    this.status = PENDING;
    this.createdAt = now;
    this.expiresAt = now.plus(WAIT);
  }

  /** 오늘 이미 원장이 승인한 site — 묻지 않고 승인으로 남긴다. */
  void autoApprove(LocalDateTime now) {
    decide(APPROVED, "AUTO", now);
    this.autoApproved = true;
  }

  void decide(String status, String actor, LocalDateTime now) {
    this.status = status;
    this.decidedBy = actor;
    this.decidedAt = now;
  }

  /** 15분 무응답이면 EXPIRED로 바꾸고 true. */
  boolean expireIfLate(LocalDateTime now) {
    if (!PENDING.equals(status) || now.isBefore(expiresAt)) return false;
    decide(EXPIRED, "SYSTEM", now);
    return true;
  }

  /** 값 꺼내기에 쓸 수 있는 승인: 승인됨 + 같은 site·목적 + (항목을 정했으면 같은 항목) + 오늘(KST) 승인. */
  boolean allows(String itemId, String site, String purpose, LocalDateTime now) {
    return allowsSite(site, purpose, now) && (this.itemId == null || this.itemId.equals(itemId));
  }

  /** 로그인 유지 열기에 쓸 수 있는 승인: 승인됨 + 같은 site·목적 + 오늘(KST) 승인. 어느 항목으로 받은 승인이든 사이트 기준. */
  boolean allowsSite(String site, String purpose, LocalDateTime now) {
    return APPROVED.equals(status) && this.site.equals(site) && this.purpose.equals(purpose)
        && decidedAt.toLocalDate().equals(now.toLocalDate());
  }

  public String getId() { return id; }
  public Long getAcademyId() { return academyId; }
  public String getItemId() { return itemId; }
  public String getSite() { return site; }
  public String getPurpose() { return purpose; }
  public String getJobId() { return jobId; }
  public String getStatus() { return status; }
  public boolean isAutoApproved() { return autoApproved; }
  public String getQuestion() { return question; }
  public String getRequestedBy() { return requestedBy; }
  public LocalDateTime getCreatedAt() { return createdAt; }
  public LocalDateTime getExpiresAt() { return expiresAt; }
  public LocalDateTime getDecidedAt() { return decidedAt; }
  public String getDecidedBy() { return decidedBy; }
}
