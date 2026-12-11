package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 「열쇠 한곳」 한 줄. 값은 금고 키 AES-GCM 암호문만 둔다. cipherText가 null이면 지운 상태(서버 환경변수 사용). */
@Entity
@Table(name = "service_keys")
public class ServiceKeySecret {
  @Id
  @Column(name = "key_name", length = 64)
  private String keyName;
  @Column(name = "key_version", nullable = false)
  private int keyVersion;
  @Column(name = "cipher_text", columnDefinition = "TEXT")
  private String cipherText;
  @Column(name = "updated_by", nullable = false)
  private Long updatedBy;
  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;
  @Column(name = "github_synced_at")
  private LocalDateTime githubSyncedAt;
  @Column(name = "github_status", length = 200)
  private String githubStatus;

  protected ServiceKeySecret() {}

  ServiceKeySecret(ServiceKey key) {
    this.keyName = key.name();
  }

  /** 금고 키 봉인 때 묶는 AAD. 다른 열쇠 줄로 암호문을 옮겨 붙이면 열리지 않는다. */
  static String aad(String keyName) {
    return "service-key:v1:" + keyName;
  }

  void seal(String sealed, int version, long userId, LocalDateTime now) {
    this.cipherText = sealed;
    this.keyVersion = version;
    this.updatedBy = userId;
    this.updatedAt = now;
    this.githubSyncedAt = null;
    this.githubStatus = null;
  }

  void clear(long userId, LocalDateTime now) {
    this.cipherText = null;
    this.updatedBy = userId;
    this.updatedAt = now;
  }

  void github(String status, LocalDateTime syncedAt) {
    this.githubStatus = status;
    this.githubSyncedAt = syncedAt;
  }

  boolean hasValue() { return cipherText != null && !cipherText.isEmpty(); }
  String getKeyName() { return keyName; }
  String getCipherText() { return cipherText; }
  LocalDateTime getUpdatedAt() { return updatedAt; }
  LocalDateTime getGithubSyncedAt() { return githubSyncedAt; }
  String getGithubStatus() { return githubStatus; }
}
