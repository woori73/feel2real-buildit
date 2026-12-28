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

  Optional<StudentCodiMessage> findFirstByBusinessIdInAndFromAcademyAndReadAtIsNullOrderByMessageIdDesc(java.util.Collection<Long> businessIds,
      boolean fromAcademy);

  /** 아직 수업에서 보지 않은 「다음 수업에 물어보기」. */
  List<StudentCodiMessage> findTop20ByBusinessIdAndStudentIdAndTaskKindAndTaskResultIsNullOrderByMessageIdAsc(Long businessId,
      Long studentId, String taskKind);

  /** 학생이 알렸지만 학원이 아직 확인하지 않은 일. */
  long countByBusinessIdAndStudentIdAndTaskKindIsNotNullAndTaskResultIsNull(Long businessId, Long studentId);

  long countByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNull(Long businessId, Long studentId, boolean fromAcademy);

  long deleteByMessageIdAndBusinessIdAndStudentIdAndFromAcademy(Long messageId, Long businessId, Long studentId, boolean fromAcademy);
}
