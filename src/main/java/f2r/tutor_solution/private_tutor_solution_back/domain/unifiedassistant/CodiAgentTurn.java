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
  /** 턴이 속한 대화(V1216~V1218). 예전 대화는 방 id. */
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

  /** 그 턴의 「기억했어요」 카드(V1234). 다시 그려도 카드와 [취소]가 남는다. */
  @Column(columnDefinition = "json")
  String memoryCards;

  String model;
  Instant createdAt;
}
