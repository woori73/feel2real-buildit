package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;

/** 금고 값을 받을 수 있는 학원 PC. 토큰은 발급 때 한 번만 보여 주고 DB엔 sha256만 둔다. */
@Entity
@Table(name = "codi_vault_devices")
public class CodiVaultDevice {
  @Id
  private String id;
  @Column(name = "academy_id", nullable = false)
  private Long academyId;
  @Column(nullable = false, length = 40)
  private String name;
  @Column(name = "token_hash", nullable = false, length = 64, columnDefinition = "CHAR(64)")
  private String tokenHash;
  @Column(name = "created_by", nullable = false)
  private Long createdBy;
  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;
  @Column(name = "last_used_at")
  private LocalDateTime lastUsedAt;
  @Column(name = "revoked_at")
  private LocalDateTime revokedAt;

  protected CodiVaultDevice() {}

  CodiVaultDevice(long academyId, String name, String tokenHash, long userId, LocalDateTime now) {
    this.id = UUID.randomUUID().toString();
    this.academyId = academyId;
    this.name = name;
    this.tokenHash = tokenHash;
    this.createdBy = userId;
    this.createdAt = now;
  }

  void used(LocalDateTime now) { lastUsedAt = now; }
  void revoke(LocalDateTime now) { if (revokedAt == null) revokedAt = now; }
  boolean active() { return revokedAt == null; }

  public String getId() { return id; }
  public Long getAcademyId() { return academyId; }
  public String getName() { return name; }
  String getTokenHash() { return tokenHash; }
  public LocalDateTime getCreatedAt() { return createdAt; }
  public LocalDateTime getLastUsedAt() { return lastUsedAt; }
}
