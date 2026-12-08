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
  /** PROFILE 칸(OWNER_NAME 등). */
  @Column(length = 32)
  private String field;
  /** SESSION 사이트 호스트(hometax.go.kr 등). */
  @Column(length = 100)
  private String site;
  /** SESSION 만료 시각(사이트 쿠키 만료와 90일 중 짧은 쪽). */
  @Column(name = "expires_at")
  private LocalDateTime expiresAt;
  @Column(name = "updated_at")
  private LocalDateTime updatedAt;
  /** 비밀번호·인증서·카드가 쓰일 사이트 묶음(HOMETAX·CARDSALES·CARD_*·ETC). 승인·목적 제한 기준. */
  @Column(name = "site_code", length = 24)
  private String siteCode;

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

  static CodiVaultItem lgPat(long academy, long owner) {
    var item = new CodiVaultItem(academy,CodiVaultKind.LG_PAT,"LG 청소기","연결됨",null,owner,LocalDateTime.now());
    item.id = UUID.nameUUIDFromBytes(("LG_THINQ:" + academy).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    item.site = item.siteCode = "LG_THINQ";
    return item;
  }

  static CodiVaultItem profile(long academyId, CodiVaultProfileField field, String label, String hint, long userId,
      LocalDateTime now) {
    CodiVaultItem item = new CodiVaultItem(academyId, CodiVaultKind.PROFILE, label, hint, null, userId, now);
    item.field = field.name();
    return item;
  }

  static CodiVaultItem session(long academyId, String site, String label, String hint, LocalDateTime expiresAt,
      long userId, LocalDateTime now) {
    CodiVaultItem item = new CodiVaultItem(academyId, CodiVaultKind.SESSION, label, hint, expiresAt.toLocalDate(), userId, now);
    item.site = site;
    item.expiresAt = expiresAt;
    return item;
  }

  /** 덮어쓰기: 같은 항목 id(같은 AAD)에 새 값을 봉인한다. 예전 값은 다시 보여 주지 않는다. */
  void overwrite(String label, String hint, LocalDateTime expiresAt, LocalDateTime now) {
    this.label = label;
    this.hint = hint;
    if (expiresAt != null) {
      this.expiresAt = expiresAt;
      this.expiresOn = expiresAt.toLocalDate();
    }
    this.updatedAt = now;
  }

  void siteCode(String code) {
    this.siteCode = code;
  }

  boolean expired(LocalDateTime now) {
    return expiresAt != null && !expiresAt.isAfter(now);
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
  public String getField() { return field; }
  public String getSite() { return site; }
  public LocalDateTime getExpiresAt() { return expiresAt; }
  public LocalDateTime getUpdatedAt() { return updatedAt; }
  public String getSiteCode() { return siteCode; }
}
