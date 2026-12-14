package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 학원별 금고 항목 켜기/끄기. 행이 없으면 모두 꺼짐. */
@Entity
@Table(name = "codi_vault_settings")
public class CodiVaultSetting {
  @Id
  @Column(name = "academy_id")
  private Long academyId;
  @Column(name = "password_enabled", nullable = false)
  private boolean passwordEnabled;
  @Column(name = "card_enabled", nullable = false)
  private boolean cardEnabled;
  @Column(name = "certificate_enabled", nullable = false)
  private boolean certificateEnabled;
  @Column(name = "updated_by", nullable = false)
  private Long updatedBy;
  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  protected CodiVaultSetting() {}

  CodiVaultSetting(long academyId) {
    this.academyId = academyId;
  }

  boolean enabled(CodiVaultKind kind) {
    return switch (kind) {
      case PASSWORD -> passwordEnabled;
      case CARD -> cardEnabled;
      case CERTIFICATE -> certificateEnabled;
      // 내 정보는 원장이 직접 적은 값이고, 로그인 유지는 사이트별 켜기/끄기(codi_vault_sites)를 따른다.
      case PROFILE, SESSION, LG_PAT -> true;
    };
  }

  void update(Boolean password, Boolean card, Boolean certificate, long userId, LocalDateTime now) {
    if (password != null) passwordEnabled = password;
    if (card != null) cardEnabled = card;
    if (certificate != null) certificateEnabled = certificate;
    updatedBy = userId;
    updatedAt = now;
  }

  Long getAcademyId() { return academyId; }
}
