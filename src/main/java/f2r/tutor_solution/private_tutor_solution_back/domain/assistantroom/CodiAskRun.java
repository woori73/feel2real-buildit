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

/**
 * 코디 「비서들에게 묻기」 한 번(V1231). 원장이 승인한 질문 하나를 비서방에 올리고 휴대폰의 비서 앱들에 보낸 기록과 시간표.
 * ASKING(보내고 답을 기다림) → SUMMARIZING(종합 의견 쓰는 중) → DONE. 시각은 UTC 벽시계.
 */
@Entity
@Table(name = "codi_ask_runs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CodiAskRun {
  public enum Status { ASKING, SUMMARIZING, DONE }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_user_id", nullable = false)
  private Long ownerUserId;

  @Column(name = "academy_id", nullable = false)
  private Long academyId;

  @Column(name = "room_id")
  private Long roomId;

  @Column(name = "question_post_id")
  private Long questionPostId;

  @Column(nullable = false, length = 12)
  private String code;

  @Column(name = "request_id", nullable = false, length = 36)
  private String requestId;

  @Column(length = 1000)
  private String question;

  @Column(length = 24)
  private String category;

  @Column(nullable = false, length = 12)
  private String status;

  @Column(name = "wait_seconds", nullable = false)
  private Integer waitSeconds;

  @Column(name = "cap_seconds", nullable = false)
  private Integer capSeconds;

  @Column(name = "summary_text", columnDefinition = "TEXT")
  private String summaryText;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "first_dispatch_at")
  private LocalDateTime firstDispatchAt;

  @Column(name = "first_answer_at")
  private LocalDateTime firstAnswerAt;

  @Column(name = "all_answered_at")
  private LocalDateTime allAnsweredAt;

  @Column(name = "summary_started_at")
  private LocalDateTime summaryStartedAt;

  @Column(name = "summary_done_at")
  private LocalDateTime summaryDoneAt;

  @Column(name = "texts_cleared_at")
  private LocalDateTime textsClearedAt;

  /** 고른 방식(V1240): TOP2면 코디가 고른 두 곳에 함께 묻고 먼저 맞게 끝낸 답으로 바로 종합한다. null이면 예전처럼 모두 기다림. */
  @Column(length = 8)
  private String pick;

  /** TOP2에서 먼저 맞게 끝낸 비서 id(V1240). 이어서 할 일은 이 비서에게 맡긴다. */
  @Column(name = "winner_assistant_id", length = 40)
  private String winnerAssistantId;

  static final String TOP2 = "TOP2";

  static CodiAskRun start(long owner, long academy, long roomId, long questionPostId, String code, String requestId,
      String question, int waitSeconds, int capSeconds, LocalDateTime now) {
    var run = new CodiAskRun();
    run.ownerUserId = owner;
    run.academyId = academy;
    run.roomId = roomId;
    run.questionPostId = questionPostId;
    run.code = code;
    run.requestId = requestId;
    run.question = question;
    run.status = Status.ASKING.name();
    run.waitSeconds = waitSeconds;
    run.capSeconds = capSeconds;
    run.createdAt = now;
    return run;
  }

  void dispatched(LocalDateTime at) {
    if (firstDispatchAt == null) firstDispatchAt = at;
  }

  void answered(LocalDateTime at) {
    if (firstAnswerAt == null || at.isBefore(firstAnswerAt)) firstAnswerAt = at;
  }

  void allAnswered(LocalDateTime at) {
    if (allAnsweredAt == null) allAnsweredAt = at;
  }

  /** 종합 의견을 처음 시작하면 true(두 번 쓰지 않는다). */
  boolean beginSummary(LocalDateTime at) {
    if (summaryStartedAt != null) return false;
    summaryStartedAt = at;
    status = Status.SUMMARIZING.name();
    return true;
  }

  void finishSummary(String text, String category, LocalDateTime at) {
    summaryText = text;
    this.category = category;
    summaryDoneAt = at;
    status = Status.DONE.name();
  }

  /** 두 곳에 함께 묻는 일로 표시하고, 고를 때 쓴 분야를 미리 적는다(종합이 분야를 다시 정하면 그 값으로 바뀐다). */
  void top2(String categorySlug) {
    pick = TOP2;
    if (categorySlug != null) category = categorySlug;
  }

  boolean isTop2() {
    return TOP2.equals(pick);
  }

  /** 먼저 맞게 끝낸 비서를 적는다. 처음 적으면 true(두 번 바꾸지 않는다). */
  boolean win(String assistantId) {
    if (winnerAssistantId != null || assistantId == null) return false;
    winnerAssistantId = assistantId;
    return true;
  }

  /** 기다리는 시간 기준 시각: 첫 보내기(없으면 만든 때). */
  LocalDateTime clockStart() {
    return firstDispatchAt == null ? createdAt : firstDispatchAt;
  }
}
