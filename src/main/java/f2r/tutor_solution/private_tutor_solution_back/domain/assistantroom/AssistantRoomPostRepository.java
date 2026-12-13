package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface AssistantRoomPostRepository extends JpaRepository<AssistantRoomPost, Long> {
  List<AssistantRoomPost> findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(Long roomId, Long afterId);

  /** 최신 글부터(id 내림차순) 한 쪽. (room_id, id) 색인을 거꾸로 읽어 필요한 만큼만 가져온다. */
  List<AssistantRoomPost> findByRoomIdOrderByIdDesc(Long roomId, Pageable page);

  /** beforeId보다 앞선 글을 최신 순으로 한 쪽(「이전 글 더 보기」). */
  List<AssistantRoomPost> findByRoomIdAndIdLessThanOrderByIdDesc(Long roomId, Long beforeId, Pageable page);

  Optional<AssistantRoomPost> findByRoomIdAndRequestId(Long roomId, String requestId);

  Optional<AssistantRoomPost> findByIdAndRoomId(Long id, Long roomId);

  void deleteByRoomId(Long roomId);

  boolean existsByRoomId(Long roomId);

  long countByLinkIdAndCreatedAtAfter(Long linkId, java.time.LocalDateTime after);

  Optional<AssistantRoomPost> findFirstByRoomIdAndAuthorLabelAndAuthorKindOrderByIdDesc(
      Long roomId, String authorLabel, String authorKind);

  /** 비서가 들어온 흔적 하나(글쓴이 이름 + MCP 클라이언트 이름, 링크면 링크 이름만). */
  interface ActivitySignal {
    String getLabel();

    String getClient();
  }

  /**
   * 사이드 메뉴 「활동 중」 표시(AssistantMenu): 이 사용자의 방에 바깥 비서가 글을 쓴 이름 + 한 번이라도 쓰인 비서 링크 이름. 쿼리 하나.
   * 원장·코디 글은 빼고, 코디가 대신 올린 비서 답(RELAYED)은 그 비서가 일한 흔적으로 센다.
   */
  @Query(value = """
      SELECT p.author_label AS label, p.mcp_client_name AS client
        FROM assistant_room_posts p JOIN assistant_rooms r ON r.id = p.room_id
       WHERE r.owner_user_id = :owner AND p.author_kind IN ('AI_CONNECTOR','AI_LINK','RELAYED')
       GROUP BY p.author_label, p.mcp_client_name
      UNION
      SELECT l.label AS label, NULL AS client
        FROM assistant_room_links l JOIN assistant_rooms r ON r.id = l.room_id
       WHERE r.owner_user_id = :owner AND l.last_used_at IS NOT NULL
      """, nativeQuery = true)
  List<ActivitySignal> activitySignals(@Param("owner") Long ownerUserId);
}
