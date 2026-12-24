package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentCodiMessageRepository extends JpaRepository<StudentCodiMessage, Long> {
  List<StudentCodiMessage> findTop100ByBusinessIdAndStudentIdOrderByMessageIdDesc(Long businessId, Long studentId);

  Optional<StudentCodiMessage> findFirstByBusinessIdAndStudentIdOrderByMessageIdDesc(Long businessId, Long studentId);

  List<StudentCodiMessage> findByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNullOrderByMessageIdAsc(Long businessId,
      Long studentId, boolean fromAcademy);

  Optional<StudentCodiMessage> findByMessageIdAndBusinessIdAndStudentId(Long messageId, Long businessId, Long studentId);

  Optional<StudentCodiMessage> findFirstByBusinessIdAndStudentIdAndTaskKindAndTaskRefIdOrderByMessageIdDesc(Long businessId,
      Long studentId, String taskKind, Long taskRefId);

  long countByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNull(Long businessId, Long studentId, boolean fromAcademy);

  long deleteByMessageIdAndBusinessIdAndStudentIdAndFromAcademy(Long messageId, Long businessId, Long studentId, boolean fromAcademy);
}
