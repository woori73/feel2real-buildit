package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 비서방 맡긴 일(V1222). 원장 승인 뒤 비서방에 올린 일 하나와 그 상태.
 * 요청됨(REQUESTED) → 진행 중(IN_PROGRESS, 비서에게 보냄) → 완료(DONE, 그 비서가 답글을 올림) / 실패(FAILED) / 시간 초과(TIMED_OUT).
 * 시간 초과 뒤에 답이 와도 완료로 바꾼다. 시각은 UTC 벽시계.
 */
@Entity
@Table(name = "assistant_tasks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssistantTask {
  public enum Status { REQUESTED, IN_PROGRESS, DONE, FAILED, TIMED_OUT }

  /** 원하는 결과: 글로 정리 · 파일 · 장부에 넣을 거래내역 파일. */
  public enum Output { TEXT, FILE, LEDGER_FILE }

  static final Set<String> OPEN = Set.of(Status.REQUESTED.name(), Status.IN_PROGRESS.name(), Status.TIMED_OUT.name());

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_user_id", nullable = false)
  private Long ownerUserId;

  @Column(name = "room_id", nullable = false)
  private Long roomId;

  @Column(name = "task_post_id", nullable = false)
  private Long taskPostId;

  @Column(nullable = false, length = 12)
  private String code;

  @Column(nullable = false, length = 20)
  private String assignee;

  @Column(nullable = false, length = 1000)
  private String instruction;

  @Column(name = "expected_output", nullable = false, length = 12)
  private String expectedOutput;

  @Column(nullable = false, length = 12)
  private String status;

  @Column(name = "result_post_id")
  private Long resultPostId;

  @Column(name = "request_id", nullable = false, length = 36)
  private String requestId;

  @Column(name = "due_at", nullable = false)
  private LocalDateTime dueAt;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  static AssistantTask requested(Long owner, Long roomId, Long postId, String code, String assignee, String instruction,
      Output output, String requestId, LocalDateTime due, LocalDateTime now) {
    var task = new AssistantTask();
    task.ownerUserId = owner;
    task.roomId = roomId;
    task.taskPostId = postId;
    task.code = code;
    task.assignee = assignee;
    task.instruction = instruction;
    task.expectedOutput = output.name();
    task.status = Status.REQUESTED.name();
    task.requestId = requestId;
    task.dueAt = due;
    task.createdAt = now;
    task.updatedAt = now;
    return task;
  }

  boolean open() {
    return OPEN.contains(status);
  }

  void move(Status next, LocalDateTime now) {
    status = next.name();
    updatedAt = now;
  }

  void done(Long postId, LocalDateTime now) {
    resultPostId = postId;
    move(Status.DONE, now);
  }

  /** 테스트용: 저장소가 붙이는 id. */
  void assignId(long value) {
    id = value;
  }
}
