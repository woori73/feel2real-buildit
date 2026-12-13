package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;

/** 코디 대화의 최근 사진(V1225). 방마다 최근 몇 장만 둔다. 읽기·쓰기는 CodiRecentImages가 JdbcTemplate로 한다. */
@Entity
@Table(name = "codi_agent_turn_images")
class CodiAgentTurnImage {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  @Column(length = 36, nullable = false)
  String roomId;

  long turnId;
  int position;

  @Column(length = 32, nullable = false)
  String mediaType;

  @Column(columnDefinition = "MEDIUMBLOB", nullable = false)
  byte[] bytes;

  Instant createdAt;
}
