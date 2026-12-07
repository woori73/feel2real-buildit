package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "codi_memory_preferences")
class CodiMemoryPreference {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  String roomId;
  String category;
  boolean enabled;
  long ownerId;
  Instant changedAt;
  String noticeVersion;
}
