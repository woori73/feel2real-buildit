package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface AssistantRoomAttachmentRepository extends JpaRepository<AssistantRoomAttachment, Long> {
  List<AssistantRoomAttachment> findByPostIdInOrderByIdAsc(Collection<Long> postIds);

  List<AssistantRoomAttachment> findByPostIdOrderByIdAsc(Long postId);

  List<AssistantRoomAttachment> findByRoomId(Long roomId);

  long countByPostId(Long postId);

  List<AssistantRoomAttachment> findTop100ByRoomIdInAndStorageKeyIsNotNullOrderByIdDesc(Collection<Long> roomIds);

  Optional<AssistantRoomAttachment> findByIdAndRoomId(Long id, Long roomId);

  List<AssistantRoomAttachment> findTop100ByExpiresAtBeforeAndStorageKeyIsNotNullOrderByExpiresAtAsc(LocalDateTime now);
}
