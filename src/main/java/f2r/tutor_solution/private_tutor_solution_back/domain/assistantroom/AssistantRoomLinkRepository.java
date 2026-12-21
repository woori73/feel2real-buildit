package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface AssistantRoomLinkRepository extends JpaRepository<AssistantRoomLink, Long> {
  Optional<AssistantRoomLink> findByTokenHash(String tokenHash);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT l FROM AssistantRoomLink l WHERE l.tokenHash = :hash")
  Optional<AssistantRoomLink> lockByTokenHash(@Param("hash") String hash);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT l FROM AssistantRoomLink l WHERE l.id = :id")
  Optional<AssistantRoomLink> lockById(@Param("id") Long id);

  Optional<AssistantRoomLink> findByIdAndRoomId(Long id, Long roomId);

  List<AssistantRoomLink> findTop30ByRoomIdOrderByIdDesc(Long roomId);

  List<AssistantRoomLink> findByRoomIdAndLabelAndRevokedAtIsNull(Long roomId, String label);

  /** 방 하나의 아직 쓸 수 있는(안 꺼지고 안 만료된) 링크를 모두 끈다. 끈 개수. */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("UPDATE AssistantRoomLink l SET l.revokedAt = :now"
      + " WHERE l.roomId = :roomId AND l.revokedAt IS NULL AND l.expiresAt > :now")
  int revokeOpenForRoom(@Param("roomId") Long roomId, @Param("now") LocalDateTime now);

  /** 한 원장의 모든 방에서 아직 쓸 수 있는 링크를 모두 끈다(「모든 연결 끊기」). 끈 개수. */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("UPDATE AssistantRoomLink l SET l.revokedAt = :now WHERE l.revokedAt IS NULL AND l.expiresAt > :now"
      + " AND l.roomId IN (SELECT r.id FROM AssistantRoom r WHERE r.ownerUserId = :owner)")
  int revokeOpenForOwner(@Param("owner") Long ownerUserId, @Param("now") LocalDateTime now);
}
