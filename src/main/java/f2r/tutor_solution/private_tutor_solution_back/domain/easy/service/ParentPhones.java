package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 학부모 휴대전화번호 저장·읽기. 번호는 AES-GCM으로 암호화해 두고(AAD = 학생 id), 화면에는 끝 4자리만 보인다.
 * 키(PARENT_PHONE_ENCRYPTION_KEY)가 없으면 예전처럼 평문으로 두고, 키를 넣고 다시 시작하면 ParentPhoneMigration이 옮긴다.
 * 번호는 로그·예외 메시지·대화(MCP)로 내보내지 않는다.
 */
@Component
public class ParentPhones {
  private static final Logger log = LoggerFactory.getLogger(ParentPhones.class);
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private static final int NONCE_BYTES = 12;

  /** 학부모가 번호를 줄 때 보는 동의 문구(원장 확정 2026-12-20: 청구 안내 + 등·하원 안내). */
  public static final String CONSENT_TEXT =
      "수강료 청구 안내와 자녀 등·하원 안내를 받기 위해 학부모 휴대전화번호를 학원에 제공합니다. "
          + "발송은 알림 발송 업체(카카오 알림톡·문자)에 맡기며, 학생이 퇴원하면 지웁니다.";

  /** 원장이 번호를 넣을 때 보는 안내. */
  public static final String TUTOR_NOTICE =
      "학부모에게 수강료 청구·등·하원 안내 목적을 알리고 받은 번호만 넣어 주세요.";

  /** 번호를 쓰는 목적. */
  public enum Purpose {
    BILLING("수강료 청구 안내"), ATTENDANCE("등·하원 안내");

    private final String label;

    Purpose(String label) { this.label = label; }

    public String label() { return label; }
  }

  public enum Source { TUTOR, PARENT, LEGACY }

  private final SecureRandom random = new SecureRandom();
  private final SecretKeySpec encKey;
  private final SecretKeySpec hashKey;

  public ParentPhones(@Value("${PARENT_PHONE_ENCRYPTION_KEY:}") String secret) {
    if (secret == null || secret.isBlank()) {
      log.warn("PARENT_PHONE_ENCRYPTION_KEY is missing. Parent phone numbers stay in the legacy column until it is set.");
      this.encKey = null;
      this.hashKey = null;
      return;
    }
    if (secret.length() < 32) throw new IllegalStateException("PARENT_PHONE_ENCRYPTION_KEY는 32자 이상이어야 합니다.");
    this.encKey = new SecretKeySpec(derive(secret, "f2r/parent-phone/enc/v1"), "AES");
    this.hashKey = new SecretKeySpec(derive(secret, "f2r/parent-phone/hash/v1"), "HmacSHA256");
  }

  public boolean encrypted() {
    return encKey != null;
  }

  /**
   * 번호를 저장한다. 비었으면 지우고, 가린 값(「*」 포함)이면 그대로 둔다(화면이 가린 값을 되돌려 보낸 경우).
   * consent가 비어 있으면 원장 입력이면 원장이 목적을 알렸다고 보고 두 목적 모두로 둔다.
   */
  public void save(EasyStudent student, String raw, Source source, Set<Purpose> consent) {
    if (raw == null || raw.isBlank()) {
      student.clearParentPhone();
      return;
    }
    if (raw.contains("*")) return;
    String digits = normalize(raw);
    LocalDateTime now = LocalDateTime.now(SEOUL);
    Set<Purpose> purposes = consent == null || consent.isEmpty()
        ? (source == Source.TUTOR ? Set.of(Purpose.values()) : Set.of()) : consent;
    String consentText = purposes.isEmpty() ? null
        : purposes.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    LocalDateTime consentAt = purposes.isEmpty() ? null : now;
    if (!encrypted()) {
      student.storeParentPhonePlain(digits, source.name(), consentText, consentAt, now);
      return;
    }
    if (student.getStudentId() == null) throw new IllegalStateException("학생을 먼저 저장해야 번호를 암호화할 수 있습니다.");
    student.storeParentPhone(encrypt(digits, student.getStudentId()), digits.substring(digits.length() - 4),
        hash(digits), source.name(), consentText, consentAt, now);
  }

  /** 옛 평문 칸의 번호를 암호화로 옮긴다. 휴대전화 형식이 아니면 false(지우지 않고 그대로 둠 — 원장이 고쳐 넣게). 키가 없으면 아무것도 안 함. */
  boolean migrate(EasyStudent student) {
    if (!encrypted() || student.getParentPhoneEnc() != null || student.getParentPhone() == null) return true;
    String digits;
    try {
      digits = normalize(student.getParentPhone());
    } catch (IllegalArgumentException e) {
      return false;
    }
    String source = student.getParentPhoneSource() == null ? Source.LEGACY.name() : student.getParentPhoneSource();
    student.storeParentPhone(encrypt(digits, student.getStudentId()), digits.substring(digits.length() - 4),
        hash(digits), source, student.getParentPhoneConsent(), student.getParentPhoneConsentAt(),
        LocalDateTime.now(SEOUL));
    return true;
  }

