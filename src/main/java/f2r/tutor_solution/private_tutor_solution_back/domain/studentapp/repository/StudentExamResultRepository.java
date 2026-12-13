package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentExamResultRepository extends JpaRepository<StudentExamResult, Long> {
  Optional<StudentExamResult> findByAttemptId(Long attemptId);
  /** 예비고1 응시 번호(UUID)로 찾는다(한 응시에 한 줄). */
  Optional<StudentExamResult> findByAttemptKey(String attemptKey);
  /** 학생 자기 예비고1 기록(최근 순). */
  List<StudentExamResult> findByBusinessIdAndStudentIdAndAttemptKeyIsNotNullOrderBySubmittedAtDesc(Long businessId, Long studentId);
  List<StudentExamResult> findByGradingIdIn(java.util.Collection<Long> gradingIds);
  long countByBusinessIdAndStudentIdAndExamCode(Long businessId, Long studentId, String examCode);
  List<StudentExamResult> findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(Long businessId, Long studentId);
  List<StudentExamResult> findTop200ByBusinessIdOrderBySubmittedAtDesc(Long businessId);
  List<StudentExamResult> findByBusinessIdAndCheckedAtIsNullOrderBySubmittedAtDesc(Long businessId);
  long countByBusinessIdAndCheckedAtIsNull(Long businessId);
}
