package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * 사이트별 로그인 유지 켜기/끄기와 「다음부터 코디가 로그인할까요?」 묻기 상태. 값(쿠키)은 없다.
 * offerState: null(아직 저장 안 됨) → PENDING(물어볼 차례) → SHOWN(한 번 보여 줌) → YES/NO(답함).
 */
@Entity
@Table(name = "codi_vault_sites")
public class CodiVaultSite {
  static final String PENDING = "PENDING";
  static final String SHOWN = "SHOWN";
  static final String YES = "YES";
  static final String NO = "NO";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @Column(name = "academy_id", nullable = false)
  private Long academyId;
  @Column(nullable = false, length = 100)
  private String site;
  static final int LABEL_MAX = 60;
  @Column(nullable = false, length = LABEL_MAX)
  private String label;
  @Column(name = "keep_login", nullable = false)
  private boolean keepLogin = true;
  @Column(name = "offer_state", length = 8)
  private String offerState;
  @Column(name = "offered_at")
  private LocalDateTime offeredAt;
  @Column(name = "answered_at")
  private LocalDateTime answeredAt;
  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;
  /** 이 로그인 상태를 저장한 작업. 작업이 끝나면(jobs/{id}/finish) 비운다. */
  @Column(name = "last_job_id", length = 36)
  private String lastJobId;
  /** 「아니요」를 받았지만 작업이 아직 돌고 있어, 이 작업이 끝날 때 로그인 상태를 지운다. */
  @Column(name = "drop_job_id", length = 36)
  private String dropJobId;

  protected CodiVaultSite() {}

  CodiVaultSite(long academyId, String site, String label, LocalDateTime now) {
    this.academyId = academyId;
    this.site = site;
    this.label = label;
    this.updatedAt = now;
  }

  /** 첫 저장이면 한 번 물어볼 차례로 둔다. 이미 보여 줬거나 답했으면 다시 묻지 않는다. */
  void sessionSaved(String label, String jobId, LocalDateTime now) {
    this.label = label;
    this.lastJobId = jobId;
    if (offerState == null) offerState = PENDING;
    this.updatedAt = now;
  }

  void shown(LocalDateTime now) {
    this.offerState = SHOWN;
    this.offeredAt = now;
  }

  /** 「아니요」인데 저장한 작업이 아직 돌고 있으면 true — 로그인 상태는 그 작업이 끝날 때 지운다. */
  boolean answer(boolean yes, LocalDateTime now) {
    this.offerState = yes ? YES : NO;
    this.keepLogin = yes;
    this.answeredAt = now;
    this.updatedAt = now;
    this.dropJobId = yes ? null : lastJobId;
    return dropJobId != null;
  }

  /** 작업 끝. 지울 차례였으면 true. */
  boolean jobFinished(String jobId) {
    if (jobId.equals(lastJobId)) lastJobId = null;
    if (!jobId.equals(dropJobId)) return false;
    dropJobId = null;
    return true;
  }

  /** 시간이 지나도 작업 끝 신호가 없으면 정리하며 비운다. */
  void dropped() {
    this.dropJobId = null;
    this.lastJobId = null;
  }

  void keepLogin(boolean keep, LocalDateTime now) {
    this.keepLogin = keep;
    this.dropJobId = null;
    if (PENDING.equals(offerState)) this.offerState = keep ? YES : NO;
    this.updatedAt = now;
  }

  public Long getId() { return id; }
  public Long getAcademyId() { return academyId; }
  public String getSite() { return site; }
  public String getLabel() { return label; }
  public boolean isKeepLogin() { return keepLogin; }
  public String getOfferState() { return offerState; }
  public LocalDateTime getUpdatedAt() { return updatedAt; }
  public String getLastJobId() { return lastJobId; }
  public String getDropJobId() { return dropJobId; }
}
