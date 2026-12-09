package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "codi_delegations")
class CodiDelegation {
  @Id @Column(length=36) String id;
  long ownerId;
  long academyId;
  @Column(length=36) String conversationId;
  @Column(length=36) String cardId;
  int assistantSlot;
  @Column(length=32) String planSummary;
  Instant sentAt;
  @Column(length=12) String state;
  boolean notified;
  boolean dismissed;
  @Column(length=36) String returnId;
}
