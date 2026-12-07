package f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 원장이 직접 로그인·동의해 연결한 유튜브 채널·인스타 계정. 토큰은 암호문만 저장한다. */
@Entity
@Table(name = "codi_channel_accounts")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChannelAccount {

  public enum Status { CONNECTED, EXPIRED, DISCONNECTED, ERROR }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_user_id", nullable = false)
  private Long ownerUserId;

  @Enumerated(EnumType.STRING)
  @Column(name = "platform", nullable = false, length = 20)
  private ChannelPlatform platform;

  @Column(name = "external_id", length = 100)
  private String externalId;

  @Column(name = "display_name", length = 150)
  private String displayName;

  @Column(name = "access_token_enc", columnDefinition = "TEXT")
  private String accessTokenEnc;

  @Column(name = "refresh_token_enc", columnDefinition = "TEXT")
  private String refreshTokenEnc;

  @Column(name = "token_expires_at")
  private LocalDateTime tokenExpiresAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private Status status;

  @Column(name = "last_error", length = 500)
  private String lastError;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  public static ChannelAccount of(Long ownerUserId, ChannelPlatform platform) {
    ChannelAccount a = new ChannelAccount();
    a.ownerUserId = ownerUserId;
    a.platform = platform;
    a.status = Status.DISCONNECTED;
    return a;
  }

  public boolean connected() {
    return status == Status.CONNECTED && accessTokenEnc != null;
  }

  @PrePersist
  void onCreate() {
    createdAt = ChannelTimes.now();
    updatedAt = createdAt;
  }

  @PreUpdate
  void onUpdate() {
    updatedAt = ChannelTimes.now();
  }
}
