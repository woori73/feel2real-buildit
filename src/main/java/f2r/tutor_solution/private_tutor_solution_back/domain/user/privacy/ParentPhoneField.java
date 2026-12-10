package f2r.tutor_solution.private_tutor_solution_back.domain.user.privacy;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Converter
public class ParentPhoneField implements AttributeConverter<String, String> {
  static final String PREFIX = "gcm1:";
  private static final byte[] PURPOSE = "f2r/parent-phone/v1".getBytes(StandardCharsets.UTF_8);
  private static final int NONCE_LENGTH = 12;
  private final SecretKeySpec key;
  private final SecureRandom random = new SecureRandom();

  @org.springframework.beans.factory.annotation.Autowired
  public ParentPhoneField(@Value("${app.parent-phone.secret:${PARENT_PHONE_ENCRYPTION_KEY:}}") String dedicatedSecret,
      @Value("${app.jwt.secret}") String jwtSecret, org.springframework.core.env.Environment env) {
    this(dedicatedSecret, jwtSecret, env.matchesProfiles("prd", "prod", "production"));
  }

  public ParentPhoneField(String dedicatedSecret, String jwtSecret) {
    this(dedicatedSecret, jwtSecret, false);
  }

  ParentPhoneField(String dedicatedSecret, String jwtSecret, boolean production) {
    if (production && dedicatedSecret.isBlank()) {
      org.slf4j.LoggerFactory.getLogger(ParentPhoneField.class)
          .error("PARENT_PHONE_ENCRYPTION_KEY is missing. Parent phone encryption is unavailable.");
      key = null;
      return;
    }
    try {
      var derive = Mac.getInstance("HmacSHA256");
      String secret = dedicatedSecret.isBlank() ? jwtSecret : dedicatedSecret;
      derive.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      key = new SecretKeySpec(derive.doFinal(PURPOSE), "AES");
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학부모 연락처 암호화 설정을 확인해 주세요.");
    }
  }

  public boolean ready() {
    return key != null;
  }

  @Override
  public String convertToDatabaseColumn(String value) {
    if (value != null && (value.length() > 20 || value.contains("•")))
      throw new IllegalArgumentException("학부모 연락처를 확인해 주세요.");
    return encrypt(value);
  }

  String encrypt(String value) {
    if (value == null || value.isBlank()) return null;
    requireKey();
    try {
      byte[] nonce = new byte[NONCE_LENGTH];
      random.nextBytes(nonce);
      byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, nonce).doFinal(value.getBytes(StandardCharsets.UTF_8));
      return PREFIX + Base64.getEncoder().encodeToString(
          ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학부모 연락처를 암호화하지 못했습니다.");
    }
  }

  @Override
  public String convertToEntityAttribute(String stored) {
    if (stored == null) return null;
    requireKey();
    try {
      if (!stored.startsWith(PREFIX)) throw new IllegalArgumentException();
      byte[] envelope = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
      if (envelope.length < NONCE_LENGTH + 16) throw new IllegalArgumentException();
      var cipher = cipher(Cipher.DECRYPT_MODE, Arrays.copyOf(envelope, NONCE_LENGTH));
      return new String(cipher.doFinal(envelope, NONCE_LENGTH, envelope.length - NONCE_LENGTH), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException | GeneralSecurityException e) {
      throw new IllegalStateException("학부모 연락처를 복호화하지 못했습니다.");
    }
  }

  private void requireKey() {
    if (!ready()) throw new org.springframework.web.server.ResponseStatusException(
        org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "학부모 연락처 암호화 키를 확인해 주세요.");
  }

  private Cipher cipher(int mode, byte[] nonce) throws GeneralSecurityException {
    var cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(mode, key, new GCMParameterSpec(128, nonce));
    cipher.updateAAD(PURPOSE);
    return cipher;
  }

  public static String mask(String value) {
    if (value == null || value.isBlank()) return null;
    String digits = value.replaceAll("[^0-9]", "");
    return digits.length() > 4 ? "••••-" + digits.substring(digits.length() - 4) : "••••";
  }

  public static String forUpdate(String submitted, String current) {
    return Objects.equals(submitted, mask(current)) ? current : submitted;
  }
}