  /** 번호(숫자만). 없으면 비어 있음. 지금 쓰는 곳(청구 알림톡)과 같은 범위. */
  public Optional<String> read(EasyStudent student) {
    return read(student.getStudentId(), student.getParentPhoneEnc(), student.getParentPhone());
  }

  /** DB 행에서 바로 읽을 때(여러 학생 한 번에). */
  public Optional<String> read(Long studentId, byte[] enc, String plain) {
    if (enc != null) {
      if (!encrypted() || studentId == null) {
        log.warn("parent phone of student {} is encrypted but PARENT_PHONE_ENCRYPTION_KEY is missing", studentId);
        return Optional.empty();
      }
      try {
        return Optional.of(decrypt(enc, studentId));
      } catch (IllegalStateException e) {
        // 한 학생 번호를 못 열어도 다른 학생 청구는 계속한다(번호는 로그에 남기지 않음).
        log.warn("parent phone of student {} could not be decrypted", studentId);
        return Optional.empty();
      }
    }
    return plain == null || plain.isBlank() ? Optional.empty() : Optional.of(plain.replaceAll("\\D", ""));
  }

  /** 이 목적에 동의한 번호만. 옛 평문에서 옮긴 번호(LEGACY)는 원장이 한 번 다시 저장해야 쓴다. */
  public Optional<String> forPurpose(EasyStudent student, Purpose purpose) {
    String consent = student.getParentPhoneConsent();
    if (consent == null || !Set.of(consent.split(",")).contains(purpose.name())) return Optional.empty();
    return read(student);
  }

  /** 이 번호(숫자)가 이 학생의 학부모 번호인지. */
  public boolean matches(EasyStudent student, String digits) {
    if (digits == null || digits.length() < 10) return false;
    if (student.getParentPhoneHash() != null && encrypted()) {
      return MessageDigest.isEqual(student.getParentPhoneHash().getBytes(StandardCharsets.US_ASCII),
          hash(digits).getBytes(StandardCharsets.US_ASCII));
    }
    String plain = student.getParentPhone();
    return plain != null && digits.equals(plain.replaceAll("\\D", ""));
  }

  /** 숫자만 남기고 휴대전화(01[016789] + 7~8자리)만 받는다. */
  public static String normalize(String raw) {
    String digits = raw == null ? "" : raw.replaceAll("[\\s\\-.()]", "");
    if (!digits.matches("01[016789]\\d{7,8}")) throw new IllegalArgumentException("학부모 휴대전화번호 형식을 확인해 주세요.");
    return digits;
  }

  String hash(String digits) {
    try {
      var mac = Mac.getInstance("HmacSHA256");
      mac.init(hashKey);
      return HexFormat.of().formatHex(mac.doFinal(digits.getBytes(StandardCharsets.US_ASCII)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학부모 번호를 처리할 수 없습니다.", e);
    }
  }

  byte[] encrypt(String digits, long studentId) {
    byte[] nonce = new byte[NONCE_BYTES];
    random.nextBytes(nonce);
    try {
      byte[] body = cipher(Cipher.ENCRYPT_MODE, nonce, studentId).doFinal(digits.getBytes(StandardCharsets.US_ASCII));
      return ByteBuffer.allocate(nonce.length + body.length).put(nonce).put(body).array();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학부모 번호를 저장할 수 없습니다.", e);
    }
  }

  String decrypt(byte[] enc, long studentId) {
    if (enc.length < NONCE_BYTES + 16) throw new IllegalStateException("학부모 번호 암호문이 잘렸습니다.");
    try {
      byte[] nonce = java.util.Arrays.copyOf(enc, NONCE_BYTES);
      return new String(cipher(Cipher.DECRYPT_MODE, nonce, studentId).doFinal(enc, NONCE_BYTES, enc.length - NONCE_BYTES),
          StandardCharsets.US_ASCII);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학부모 번호를 열 수 없습니다.", e);
    }
  }

  private Cipher cipher(int mode, byte[] nonce, long studentId) throws GeneralSecurityException {
    var cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(mode, encKey, new GCMParameterSpec(128, nonce));
    cipher.updateAAD(("parent-phone/" + studentId).getBytes(StandardCharsets.US_ASCII));
    return cipher;
  }

  private static byte[] derive(String secret, String label) {
    try {
      var mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return mac.doFinal(label.getBytes(StandardCharsets.UTF_8));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("학부모 번호 암호화 설정을 확인해 주세요.", e);
    }
  }
}
