package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface AssistantRoomPostRepository extends JpaRepository<AssistantRoomPost, Long> {
  List<AssistantRoomPost> findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(Long roomId, Long afterId);

  Optional<AssistantRoomPost> findByRoomIdAndRequestId(Long roomId, String requestId);

  Optional<AssistantRoomPost> findByIdAndRoomId(Long id, Long roomId);

  void deleteByRoomId(Long roomId);

  boolean existsByRoomId(Long roomId);

  List<AssistantRoomPost> findTop500ByRoomIdOrderByIdAsc(Long roomId);

  long countByLinkIdAndCreatedAtAfter(Long linkId, java.time.LocalDateTime after);

  Optional<AssistantRoomPost> findFirstByRoomIdAndAuthorLabelAndAuthorKindOrderByIdDesc(
      Long roomId, String authorLabel, String authorKind);
}
