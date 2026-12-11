package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;

/** 코디 대화의 자동 압축 요약(V1201, V1216~V1218부터 대화마다 한 행). 읽기·쓰기는 CodiCompaction이 JdbcTemplate로 한다. */
@Entity
@Table(name = "codi_agent_compactions")
class CodiAgentCompaction {
  @Id
  @Column(length = 36)
  String conversationId;

  @Column(length = 36)
  String roomId;

  long throughTurnId;

  @Column(columnDefinition = "MEDIUMTEXT")
  String summary;

  String model;
  Instant updatedAt;
}
