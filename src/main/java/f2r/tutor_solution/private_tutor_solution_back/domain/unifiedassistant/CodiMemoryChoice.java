package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

@Entity
@Table(name = "codi_memory_choices")
class CodiMemoryChoice {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  long ownerId;
  long academyId;

  @Enumerated(EnumType.STRING)
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
  @Column(length = 16)
  CodiMemories.Category category;

  boolean enabled;
  String noticeVersion;
  Instant decidedAt;
}

interface CodiMemoryChoiceRepository extends JpaRepository<CodiMemoryChoice, Long> {
  Optional<CodiMemoryChoice> findFirstByOwnerIdAndAcademyIdAndCategoryOrderByIdDesc(
      long owner, long academy, CodiMemories.Category category);
}
