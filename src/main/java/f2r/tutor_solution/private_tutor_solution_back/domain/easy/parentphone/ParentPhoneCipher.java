package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public final class ParentPhoneCipher {
  private final SecretKeySpec key;
  private final SecureRandom random = new SecureRandom();

  public ParentPhoneCipher(@Value("${PARENT_PHONE_ENCRYPTION_KEY:}") String encoded) {
    byte[] raw;
    try {
      raw = Base64.getDecoder().decode(encoded);
    } catch (IllegalArgumentException e) {
      raw = new byte[0];
    }
    key = raw.length == 32 ? new SecretKeySpec(raw, "AES") : null;
    Arrays.fill(raw, (byte) 0);
  }

  static final class Unavailable extends ResponseStatusException {
    Unavailable() {
      super(HttpStatus.SERVICE_UNAVAILABLE, "학부모 번호 기능 준비 중");
    }
  }

  public boolean available() {
    return key != null;
  }

  public void requireAvailable() {
    if (!available()) throw new Unavailable();
  }

  public static String normalize(String input) {
    String digits = input == null ? "" : input.strip().replaceAll("[ ()-]", "");
    if (!digits.matches("01[016789][0-9]{7,8}"))
      throw new IllegalArgumentException("휴대전화번호 형식을 확인해 주세요.");
    return digits;
  }

  byte[] encrypt(long studentId, String digits) {
    requireAvailable();
    byte[] iv = new byte[12];
    random.nextBytes(iv);
    byte[] payload =
        crypt(Cipher.ENCRYPT_MODE, studentId, iv, digits.getBytes(StandardCharsets.US_ASCII));
    return ByteBuffer.allocate(iv.length + payload.length).put(iv).put(payload).array();
  }

  String decrypt(long studentId, byte[] payload) {
    requireAvailable();
    if (payload.length < 28) throw new IllegalStateException("학부모 번호 복호화 실패");
    return new String(
        crypt(
            Cipher.DECRYPT_MODE,
            studentId,
            Arrays.copyOf(payload, 12),
            Arrays.copyOfRange(payload, 12, payload.length)),
        StandardCharsets.US_ASCII);
  }

  private byte[] crypt(int mode, long studentId, byte[] iv, byte[] input) {
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(mode, key, new GCMParameterSpec(128, iv));
      cipher.updateAAD(("parent-phone/" + studentId).getBytes(StandardCharsets.US_ASCII));
      return cipher.doFinal(input);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학부모 번호 암호 처리 실패");
    }
  }
}
