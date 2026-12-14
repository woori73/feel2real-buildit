package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import jakarta.persistence.*;
import java.time.Instant;

/** 전화 비서(ElevenLabs 에이전트) 통화가 끝난 뒤 코디 화면에 보여 줄 요약 카드 한 장. */
@Entity
@Table(name = "codi_call_summaries")
public class CodiCallSummary {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @Column(nullable = false, unique = true, length = 80)
  String conversationId;

  @Column(nullable = false)
  Long academyId;

  @Column(length = 80)
  String callerName;

  @Column(length = 500)
  String purpose;

  @Column(length = 120)
  String callbackTime;

  @Column(length = 2000)
  String summary;

  /** 발신 번호 뒷 4자리만. 전체 번호는 저장하지 않는다. */
  @Column(length = 4)
  String callerLast4;

  Instant callStartedAt;
  Integer durationSecs;

  @Column(nullable = false)
  Instant receivedAt;

  protected CodiCallSummary() {}

  CodiCallSummary(String conversationId, long academyId, CodiCallWebhook.Parsed parsed) {
    this.conversationId = conversationId;
    this.academyId = academyId;
    this.callerName = parsed.callerName();
    this.purpose = parsed.purpose();
    this.callbackTime = parsed.callbackTime();
    this.summary = parsed.summary();
    this.callerLast4 = parsed.callerLast4();
    this.callStartedAt = parsed.startedAt();
    this.durationSecs = parsed.durationSecs();
    this.receivedAt = Instant.now();
  }

  /** 화면 카드. */
  public record Card(Long id, String callerName, String purpose, String callbackTime, String summary,
      String callerLast4, Instant callStartedAt, Integer durationSecs, Instant receivedAt) {}

  Card card() {
    return new Card(id, callerName, purpose, callbackTime, summary, callerLast4, callStartedAt, durationSecs, receivedAt);
  }
}
