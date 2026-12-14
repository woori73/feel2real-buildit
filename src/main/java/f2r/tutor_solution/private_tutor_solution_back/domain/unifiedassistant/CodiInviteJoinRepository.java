package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CodiInviteJoinRepository extends JpaRepository<CodiInviteJoin, Long> {
  long countByInviterUserId(Long inviterUserId);
  boolean existsByInviteeUserId(Long inviteeUserId);

  /** 같은 휴대폰 번호의 다른 계정이 이미 초대로 귀속됐는지(같은 사람 중복 가입). 번호는 users 표에서만 비교하고 여기 저장하지 않는다. */
  @Query("select count(j) > 0 from CodiInviteJoin j, User u where u.userId = j.inviteeUserId"
      + " and u.phone = :phone and u.userId <> :userId")
  boolean existsOtherAccountWithPhone(@Param("phone") String phone, @Param("userId") Long userId);
}
