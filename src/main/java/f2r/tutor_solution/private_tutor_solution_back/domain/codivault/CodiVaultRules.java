package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.io.ByteArrayInputStream;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.regex.Pattern;

/** 금고 입력 검사·가리기. 값 자체는 오류 메시지에 넣지 않는다. */
final class CodiVaultRules {
  static final int MAX_FILES = 4;
  static final int MAX_FILE_BYTES = 256 * 1024;
  private static final Pattern RESIDENT_NUMBER = Pattern.compile("(?<!\\d)\\d{6}\\s*-?\\s*[1-8]\\d{6}(?!\\d)");
  /** 숫자 13~19자리, 사이에 공백·하이픈 하나씩 허용. */
  private static final Pattern CARD_LIKE = Pattern.compile("(?<!\\d)\\d(?:[\\s-]?\\d){12,18}(?!\\d)");
  private static final Pattern GROUPED_CARD = Pattern.compile("\\d{4}([\\s-])\\d{4}\\1\\d{4}\\1\\d{1,7}");
  private static final Pattern CARD_EXPIRY = Pattern.compile("(0[1-9]|1[0-2])\\s*/\\s*(\\d{2})");
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");

  private CodiVaultRules() {}

  record FileIn(String name, byte[] bytes) {}

  /** 되돌릴 수 없는 선 1: 주민등록번호는 어느 칸에도 저장하지 않는다. */
  static void rejectResidentNumber(String... values) {
    for (String v : values) {
      if (v != null && RESIDENT_NUMBER.matcher(v).find()) {
        throw new IllegalArgumentException("주민등록번호는 코디 금고에 저장하지 않습니다.");
      }
    }
  }

  /**
   * 메모 칸에 카드번호를 적지 못하게 한다(카드는 카드 칸에 암호화해 둔다).
   * 4자리씩 끊은 꼴(1234-5678-9012-3456 등)이거나, 숫자 14~19자리(공백·하이픈 허용)가 Luhn 검사를 통과하면 거절.
   * 13자리 이하는 주문번호·송장번호와 겹치기 쉬워 4자리 꼴일 때만 본다.
   */
  static void rejectCardNumber(String value) {
    if (value == null) return;
    var m = CARD_LIKE.matcher(value);
    while (m.find()) {
      String digits = m.group().replaceAll("[\\s-]", "");
      if (GROUPED_CARD.matcher(m.group()).matches() || (digits.length() >= 14 && luhn(digits))) {
        throw new IllegalArgumentException("카드번호는 메모에 저장하지 않습니다. 카드는 금고의 카드 칸에 넣어 주세요.");
      }
    }
  }

  static String label(String raw) {
    String v = raw == null ? "" : raw.strip();
    if (v.isEmpty()) throw new IllegalArgumentException("이름(예: 홈택스)을 입력해 주세요.");
    if (v.length() > 40) throw new IllegalArgumentException("이름은 40자 이내로 입력해 주세요.");
    return v;
  }

  /** 워커 작업 id(선택). 비우면 null. */
  static String jobId(String raw) {
    String job = raw == null || raw.isBlank() ? null : raw.strip();
    if (job != null && !job.matches("[A-Za-z0-9-]{1,36}")) throw new IllegalArgumentException("jobId 형식이 올바르지 않습니다.");
    return job;
  }

  static String required(String raw, String what, int max) {
    if (raw == null || raw.isBlank()) throw new IllegalArgumentException(what + "을(를) 입력해 주세요.");
    if (raw.length() > max) throw new IllegalArgumentException(what + "이(가) 너무 깁니다.");
    return raw;
  }

  /** 아이디는 앞 두 글자만 보인다. */
  static String maskLogin(String loginId) {
    String v = loginId.strip();
    return (v.length() <= 2 ? v.substring(0, 1) : v.substring(0, 2)) + "***";
  }

  /** 숫자만 남긴 카드번호. 12~19자리 + Luhn 검사. */
  static String cardDigits(String raw) {
    String digits = raw == null ? "" : raw.replaceAll("[\\s-]", "");
    if (!digits.matches("\\d{12,19}") || !luhn(digits)) throw new IllegalArgumentException("카드번호를 다시 확인해 주세요.");
    return digits;
  }

  static boolean luhn(String digits) {
    int sum = 0;
    boolean twice = false;
    for (int i = digits.length() - 1; i >= 0; i--) {
      int d = digits.charAt(i) - '0';
      if (twice) {
        d *= 2;
        if (d > 9) d -= 9;
      }
      sum += d;
      twice = !twice;
    }
    return sum % 10 == 0;
  }

  /** MM/YY → 그 달 마지막 날. */
  static LocalDate cardExpiry(String raw) {
    var m = CARD_EXPIRY.matcher(raw == null ? "" : raw.strip());
    if (!m.matches()) throw new IllegalArgumentException("유효기간은 MM/YY로 입력해 주세요.");
    return YearMonth.of(2000 + Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1))).atEndOfMonth();
  }

  static String safeFileName(String raw) {
    String base = raw == null ? "" : raw.replace('\\', '/');
    base = base.substring(base.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._-]", "_");
    if (base.isBlank() || base.chars().allMatch(c -> c == '.')) base = "file";
    return base.length() > 80 ? base.substring(base.length() - 80) : base;
  }

  static void checkFiles(List<FileIn> files) {
    if (files == null || files.isEmpty()) throw new IllegalArgumentException("인증서 파일(signCert.der·signPri.key 또는 .pfx)을 올려 주세요.");
    if (files.size() > MAX_FILES) throw new IllegalArgumentException("인증서 파일은 " + MAX_FILES + "개까지 올릴 수 있습니다.");
    for (FileIn f : files) {
      if (f.bytes() == null || f.bytes().length == 0) throw new IllegalArgumentException("빈 파일은 저장할 수 없습니다.");
      if (f.bytes().length > MAX_FILE_BYTES) throw new IllegalArgumentException("인증서 파일 하나는 256KB 이하여야 합니다.");
    }
  }

  /** 올린 파일 중 X.509 인증서(signCert.der 등)가 있으면 그 만료일, 없으면 사용자가 적은 날짜. */
  static LocalDate certificateExpiry(List<FileIn> files, LocalDate typed) {
    for (FileIn f : files) {
      try {
        var cert = (X509Certificate) CertificateFactory.getInstance("X.509")
            .generateCertificate(new ByteArrayInputStream(f.bytes()));
        return cert.getNotAfter().toInstant().atZone(KST).toLocalDate();
      } catch (Exception notCertificate) {
        // 개인키·pfx 등은 건너뛴다.
      }
    }
    if (typed == null) throw new IllegalArgumentException("인증서 만료일을 입력해 주세요(파일에서 읽지 못했습니다).");
    return typed;
  }
}
