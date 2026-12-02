package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "student_invite_links")
@IdClass(StudentInviteLink.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentInviteLink {
  public enum Status { NEW, ACTIVE, REISSUED, USED, EXPIRED }
  public record Key(String batchId, Long studentId) implements Serializable {}

  @Id @Column(name = "batch_id", length = 36, columnDefinition = "CHAR(36)")
  private String batchId;
  @Id @Column(name = "student_id")
  private Long studentId;
  @Column(name = "masked_name", nullable = false)
  private String maskedName;
  @Column(name = "invite_status", nullable = false, length = 20)
  @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
  private Status status;
  @Column(name = "code_id")
  private Long codeId;
  @Column(name = "token_hash", length = 64, columnDefinition = "CHAR(64)")
  private String tokenHash;
  @Column(name = "encrypted_token", length = 96)
  private byte[] encryptedToken;

  public StudentInviteLink(String batchId, Long studentId, String maskedName, Status status,
      Long codeId, String tokenHash, byte[] encryptedToken) {
    this.batchId = batchId;
    this.studentId = studentId;
    this.maskedName = maskedName;
    this.status = status;
    this.codeId = codeId;
    this.tokenHash = tokenHash;
    this.encryptedToken = encryptedToken;
  }
}
