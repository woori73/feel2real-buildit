package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "codi_agent_turns")
class CodiAgentTurn {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  String roomId;
  /** 턴이 속한 대화(V1215~V1217). 예전 대화는 방 id. */
  @Column(length = 36, nullable = false)
  String conversationId;
  String requestId;

  @Column(columnDefinition = "MEDIUMTEXT")
  String question;

  @Column(columnDefinition = "MEDIUMTEXT")
  String reply;

  @Column(columnDefinition = "MEDIUMTEXT")
  String decisions;

  @Column(columnDefinition = "json")
  String toolSteps;

  @Column(columnDefinition = "json")
  String viewCards;

  @Column(columnDefinition = "json")
  String attachmentSources;

  String model;
  Instant createdAt;
}
