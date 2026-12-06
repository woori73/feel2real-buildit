package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExamVersion;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface TpExamVersionRepository extends JpaRepository<TpExamVersion, Long> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<TpExamVersion> findFirstByExamIdOrderByVersionNoDesc(Long examId);
}
