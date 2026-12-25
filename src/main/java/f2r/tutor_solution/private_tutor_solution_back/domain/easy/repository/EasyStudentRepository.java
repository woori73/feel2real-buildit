package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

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

  /** 학원 학생부에서 이름으로 찾는다. 회원 학생(MEMBER)은 학생부가 아니라 빠진다. */
  @Query("select s from EasyStudent s where s.name in ?1 and s.status <> f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus.MEMBER")
  List<EasyStudent> findByNameIn(Collection<String> names);

  /** 학원 학생부 전체. 회원 학생(MEMBER)은 빠진다. */
  @Query("select s from EasyStudent s where s.status <> f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus.MEMBER order by s.name")
  List<EasyStudent> findAllByOrderByNameAsc();

  long countByStatus(EasyStudentStatus status);

  List<EasyStudent> findAllByStatus(EasyStudentStatus status);

  /** 옛 평문 칸에만 학부모 번호가 남은 학생(암호화로 옮길 대상). */
  List<EasyStudent> findAllByParentPhoneIsNotNullAndParentPhoneEncIsNull();
}
