package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Entity
@Table(name = "codi_person_memories")
class CodiPersonMemory {
  @Id
  @Column(length = 36)
  String id;

  long ownerId;
  long academyId;

  @Enumerated(EnumType.STRING)
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
  @Column(length = 16)
  CodiMemories.Category category;

  String subject;

  @Column(columnDefinition = "BLOB")
  byte[] noteEnc;

  Instant updatedAt;

  String cipherContext() {
    return "codi-person-memory/v1/" + academyId + "/" + id + "/" + category.name();
  }
}

interface CodiMemoryRepository extends JpaRepository<CodiPersonMemory, String> {
  @Query(value = "SELECT user_id FROM users WHERE user_id=:owner FOR UPDATE", nativeQuery = true)
  Long lockOwner(@Param("owner") long owner);

  List<CodiPersonMemory> findByOwnerIdAndAcademyIdOrderByUpdatedAtDescIdAsc(
      long owner, long academy);

  Optional<CodiPersonMemory> findByIdAndOwnerIdAndAcademyId(String id, long owner, long academy);

  void deleteByOwnerIdAndAcademyIdAndCategory(
      long owner, long academy, CodiMemories.Category category);
}
