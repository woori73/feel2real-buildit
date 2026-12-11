package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamItemCheck;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentExamItemCheckRepository extends JpaRepository<StudentExamItemCheck, Long> {
  List<StudentExamItemCheck> findByResultId(Long resultId);
  List<StudentExamItemCheck> findByResultIdIn(Collection<Long> resultIds);
  Optional<StudentExamItemCheck> findByResultIdAndQuestionId(Long resultId, Long questionId);
}
