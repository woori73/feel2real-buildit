package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/** The entire external-site contract is fixed by the approved operation. */
public enum CodiCloudTask {
  CARD_SALES("CARDSALES", "CARD_SALES_VIEW", "여신금융협회", "이번 달 카드매출 조회"),
  SHINHAN_USAGE("CARD_SHINHAN", "CARD_STATEMENT_DOWNLOAD", "신한카드", "이번 달 신한카드 이용내역 조회"),
  KB_USAGE("CARD_KB", "CARD_STATEMENT_DOWNLOAD", "KB국민카드", "이번 달 KB국민카드 이용내역 조회"),
  HOMETAX_FILL("HOMETAX", "HOMETAX_FILL", "홈택스", "부가세 신고서 입력");

  public static final List<String> VAT_FIELDS = List.of("salesSupply", "salesVat", "purchaseSupply", "purchaseVat");
  public static final Map<String, String> VAT_LABELS = Map.of(
      "salesSupply", "매출 공급가액", "salesVat", "매출 세액",
      "purchaseSupply", "매입 공급가액", "purchaseVat", "매입 세액");

  private final String siteCode;
  private final String purpose;
  private final String label;
  private final String title;

  CodiCloudTask(String siteCode, String purpose, String label, String title) {
    this.siteCode = siteCode;
    this.purpose = purpose;
    this.label = label;
    this.title = title;
  }

  public String siteCode() { return siteCode; }
  public String purpose() { return purpose; }
  public String label() { return label; }
  public String title() { return title; }
  public boolean isUsage() { return this == SHINHAN_USAGE || this == KB_USAGE; }

  public static CodiCloudTask parse(JsonNode args) {
    try {
      return valueOf(args.path("task").asText());
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "지원하는 클라우드 작업을 선택해 주세요.");
    }
  }

  public void validate(JsonNode args) {
    if (!args.isObject() || args.size() != (this == HOMETAX_FILL ? 6 : 1)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "작업에 필요한 항목을 확인해 주세요.");
    }
    if (this == HOMETAX_FILL) {
      if (!args.path("period").asText().matches("20[0-9]{2}-H[12]")) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "부가세 신고 귀속기를 확인해 주세요.");
      }
      VAT_FIELDS.forEach(field -> amount(args.path(field), false));
    }
  }

  static long amount(JsonNode node, boolean signed) {
    if (!node.isIntegralNumber() || !node.canConvertToLong()
        || node.asLong() < (signed ? -999_999_999_999L : 0)
        || node.asLong() > 999_999_999_999L) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "금액 또는 건수 형식을 확인해 주세요.");
    }
    return node.asLong();
  }
}
