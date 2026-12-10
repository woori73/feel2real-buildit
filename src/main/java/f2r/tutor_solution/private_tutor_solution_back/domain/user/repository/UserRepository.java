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

  /**
   * 코디 연락처 맞추기 후보 — 「연락처로 나를 찾을 수 있게 하기」를 켜고 번호가 있는 모든 계정의
   * [userId, phone, role, 학교 기록(학생 프로필·Google 학생 가입) 여부 0/1, 만 19세 이상 확인 여부 0/1].
   * 나이 판단은 {@code CodiContactAge}가 한다.
   */
  @Query(value = CODI_AGE_COLUMNS + " WHERE u.codi_contact_discoverable = TRUE AND u.phone IS NOT NULL AND u.phone <> ''",
      nativeQuery = true)
  List<Object[]> findCodiContactCandidates();

  /** 한 계정의 [userId, phone, role, 학교 기록 0/1, 만 19세 이상 확인 0/1]. */
  @Query(value = CODI_AGE_COLUMNS + " WHERE u.user_id = :userId", nativeQuery = true)
  List<Object[]> findCodiAgeFacts(@Param("userId") Long userId);

  String CODI_AGE_COLUMNS = "SELECT u.user_id, u.phone, u.role,"
      + " (EXISTS(SELECT 1 FROM students s WHERE s.user_id = u.user_id)"
      + " OR EXISTS(SELECT 1 FROM google_signup_profiles g WHERE g.user_id = u.user_id AND g.kind = 'student')) AS school,"
      + " (u.codi_adult_confirmed_at IS NOT NULL) AS adult_confirmed FROM users u";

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
