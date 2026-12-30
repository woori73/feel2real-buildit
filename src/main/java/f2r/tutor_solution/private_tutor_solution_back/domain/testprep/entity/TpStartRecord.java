package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** SAT·AP 「처음부터」 푼 기록. 회원 한 명에 한 줄이고, 내용은 화면이 만든 JSON이다. */
@Entity
@Table(name = "tp_start_records")
@Getter
@AllArgsConstructor
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class TpStartRecord {

  @Id
  private Long userId;

  @Column(name = "state_json", columnDefinition = "TEXT", nullable = false)
  private String stateJson;

  @Column(nullable = false)
  private LocalDateTime updatedAt;
}
