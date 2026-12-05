package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import org.springframework.data.jpa.repository.Modifying;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EasyStudentRepository extends JpaRepository<EasyStudent, Long> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from EasyStudent s where s.studentId in :ids order by s.studentId")
  List<EasyStudent> lockForAttendanceSplit(@Param("ids") List<Long> ids);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<EasyStudent> findLockedByStudentId(Long studentId);

  @Modifying(flushAutomatically = true)
  @Query("update EasyStudent s set s.parentPhone=null, s.parentPhoneEnc=null, s.parentPhoneLast4=null, "
      + "s.parentPhoneConsentAt=null, s.parentPhoneSource=null, s.parentPhoneUpdatedAt=null where s.studentId=:id")
  void eraseWithdrawnPhone(@Param("id") long id);

  List<EasyStudent> findByNameIn(Collection<String> names);

  List<EasyStudent> findAllByOrderByNameAsc();

  long countByStatus(EasyStudentStatus status);

  List<EasyStudent> findAllByStatus(EasyStudentStatus status);
}
