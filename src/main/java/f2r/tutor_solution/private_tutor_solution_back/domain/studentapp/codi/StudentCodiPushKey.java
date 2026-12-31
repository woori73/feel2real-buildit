package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 알림 서버 서명 열쇠(V1263, 한 줄). 비밀 열쇠는 암호문이다. */
@Entity
@Table(name = "student_codi_push_key")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentCodiPushKey {
  static final int ONLY = 1;

  @Id
  @Column(name = "key_id")
  private Integer keyId;

  @Column(name = "public_key", nullable = false, length = 120)
  private String publicKey;

  @Column(name = "private_key_enc", nullable = false, length = 400)
  private byte[] privateKeyEnc;

  StudentCodiPushKey(String publicKey, byte[] privateKeyEnc) {
    this.keyId = ONLY;
    this.publicKey = publicKey;
    this.privateKeyEnc = privateKeyEnc;
  }
}
