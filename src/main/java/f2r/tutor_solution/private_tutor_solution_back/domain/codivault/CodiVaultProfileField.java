package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 「내 정보」 칸. 원장이 한 번 알려 주면 코디가 주문·신청서 칸 채우기에 다시 쓴다(값은 학원 PC 워커만 평문으로 받는다).
 * 화면에는 {@link #mask}로 가린 힌트만 보인다. 배송지만 여러 개(최대 {@link #MAX_SHIPPING}개).
 */
public enum CodiVaultProfileField {
  OWNER_NAME("원장 이름", Type.NAME, 30),
  OWNER_PHONE("본인 휴대폰", Type.PHONE, 20),
  EMAIL("이메일", Type.EMAIL, 120),
  ACADEMY_NAME("학원 이름", Type.TEXT, 60),
  ACADEMY_ADDRESS("학원 주소", Type.ADDRESS, 200),
  ACADEMY_PHONE("학원 전화", Type.PHONE, 20),
  BUSINESS_NUMBER("사업자번호", Type.BUSINESS_NUMBER, 12),
  BUSINESS_TYPE("업태·종목", Type.TEXT, 60),
  TAX_EMAIL("세금계산서 메일", Type.EMAIL, 120),
  SHIPPING_ADDRESS("배송지", Type.ADDRESS, 200),
  ORDER_MEMO("주문 메모", Type.MEMO, 300);

  static final int MAX_SHIPPING = 5;
  private static final Pattern EMAIL_PATTERN = Pattern.compile("[^\\s@]{1,64}@[^\\s@]+\\.[^\\s@]{2,}");

  enum Type { NAME, PHONE, EMAIL, TEXT, ADDRESS, BUSINESS_NUMBER, MEMO }

  public final String label;
  final Type type;
  final int max;

  CodiVaultProfileField(String label, Type type, int max) {
    this.label = label;
    this.type = type;
    this.max = max;
  }

  boolean multiple() {
    return this == SHIPPING_ADDRESS;
  }

  static CodiVaultProfileField parse(String raw) {
    try {
      return valueOf(raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("「내 정보」 칸 이름이 올바르지 않습니다.");
    }
  }

  /** 저장할 값으로 정리한다. 형식이 틀리면 값을 넣지 않은 메시지로 거절한다. */
  String normalize(String raw) {
    String v = raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
    if (v.isEmpty()) throw new IllegalArgumentException(label + "을(를) 입력해 주세요.");
    if (v.length() > max) throw new IllegalArgumentException(label + "은(는) " + max + "자 이내로 입력해 주세요.");
    CodiVaultRules.rejectResidentNumber(v);
    if (type == Type.MEMO) CodiVaultRules.rejectCardNumber(v);
    return switch (type) {
      case PHONE -> {
        String digits = v.replaceAll("[\\s-]", "");
        if (!digits.matches("0\\d{8,10}")) throw new IllegalArgumentException(label + " 번호를 다시 확인해 주세요.");
        yield digits;
      }
      case EMAIL -> {
        if (!EMAIL_PATTERN.matcher(v).matches()) throw new IllegalArgumentException(label + " 주소를 다시 확인해 주세요.");
        yield v;
      }
      case BUSINESS_NUMBER -> {
        String digits = v.replaceAll("[\\s-]", "");
        if (!digits.matches("\\d{10}")) throw new IllegalArgumentException("사업자번호는 숫자 10자리입니다.");
        yield digits.substring(0, 3) + "-" + digits.substring(3, 5) + "-" + digits.substring(5);
      }
      default -> v;
    };
  }

  /** 화면·코디에 보여 줄 가린 힌트(40자 이내). 값 전체는 다시 보여 주지 않는다. */
  String mask(String value) {
    String hint = switch (type) {
      case NAME -> value.length() <= 1 ? "*" : value.length() == 2 ? value.charAt(0) + "*"
          : value.charAt(0) + "*".repeat(value.length() - 2) + value.charAt(value.length() - 1);
      case PHONE -> "끝자리 " + value.substring(value.length() - 4);
      case EMAIL -> {
        int at = value.indexOf('@');
        yield value.substring(0, Math.min(2, at)) + "***" + value.substring(at);
      }
      case BUSINESS_NUMBER -> "***-**-*" + value.substring(value.length() - 4);
      case ADDRESS -> value.split(" ")[0] + " … (" + value.length() + "자)";
      case TEXT -> value.substring(0, Math.min(2, value.length())) + "… (" + value.length() + "자)";
      case MEMO -> "메모 " + value.length() + "자";
    };
    return hint.length() > 40 ? hint.substring(0, 39) + "…" : hint;
  }
}
