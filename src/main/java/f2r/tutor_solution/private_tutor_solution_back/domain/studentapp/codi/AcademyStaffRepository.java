package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface AcademyStaffRepository extends JpaRepository<AcademyStaffMember, Long> {
  List<AcademyStaffMember> findByUserIdAndStatusOrderByStaffId(Long userId, String status);

  List<AcademyStaffMember> findByBusinessIdAndStatusNotOrderByStaffId(Long businessId, String status);

  Optional<AcademyStaffMember> findByTokenHash(String tokenHash);

  /** 같은 링크를 두 사람이 동시에 눌러도 한 사람만 받는다. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<AcademyStaffMember> findLockedByTokenHash(String tokenHash);
}
