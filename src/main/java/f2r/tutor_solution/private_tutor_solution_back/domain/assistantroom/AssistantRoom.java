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

/** 비서방 하나(V1205). 원장 계정 단위. 시각은 UTC 벽시계로 저장한다. */
@Entity
@Table(name = "assistant_rooms")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssistantRoom {
  public enum Status { OPEN, CLOSED }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_user_id", nullable = false)
  private Long ownerUserId;

  @Column(nullable = false, length = 100)
  private String title;

  @Column(nullable = false, length = 1000)
  private String topic;

  @Column(nullable = false, length = 10)
  private String status;

  @Column(name = "request_id", length = 36)
  private String requestId;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  static AssistantRoom open(Long owner, String title, String topic, String requestId, LocalDateTime now) {
    var room = new AssistantRoom();
    room.ownerUserId = owner;
    room.title = title;
    room.topic = topic;
    room.status = Status.OPEN.name();
    room.requestId = requestId;
    room.createdAt = now;
    room.updatedAt = now;
    return room;
  }

  boolean isOpen() {
    return Status.OPEN.name().equals(status);
  }

  void close(LocalDateTime now) {
    status = Status.CLOSED.name();
    updatedAt = now;
  }

  void reopen(LocalDateTime now) {
    status = Status.OPEN.name();
    updatedAt = now;
  }

  /** 기본 방 정하기·옮기기에서만 요청 ID를 바꾼다(ensureDefault). */
  void assignRequestId(String requestId) {
    this.requestId = requestId;
  }

  void touch(LocalDateTime now) {
    updatedAt = now;
  }
}
