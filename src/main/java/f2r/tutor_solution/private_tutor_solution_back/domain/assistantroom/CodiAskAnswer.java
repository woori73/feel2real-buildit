package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 「비서들에게 묻기」의 비서 한 곳(V1231). 답 본문은 비서방 글(answer_post_id)에만 있고 여기에는 시간·길이·채택·평가만 둔다.
 * route HELPER: 코디 도우미가 그 앱에 지시를 넣고 보내기까지 누른다 · HANDOFF: 사용자가 [지시 채우기]를 눌러 그 앱에서 보낸다.
 * state WAITING → SENDING → SENT → ANSWERED, 또는 HANDOFF(사람이 보냄)·STOPPED(도우미가 멈춤)·TIMEOUT(상한까지 답 없음).
 */
@Entity
@Table(name = "codi_ask_answers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CodiAskAnswer {
  /** HELPER: 도우미가 지시를 보내고 그 비서가 비서방에 직접 답 · RELAY: 도우미가 앱에 묻고 답을 읽어 코디 전달로 옮김 · HANDOFF: 사람이 보냄. */
  public enum Route { HELPER, HANDOFF, RELAY }

  public enum State { WAITING, SENDING, SENT, HANDOFF, STOPPED, ANSWERED, TIMEOUT }

  public enum Adoption { ADOPTED, PARTIAL, NOT_USED }

  public enum Rating { UP, DOWN }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "run_id", nullable = false)
  private Long runId;

  @Column(name = "assistant_id", nullable = false, length = 40)
  private String assistantId;

  @Column(name = "assistant_name", nullable = false, length = 40)
  private String assistantName;

  @Column(nullable = false, length = 8)
  private String route;

  @Column(nullable = false, length = 12)
  private String state;

  @Column(length = 300)
  private String note;

  @Column(name = "dispatch_started_at")
  private LocalDateTime dispatchStartedAt;

  @Column(name = "sent_at")
  private LocalDateTime sentAt;

  @Column(name = "answer_post_id")
  private Long answerPostId;

  @Column(name = "answered_at")
  private LocalDateTime answeredAt;

  @Column(name = "answer_seconds")
  private Integer answerSeconds;

  @Column(name = "answer_length")
  private Integer answerLength;

  @Column(length = 10)
  private String adoption;

  @Column(name = "adoption_reason", length = 200)
  private String adoptionReason;

  @Column(length = 4)
  private String rating;

  @Column(name = "late_noticed", nullable = false)
  private boolean lateNoticed;

  static CodiAskAnswer of(long runId, String assistantId, String name, Route route, String note) {
    var answer = new CodiAskAnswer();
    answer.runId = runId;
    answer.assistantId = assistantId;
    answer.assistantName = name;
    answer.route = route.name();
    answer.state = (route == Route.HANDOFF ? State.HANDOFF : State.WAITING).name();
    answer.note = clip(note);
    return answer;
  }

  boolean answered() {
    return answerPostId != null;
  }

  void sending(LocalDateTime at) {
    state = State.SENDING.name();
    dispatchStartedAt = at;
  }

  void sent(LocalDateTime at) {
    if (answered()) return;
    state = State.SENT.name();
    sentAt = at;
  }

  /** 코디 도우미가 보내지 못함: 사람이 [지시 채우기]로 보내도록 HANDOFF로 돌린다(까닭은 note). */
  void stopped(String why) {
    if (answered()) return;
    state = State.STOPPED.name();
    route = Route.HANDOFF.name();
    note = clip(why);
  }

  /** 답 도착. 걸린 시간은 보내기 시작(없으면 묻기 시작)부터. */
  void arrived(long postId, LocalDateTime at, int length, LocalDateTime askedAt) {
    if (answered()) return;
    answerPostId = postId;
    answeredAt = at;
    answerLength = length;
    var from = dispatchStartedAt != null ? dispatchStartedAt : askedAt;
    answerSeconds = (int) Math.max(0, Duration.between(from, at).toSeconds());
    state = State.ANSWERED.name();
  }

  void timedOut() {
    if (!answered()) state = State.TIMEOUT.name();
  }

  void adopt(Adoption value, String reason) {
    adoption = value == null ? null : value.name();
    adoptionReason = reason == null ? null : clip(reason.strip());
  }

  void rate(Rating value) {
    rating = value == null ? null : value.name();
  }

  void noticeLate() {
    lateNoticed = true;
  }

  private static String clip(String text) {
    if (text == null) return null;
    return text.length() <= 200 ? text : text.substring(0, 199) + "…";
  }
}
