package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAttendanceEvent;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EasyAttendanceEventRepository extends JpaRepository<EasyAttendanceEvent, Long> {
  @org.springframework.data.jpa.repository.Query(value = """
      SELECT COUNT(DISTINCT student_id) FROM easy_attendance_events
      WHERE business_id IN (:businesses) AND occurred_on=:day AND occurred_at<=:at
        AND event_type='ABSENT' AND superseded=false
      """, nativeQuery = true)
  int countAbsentStudents(Collection<Long> businesses, LocalDate day, java.time.LocalDateTime at);

  @EntityGraph(attributePaths = "student")
  List<EasyAttendanceEvent> findByBusiness_BusinessIdAndOccurredOnAndSupersededFalseOrderByOccurredAtDesc(
      Long businessId, LocalDate day);

  @EntityGraph(attributePaths = "student")
  List<EasyAttendanceEvent> findByBusiness_BusinessIdAndStudent_StudentIdAndOccurredOnBetweenAndSupersededFalseOrderByOccurredAtDesc(
      Long businessId, Long studentId, LocalDate from, LocalDate to);

  Optional<EasyAttendanceEvent> findFirstByBusiness_BusinessIdAndStudent_StudentIdAndEventTypeAndSupersededFalseOrderByOccurredAtDesc(
      Long businessId, Long studentId, EasyAttendanceEvent.Type eventType);

  List<EasyAttendanceEvent> findAllByStudent_StudentIdInAndOccurredOnBetweenOrderByOccurredAtAsc(
      Collection<Long> studentIds, LocalDate from, LocalDate to);

  List<EasyAttendanceEvent> findAllByStudent_StudentIdOrderByOccurredAtDesc(Long studentId);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  Optional<EasyAttendanceEvent> findFirstByBusiness_BusinessIdAndStudent_StudentIdAndOccurredOnAndEventTypeAndSupersededFalse(
      Long businessId, Long studentId, LocalDate day, EasyAttendanceEvent.Type eventType);

  boolean existsBySourceKey(String sourceKey);

  List<EasyAttendanceEvent> findAllBySourceKeyIn(Collection<String> sourceKeys);
}
