package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class StudentInviteCipher {
  private static final Logger log = LoggerFactory.getLogger(StudentInviteCipher.class);
  private static final int NONCE_BYTES = 12;
  private final SecureRandom random = new SecureRandom();
  private final SecretKeySpec key;

  StudentInviteCipher(@Value("${STUDENT_INVITE_ENCRYPTION_KEY:}") String dedicated,
      @Value("${app.jwt.secret}") String jwtSecret) {
    String secret = dedicated;
    if (secret.isBlank()) {
      log.warn("STUDENT_INVITE_ENCRYPTION_KEY is missing. Using a purpose-specific key derived from JWT_SECRET.");
      secret = jwtSecret;
    }
    try {
      // Derive a purpose-specific AES key, including when the existing deployment secret is used.
      var derive = Mac.getInstance("HmacSHA256");
      derive.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      this.key = new SecretKeySpec(derive.doFinal("f2r/student-invite/card/v1".getBytes(StandardCharsets.UTF_8)), "AES");
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학생 초대 암호화 설정을 확인해 주세요.", e);
    }
  }

  public byte[] encrypt(String token, String batchId, long studentId) {
    byte[] nonce = new byte[NONCE_BYTES];
    random.nextBytes(nonce);
    try {
      byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, nonce, batchId, studentId)
          .doFinal(token.getBytes(StandardCharsets.UTF_8));
      return ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학생 초대 링크를 보관할 수 없습니다.", e);
    }
  }

  public String decrypt(byte[] encrypted, String batchId, long studentId) {
    if (encrypted.length < NONCE_BYTES + 16) throw new IllegalStateException("학생 초대 암호문이 잘렸습니다.");
    var data = ByteBuffer.wrap(encrypted);
    byte[] nonce = new byte[NONCE_BYTES];
    data.get(nonce);
    try {
      return new String(cipher(Cipher.DECRYPT_MODE, nonce, batchId, studentId)
          .doFinal(encrypted, NONCE_BYTES, data.remaining()), StandardCharsets.UTF_8);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학생 초대 링크를 열 수 없습니다. 링크를 다시 만들어 주세요.", e);
    }
  }

  private Cipher cipher(int mode, byte[] nonce, String batchId, long studentId) throws GeneralSecurityException {
    var cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(mode, key, new GCMParameterSpec(128, nonce));
    cipher.updateAAD((batchId + ":" + studentId).getBytes(StandardCharsets.UTF_8));
    return cipher;
  }
}
