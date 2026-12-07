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
  String requestId;

  @Column(columnDefinition = "MEDIUMTEXT")
  String question;

  @Column(columnDefinition = "MEDIUMTEXT")
  String reply;

  @Column(columnDefinition = "MEDIUMTEXT")
  String decisions;

  String model;
  @Column(length=64) String memoryCategory;
  @Column(columnDefinition="MEDIUMBLOB") byte[] privateMemory;
  Instant createdAt;
}
