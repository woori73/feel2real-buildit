package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 금고 사이트 묶음: HOMETAX / CARDSALES(여신금융협회 카드매출) / CARD_발급사코드 / ETC.
 * 승인(원장 [승인])과 목적 제한(purpose 허용 목록)은 이 묶음 기준이다.
 * 홈택스·카드사는 조회·작성·내려받기만 코디가 하고, 제출·결제·이체·한도·해지는 원장님이 직접 한다.
 */
final class CodiVaultSiteCode {
  static final String HOMETAX = "HOMETAX";
  static final String CARDSALES = "CARDSALES";
  static final String ETC = "ETC";
  static final List<String> HOMETAX_PURPOSES = List.of("HOMETAX_VIEW", "HOMETAX_FILL");
  static final List<String> CARD_PURPOSES = List.of("CARD_SALES_VIEW", "CARD_STATEMENT_DOWNLOAD");
  private static final String CARD = "CARD_[A-Z0-9]{2,16}";
  private static final String FREE = "[A-Z][A-Z0-9_]{2,39}";
  /** 카드 발급사 코드 → 화면 이름. 목록에 없는 코드(CARD_XX)도 받되 「카드사(XX)」로 보인다. */
  private static final Map<String, String> ISSUERS = Map.of("SHINHAN", "신한카드", "KB", "KB국민카드", "SAMSUNG", "삼성카드",
      "HYUNDAI", "현대카드", "LOTTE", "롯데카드", "BC", "BC카드", "HANA", "하나카드", "WOORI", "우리카드", "NH", "NH농협카드");
  /** 로그인 유지(SESSION)는 호스트로 저장되므로 호스트로 묶음을 찾는다. */
  private static final Map<String, String> HOSTS = Map.ofEntries(Map.entry("hometax.go.kr", HOMETAX),
      Map.entry("cardsales.or.kr", CARDSALES), Map.entry("shinhancard.com", "CARD_SHINHAN"),
      Map.entry("kbcard.com", "CARD_KB"), Map.entry("samsungcard.com", "CARD_SAMSUNG"),
      Map.entry("hyundaicard.com", "CARD_HYUNDAI"), Map.entry("lottecard.co.kr", "CARD_LOTTE"),
      Map.entry("bccard.com", "CARD_BC"), Map.entry("hanacard.co.kr", "CARD_HANA"),
      Map.entry("wooricard.com", "CARD_WOORI"), Map.entry("card.nonghyup.com", "CARD_NH"));

  private CodiVaultSiteCode() {}

  /** 원장·워커가 보낸 코드. 비어 있으면 ETC. */
  static String parse(String raw) {
    String v = raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT);
    if (v.isEmpty()) return ETC;
    if (v.equals(HOMETAX) || v.equals(CARDSALES) || v.equals(ETC) || v.matches(CARD)) return v;
    throw new IllegalArgumentException("site는 HOMETAX, CARDSALES, CARD_발급사(예: CARD_SHINHAN), ETC 중 하나입니다.");
  }

  static String of(CodiVaultItem item) {
    return item.getSiteCode() == null ? ETC : item.getSiteCode();
  }

  /** www.hometax.go.kr → HOMETAX. 모르는 호스트는 ETC. */
  static String fromHost(String host) {
    for (Map.Entry<String, String> e : HOSTS.entrySet()) {
      if (host.equals(e.getKey()) || host.endsWith("." + e.getKey())) return e.getValue();
    }
    return ETC;
  }

  static boolean card(String code) {
    return code.equals(CARDSALES) || code.matches(CARD);
  }

  /** 홈택스·카드매출·카드사는 원장 승인 뒤에만 값을 꺼낸다. */
  static boolean needsApproval(String code) {
    return !code.equals(ETC);
  }

  /** 사이트별 허용 목적. ETC는 지금처럼 자유 형식(대문자_밑줄). 허용 밖이면 400. */
  static String purpose(String code, String raw) {
    String why = raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT);
    if (!why.matches(FREE)) throw new IllegalArgumentException("purpose(예: HOMETAX_VIEW)를 적어 주세요.");
    List<String> allowed = code.equals(HOMETAX) ? HOMETAX_PURPOSES : card(code) ? CARD_PURPOSES : null;
    if (allowed != null && !allowed.contains(why)) {
      throw new IllegalArgumentException(label(code) + "에서 코디는 " + String.join(", ", allowed)
          + "만 합니다. 결제·이체·한도·해지·제출은 원장님이 직접 해 주세요.");
    }
    return why;
  }

  static String label(String code) {
    if (code.equals(HOMETAX)) return "홈택스";
    if (code.equals(CARDSALES)) return "여신금융협회 카드매출";
    if (code.startsWith("CARD_")) {
      String issuer = code.substring(5);
      return ISSUERS.getOrDefault(issuer, "카드사(" + issuer + ")");
    }
    return "기타 사이트";
  }

  static String purposeLabel(String purpose) {
    return switch (purpose) {
      case "HOMETAX_VIEW" -> "조회";
      case "HOMETAX_FILL" -> "작성(제출은 원장님)";
      case "CARD_SALES_VIEW" -> "카드 매출 조회";
      case "CARD_STATEMENT_DOWNLOAD" -> "카드 명세서 내려받기";
      default -> purpose;
    };
  }
}
