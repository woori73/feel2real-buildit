package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Getter;

@Entity
@Table(name = "codi_absence_schedules")
@Getter
class CodiAbsenceSchedule {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @Column(nullable = false) private long ownerId;
  @Column(nullable = false) private long academyId;
  @Column(nullable = false) private int minuteOfDay;
  @Column(nullable = false) private LocalDateTime nextRun;
  private LocalDateTime reportedAt;
  private Integer absentCount;

  LocalTime time() {
    return LocalTime.of(minuteOfDay / 60, minuteOfDay % 60);
  }

  void advance(LocalDateTime now) {
    nextRun = next(time(), now);
  }

  static LocalDateTime next(LocalTime time, LocalDateTime now) {
    var today = now.toLocalDate().atTime(time);
    return today.isAfter(now) ? today : today.plusDays(1);
  }

  void report(LocalDateTime now, int count) {
    reportedAt = now;
    absentCount = count;
    advance(now);
  }
}
