package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentInviteLink;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface StudentInviteLinkRepository extends JpaRepository<StudentInviteLink, StudentInviteLink.Key> {
  Optional<StudentInviteLink> findByTokenHash(String tokenHash);
  List<StudentInviteLink> findByBatchIdOrderByMaskedNameAscStudentIdAsc(String batchId);

  /** 이 학원에서 이 학생에게 이미 만들어 둔, 다시 보여 줄 수 있는 링크. 새것부터. */
  @Query("""
      select l from StudentInviteLink l, StudentInviteBatch b
      where b.batchId = l.batchId and b.businessId = :businessId and l.studentId = :studentId
        and l.tokenHash is not null and l.encryptedToken is not null and b.linkExpiresAt > :now
      order by b.linkExpiresAt desc, b.batchId
      """)
  List<StudentInviteLink> findReusable(Long businessId, Long studentId, LocalDateTime now);

  /** 입장 표시만 남긴다. 링크는 계속 다시 쓸 수 있다. */
  @Modifying
  @Query("""
      update StudentInviteLink l set l.status = :status
      where l.tokenHash = :tokenHash
        and l.batchId in (select b.batchId from StudentInviteBatch b where b.linkExpiresAt > :now)
      """)
  int markEntered(String tokenHash, StudentInviteLink.Status status, LocalDateTime now);

  @Modifying
  @Query("update StudentInviteLink l set l.encryptedToken = null where l.batchId = :batchId and l.encryptedToken is not null")
  int clearBatch(String batchId);

  @Modifying
  @Query("""
      update StudentInviteLink l set l.encryptedToken = null where l.encryptedToken is not null and l.batchId in
      (select b.batchId from StudentInviteBatch b where b.expiresAt <= :now)
      """)
  int clearExpired(LocalDateTime now);

  @Modifying
  @Query("""
      update StudentInviteLink l set l.status = :status, l.tokenHash = null, l.encryptedToken = null
      where l.tokenHash is not null
        and l.batchId in (select b.batchId from StudentInviteBatch b where b.linkExpiresAt <= :now)
      """)
  int expireLinks(StudentInviteLink.Status status, LocalDateTime now);
}
