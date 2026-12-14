package f2r.tutor_solution.private_tutor_solution_back.domain.user.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserRepository extends JpaRepository<User, Long> {

  @Transactional
  @Modifying
  @Query("update User u set u.name = :name where u.userId = :userId and u.name = '네이버 회원'")
  int replaceNaverPlaceholderName(@Param("userId") Long userId, @Param("name") String name);

  Optional<User> findByLoginId(String loginId);

  /** 코디 연락처 맞추기 — 해당 역할 중 「연락처로 나를 찾을 수 있게 하기」를 켠 계정의 [userId, phone]. 번호가 없는 계정은 뺀다. */
  @Query("select u.userId, u.phone from User u where u.role = :role and u.codiContactDiscoverable = true"
      + " and u.phone is not null and u.phone <> ''")
  List<Object[]> findIdAndPhoneByRole(@Param("role") Role role);

  Optional<User> findByLoginIdAndEmail(String loginId, String email);

  List<User> findAllByEmail(String email);

  boolean existsByLoginId(String loginId);

  /** Wiki 운영 현황 — 특정 시각 이후 가입 수(오늘 신규 가입). */
  long countByCreatedAtGreaterThanEqual(LocalDateTime from);

  /** Wiki 운영 현황 — 최근 가입 회원(가입일 내림차순). Pageable 로 개수 제한. */
  List<User> findByOrderByCreatedAtDesc(Pageable pageable);

  /** 공개 Wiki 메인 "새로 함께한 회원" — 특정 역할(ADMIN) 제외 최근 가입 회원. */
  List<User> findByRoleNotOrderByCreatedAtDesc(Role role, Pageable pageable);
}
