package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

interface InboxItems extends JpaRepository<InboxItem, String> {
  List<InboxItem> findByOwnerIdAndAcademyIdOrderByReceivedAtDescIdDesc(
      Long ownerId, Long academyId, org.springframework.data.domain.Pageable page);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select i from InboxItem i where i.id=:id")
  Optional<InboxItem> locked(String id);

  List<InboxItem> findTop100ByDiscardedAtBeforeAndStorageKeyIsNotNullOrderByDiscardedAt(
      Instant cutoff);
}
