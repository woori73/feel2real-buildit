package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface AssistantRoomRepository extends JpaRepository<AssistantRoom, Long> {
  List<AssistantRoom> findTop30ByOwnerUserIdOrderByUpdatedAtDescIdDesc(Long ownerUserId);

  List<AssistantRoom> findTop30ByOwnerUserIdAndStatusOrderByUpdatedAtDescIdDesc(Long ownerUserId, String status);

  Optional<AssistantRoom> findByIdAndOwnerUserId(Long id, Long ownerUserId);

  Optional<AssistantRoom> findByOwnerUserIdAndRequestId(Long ownerUserId, String requestId);
}
