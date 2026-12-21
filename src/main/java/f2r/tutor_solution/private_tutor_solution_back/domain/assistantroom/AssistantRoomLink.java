package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 비서 전용 글쓰기 링크(V1205). 토큰 원문은 저장하지 않고 SHA-256만 둔다. 시각은 UTC 벽시계. */
@Entity
@Table(name = "assistant_room_links")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssistantRoomLink {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "room_id", nullable = false)
  private Long roomId;

  @Column(nullable = false, length = 20)
  private String label;

  @Column(name = "token_hash", nullable = false, length = 64)
  private String tokenHash;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "expires_at", nullable = false)
  private LocalDateTime expiresAt;

  @Column(name = "revoked_at")
  private LocalDateTime revokedAt;

  /** 마지막으로 링크 화면을 열었거나 글을 쓴 시각(원장 목록 표시용). */
  @Column(name = "last_used_at")
  private LocalDateTime lastUsedAt;

  static AssistantRoomLink issue(Long roomId, String label, String tokenHash, LocalDateTime now, LocalDateTime expiresAt) {
    var link = new AssistantRoomLink();
    link.roomId = roomId;
    link.label = label;
    link.tokenHash = tokenHash;
    link.createdAt = now;
    link.expiresAt = expiresAt;
    return link;
  }

  boolean usable(LocalDateTime now) {
    return revokedAt == null && expiresAt.isAfter(now);
  }

  /** One-time browser enrollment: replace the setup ticket hash with a browser-session hash. */
  void bindPhoneBrowser(String sessionHash, LocalDateTime expiresAt) {
    this.tokenHash = sessionHash;
    this.expiresAt = expiresAt;
  }

  void used(LocalDateTime now) {
    lastUsedAt = now;
  }

  void revoke(LocalDateTime now) {
    if (revokedAt == null) revokedAt = now;
  }
}
