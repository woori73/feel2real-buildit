package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;

@Entity
@Table(name = "codi_agent_rooms")
class CodiAgentRoom {
  @Id
  @Column(length = 36)
  String id;

  @Column(name = "owner_id")
  long ownerId;

  @Column(name = "academy_id")
  long academyId;

  String inflightId;
  java.time.Instant inflightUntil;

  @Column(name = "grant_id")
  String grantId;

  /** 지금 대화(V1215). NULL이면 예전 대화 = 방 id. */
  @Column(name = "conversation_id", length = 36)
  String conversationId;
}
