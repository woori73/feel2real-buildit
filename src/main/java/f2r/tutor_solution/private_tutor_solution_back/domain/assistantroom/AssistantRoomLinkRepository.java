package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface AssistantRoomLinkRepository extends JpaRepository<AssistantRoomLink, Long> {
  Optional<AssistantRoomLink> findByTokenHash(String tokenHash);

  Optional<AssistantRoomLink> findByIdAndRoomId(Long id, Long roomId);

  List<AssistantRoomLink> findTop30ByRoomIdOrderByIdDesc(Long roomId);

  List<AssistantRoomLink> findByRoomIdAndLabelAndRevokedAtIsNull(Long roomId, String label);
}
