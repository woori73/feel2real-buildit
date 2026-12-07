package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** 금고 항목. 값은 cipher_text(AES-GCM 봉투)에만 있고, 평문 칸에는 이름·뒷자리·만료일 같은 메타만 둔다. */
@Entity
@Table(name = "codi_vault_items")
public class CodiVaultItem {
  @Id
  private String id;
  @Column(name = "academy_id", nullable = false)
  private Long academyId;
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private CodiVaultKind kind;
  @Column(nullable = false, length = 60)
  private String label;
  @Column(nullable = false, length = 40)
  private String hint;
  @Column(name = "expires_on")
  private LocalDate expiresOn;
  @Column(name = "key_version", nullable = false)
  private int keyVersion;
  @Column(name = "cipher_text", nullable = false, columnDefinition = "MEDIUMTEXT")
  private String cipherText;
  @Column(name = "created_by", nullable = false)
  private Long createdBy;
  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;
  @Column(name = "last_used_at")
  private LocalDateTime lastUsedAt;

  protected CodiVaultItem() {}

  CodiVaultItem(long academyId, CodiVaultKind kind, String label, String hint, LocalDate expiresOn,
      long userId, LocalDateTime now) {
    this.id = UUID.randomUUID().toString();
    this.academyId = academyId;
    this.kind = kind;
    this.label = label;
    this.hint = hint;
    this.expiresOn = expiresOn;
    this.createdBy = userId;
    this.createdAt = now;
  }

  /** 암호문의 AAD. 학원·종류·항목 id가 바뀌면 열리지 않는다. */
  String aad() {
    return "codi-vault:v1:" + academyId + ":" + kind + ":" + id;
  }

  void seal(String cipherText, int keyVersion) {
    this.cipherText = cipherText;
    this.keyVersion = keyVersion;
  }

  void used(LocalDateTime now) {
    lastUsedAt = now;
  }

  public String getId() { return id; }
  public Long getAcademyId() { return academyId; }
  public CodiVaultKind getKind() { return kind; }
  public String getLabel() { return label; }
  public String getHint() { return hint; }
  public LocalDate getExpiresOn() { return expiresOn; }
  String getCipherText() { return cipherText; }
  public LocalDateTime getCreatedAt() { return createdAt; }
  public LocalDateTime getLastUsedAt() { return lastUsedAt; }
}
