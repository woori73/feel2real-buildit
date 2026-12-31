package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TeacherAppPushTargetRepository extends JpaRepository<TeacherAppPushTarget, Long> {
  List<TeacherAppPushTarget> findByBusinessId(Long businessId);

  /** 알림을 켠 관리자(원장) 휴대폰. */
  @Query(value = "SELECT t.* FROM teacher_app_push t JOIN users u ON u.user_id=t.user_id WHERE u.role='ADMIN'", nativeQuery = true)
  List<TeacherAppPushTarget> findAdmins();

  void deleteByUserIdAndBusinessId(Long userId, Long businessId);

  List<TeacherAppPushTarget> findByEndpointHash(String endpointHash);
}
