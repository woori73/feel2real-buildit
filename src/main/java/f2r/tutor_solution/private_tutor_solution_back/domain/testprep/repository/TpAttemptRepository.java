package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpAttempt;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TpAttemptRepository extends JpaRepository<TpAttempt, Long> {

  Optional<TpAttempt> findByAttemptIdAndUserId(Long attemptId, Long userId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<TpAttempt> findByAssignmentIdAndUserId(Long assignmentId, Long userId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from TpAttempt a where a.attemptId = :id")
  Optional<TpAttempt> findForUpdate(@Param("id") Long id);

  List<TpAttempt> findByUserIdOrderByStartedAtDesc(Long userId);
}
