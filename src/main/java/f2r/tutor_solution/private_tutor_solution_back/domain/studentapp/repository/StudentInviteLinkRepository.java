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

  @Modifying
  @Query("update StudentInviteLink l set l.encryptedToken = null where l.batchId = :batchId and l.encryptedToken is not null")
  int clearBatch(String batchId);

  @Modifying
  @Query("""
      update StudentInviteLink l set l.encryptedToken = null where l.encryptedToken is not null and l.batchId in
      (select b.batchId from StudentInviteBatch b where b.expiresAt <= :now)
      """)
  int clearExpired(LocalDateTime now);
}
