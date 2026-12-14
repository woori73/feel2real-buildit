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

/** 비서방 글 첨부(V1219). 파일은 비공개 저장소에 두고 storageKey는 보관 기간이 지나면 비운다. 시각은 UTC 벽시계. */
@Entity
@Table(name = "assistant_room_attachments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssistantRoomAttachment {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "room_id", nullable = false)
  private Long roomId;

  @Column(name = "post_id", nullable = false)
  private Long postId;

  @Column(nullable = false, length = 180)
  private String filename;

  @Column(name = "content_type", nullable = false, length = 100)
  private String contentType;

  @Column(name = "byte_size", nullable = false)
  private long byteSize;

  @Column(nullable = false, length = 64)
  private String sha256;

  @Column(name = "storage_key", length = 500)
  private String storageKey;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "expires_at", nullable = false)
  private LocalDateTime expiresAt;

  static AssistantRoomAttachment of(Long roomId, Long postId, String filename, String contentType, long byteSize,
      String sha256, String storageKey, LocalDateTime now, LocalDateTime expiresAt) {
    var a = new AssistantRoomAttachment();
    a.roomId = roomId;
    a.postId = postId;
    a.filename = filename;
    a.contentType = contentType;
    a.byteSize = byteSize;
    a.sha256 = sha256;
    a.storageKey = storageKey;
    a.createdAt = now;
    a.expiresAt = expiresAt;
    return a;
  }

  boolean available(LocalDateTime now) {
    return storageKey != null && expiresAt.isAfter(now);
  }

  void expire() {
    storageKey = null;
  }
}
