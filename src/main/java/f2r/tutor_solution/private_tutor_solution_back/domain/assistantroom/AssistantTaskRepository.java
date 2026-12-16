package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface AssistantTaskRepository extends JpaRepository<AssistantTask, Long> {
  Optional<AssistantTask> findByOwnerUserIdAndRequestId(Long ownerUserId, String requestId);

  boolean existsByOwnerUserIdAndCode(Long ownerUserId, String code);

  Optional<AssistantTask> findByIdAndOwnerUserId(Long id, Long ownerUserId);

  List<AssistantTask> findTop20ByOwnerUserIdOrderByIdDesc(Long ownerUserId);

  List<AssistantTask> findByRoomIdAndStatusIn(Long roomId, Collection<String> status);

  List<AssistantTask> findTop20ByOwnerUserIdAndUpdatedAtAfterOrderByIdDesc(Long ownerUserId, LocalDateTime after);

  /** 코디가 비서 앱을 찾아가 넘기거나 답을 가져올 열린 일(기한 전). */
  List<AssistantTask> findTop100ByStatusInAndDueAtAfterOrderByIdAsc(Collection<String> status, LocalDateTime now);
}
