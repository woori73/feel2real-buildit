package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;

@Entity
@Table(name = "codi_task_starts", uniqueConstraints = @UniqueConstraint(columnNames = {"card_id", "owner_id"}))
class CodiTaskStart {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
  @Column(name = "card_id", nullable = false, length = 64) String cardId;
  @Column(name = "owner_id", nullable = false) long ownerId;
}
