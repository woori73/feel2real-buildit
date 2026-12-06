package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "coord_grading_events")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class CoordGradingEvent {
  @Id
  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "event_key", length = 64)
  private String eventKey;

  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "grading_id", unique = true)
  private EasyGradingRecord grading;
}
