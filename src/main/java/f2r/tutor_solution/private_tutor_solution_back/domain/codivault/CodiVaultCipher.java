package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 코디 금고 암호화. 서버 키(환경변수 CODI_VAULT_KEY, base64 32바이트)로 AES-256-GCM.
 * 봉투 = 버전(1바이트) + nonce(12바이트) + 암호문·태그, base64. AAD에 학원·종류·항목 id를 묶어
 * 다른 학원 행으로 암호문을 옮겨 붙이면 열리지 않는다. 키가 없으면 금고 저장·사용만 503으로 막고 앱은 부팅한다.
 */
@Component
public class CodiVaultCipher {
  static final int KEY_VERSION = 1;
  static final String NOT_READY = "코디 금고 키가 서버에 설정되지 않았습니다. 관리자에게 CODI_VAULT_KEY 설정을 요청해 주세요.";
  private static final byte ENVELOPE_VERSION = 1;
  private final SecretKeySpec key;
  private final SecureRandom random = new SecureRandom();

  public CodiVaultCipher(@Value("${codi.vault.key-base64:${CODI_VAULT_KEY:}}") String keyBase64) {
    this.key = parse(keyBase64);
  }

  static SecretKeySpec parse(String keyBase64) {
    if (keyBase64 == null || keyBase64.isBlank()) return null;
    byte[] raw;
    try {
      raw = Base64.getDecoder().decode(keyBase64.strip());
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException("CODI_VAULT_KEY는 base64여야 합니다.");
    }
    if (raw.length != 32) throw new IllegalStateException("CODI_VAULT_KEY는 32바이트(AES-256)여야 합니다.");
    return new SecretKeySpec(raw, "AES");
  }

  public boolean ready() {
    return key != null;
  }

  String seal(byte[] plain, String aad) {
    requireReady();
    try {
      byte[] nonce = new byte[12];
      random.nextBytes(nonce);
      byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, nonce, aad).doFinal(plain);
      byte[] envelope = ByteBuffer.allocate(13 + encrypted.length).put(ENVELOPE_VERSION).put(nonce).put(encrypted).array();
      return Base64.getEncoder().encodeToString(envelope);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("VAULT_SEAL_FAILED");
    }
  }

  byte[] open(String sealed, String aad) {
    requireReady();
    try {
      byte[] envelope = Base64.getDecoder().decode(sealed);
      if (envelope.length < 30 || envelope[0] != ENVELOPE_VERSION) throw new IllegalStateException("VAULT_VERSION_INVALID");
      ByteBuffer in = ByteBuffer.wrap(envelope);
      in.get();
      byte[] nonce = new byte[12];
      in.get(nonce);
      byte[] encrypted = new byte[in.remaining()];
      in.get(encrypted);
      return cipher(Cipher.DECRYPT_MODE, nonce, aad).doFinal(encrypted);
    } catch (GeneralSecurityException | IllegalArgumentException e) {
      // 값·예외 원문을 밖으로 내지 않는다.
      throw new IllegalStateException("VAULT_OBJECT_TAMPERED");
    }
  }

  private void requireReady() {
    if (key == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, NOT_READY);
  }

  private Cipher cipher(int mode, byte[] nonce, String aad) throws GeneralSecurityException {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(mode, key, new GCMParameterSpec(128, nonce));
    cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
    return cipher;
  }
}
