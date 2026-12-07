package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
final class CodiMemoryVault {
  private final SecretKeySpec key;
  private final SecureRandom random = new SecureRandom();

  CodiMemoryVault(@Value("${CODI_MEMORY_ENCRYPTION_KEY:}") String base64) {
    byte[] raw = base64.isBlank() ? new byte[0] : Base64.getDecoder().decode(base64);
    if (raw.length != 0 && raw.length != 32) throw new IllegalStateException("기억 암호화 설정을 확인해 주세요.");
    key = raw.length == 0 ? null : new SecretKeySpec(raw, "AES");
  }

  byte[] seal(String context, String text) {
    byte[] nonce = new byte[12];
    random.nextBytes(nonce);
    byte[] encrypted =
        crypt(Cipher.ENCRYPT_MODE, context, nonce, text.getBytes(StandardCharsets.UTF_8));
    return ByteBuffer.allocate(12 + encrypted.length).put(nonce).put(encrypted).array();
  }

  String open(String context, byte[] data) {
    return new String(
        crypt(
            Cipher.DECRYPT_MODE,
            context,
            Arrays.copyOf(data, 12),
            Arrays.copyOfRange(data, 12, data.length)),
        StandardCharsets.UTF_8);
  }

  private byte[] crypt(int mode, String context, byte[] nonce, byte[] input) {
    if (key == null)
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "민감한 기억 보관이 준비 중입니다.");
    try {
      var cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(mode, key, new GCMParameterSpec(128, nonce));
      cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
      return cipher.doFinal(input);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("기억을 처리할 수 없습니다.");
    }
  }
}
