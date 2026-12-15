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

  /** 코디가 답을 확인한 표지(V1239, 쉼표로 잇는 낱말: off_topic·retried·no_source·handed). 글은 없다. */
  @Column(length = 100)
  private String checks;

  /** 코디가 대신 묻는 비서의 단계별 초(V1239, 예: found=7;sent=12;answer=41;posted=43, 실패 x, 확인 못함 ?). */
  @Column(length = 200)
  private String stages;

  /**
   * 이 답에 코디가 쓴 토큰(V1240). 비서 고르기의 셋째 기준. 지금 휴대폰 작업에는 토큰 세는 곳이 없어 늘 null이다
   * (세는 곳이 생기면 그 값만 넣는다. 지어낸 값은 넣지 않는다).
   */
  @Column(name = "codi_tokens")
  private Integer codiTokens;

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

  /** 확인 표지를 켜거나 끈다(같은 낱말은 한 번만). */
  void check(String token, boolean on) {
    var set = new java.util.LinkedHashSet<>(CodiAsk.tokens(checks));
    if (on) set.add(token);
    else set.remove(token);
    checks = set.isEmpty() ? null : String.join(",", set);
  }

  boolean checked(String token) {
    return CodiAsk.tokens(checks).contains(token);
  }

  /** 단계 하나를 적는다(같은 단계는 새 값으로). value: 초(숫자)·x(실패)·?(확인 못함). */
  void stage(String name, String value) {
    var map = CodiAsk.stageMap(stages);
    map.put(name, value);
    var out = new StringBuilder();
    map.forEach((k, v) -> out.append(out.isEmpty() ? "" : ";").append(k).append('=').append(v));
    stages = out.length() <= 200 ? out.toString() : out.substring(0, 200);
  }

  /** 보내기 시작부터 지금까지 초(시작 전이면 0). */
  long since(LocalDateTime at) {
    return dispatchStartedAt == null || at == null ? 0 : Math.max(0, Duration.between(dispatchStartedAt, at).toSeconds());
  }

  private static String clip(String text) {
    if (text == null) return null;
    return text.length() <= 200 ? text : text.substring(0, 199) + "…";
  }
}
