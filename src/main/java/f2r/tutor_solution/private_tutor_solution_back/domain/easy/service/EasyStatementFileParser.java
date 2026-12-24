package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService.SiteRow;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 원장이 은행·카드 앱이나 사이트에서 직접 내려받은 거래내역 파일(엑셀·CSV)을 장부 저장 행({@link SiteRow})으로 바꾼다.
 *
 * <p>형식은 열 위치가 아니라 머리글 이름으로 알아본다.
 *
 * <ul>
 *   <li>은행 거래내역: 거래일(시)와 출금·입금 열이 따로 있는 표(국민·신한 등 은행 공통 모양).
 *   <li>여신금융협회 카드매출: 승인일자·승인금액 열이 있는 표({@link CrefiaCardSalesFileParser}).
 *   <li>카드사 사용내역(비용): 이용일자·가맹점·이용금액 열이 있는 표. 사용은 OUT, 취소는 IN.
 *   <li>홈택스 사업용 신용카드 매입: 공급가액과 가맹점사업자번호·공제여부·카드번호 중 하나가 있는 표. 카드사 사용내역과 같은 자료다.
 *   <li>홈택스 전자세금계산서·현금영수증: 대조용(evidence)으로만 읽는다. 대금은 은행·카드 거래로 이미 장부에 들어오므로 저장하지 않는다.
 * </ul>
 *
 * <p>계좌번호·카드번호 열은 읽지 않는다(어디에도 옮기지 않는다). 머리글을 찾지 못하면 추측하지 않고 머리글 줄을 알려 달라고 멈춘다.
 * 파일 안에 합계 줄이 있으면 읽은 행의 합과 맞춰 보고, 다르면 멈춘다.
 */
public final class EasyStatementFileParser {

  public enum Format {
    BANK, CREFIA_CARDSALES, CARD_PURCHASE, HOMETAX_CARD_PURCHASE, HOMETAX_TAX_INVOICE, HOMETAX_CASH_RECEIPT;

    /** 장부에 저장하지 않고 건수·합계만 대조용으로 보여 주는 자료인가. */
    public boolean evidenceOnly() {
      return this == HOMETAX_TAX_INVOICE || this == HOMETAX_CASH_RECEIPT;
    }

    /** 원장에게 보여 줄 자료 이름. */
    public String label() {
      return switch (this) {
        case BANK -> "거래내역";
        case CREFIA_CARDSALES -> "카드매출";
        case CARD_PURCHASE -> "카드 사용내역";
        case HOMETAX_CARD_PURCHASE -> "사업용 신용카드 사용내역";
        case HOMETAX_TAX_INVOICE -> "전자세금계산서";
        case HOMETAX_CASH_RECEIPT -> "현금영수증";
      };
    }
  }

  /**
   * depositTotal=입금(카드매출은 승인, 카드 사용·홈택스 자료는 취소) 합, withdrawTotal=출금(카드매출은 취소, 카드 사용·홈택스 자료는
   * 사용·발급) 합. 모두 0 이상 원 단위.
   */
  public record Parsed(Format format, List<SiteRow> rows, int count, long depositTotal, long withdrawTotal,
      LocalDate from, LocalDate to, List<String> ignoredColumns) {}

  static final String UNKNOWN_HEADER = "거래내역의 머리글(열 이름) 줄을 찾지 못했습니다. 파일 맨 위의 열 이름 줄을"
      + " 그대로 적어 보내 주세요(예: 거래일시 · 적요 · 출금액 · 입금액 · 잔액). 계좌번호·이름은 빼고 열 이름만 주시면 됩니다.";
  private static final int HEADER_SCAN_ROWS = 30;

  private EasyStatementFileParser() {}

  public static Parsed parse(byte[] bytes, String filename) {
    List<List<String>> table = CrefiaCardSalesFileParser.readTable(bytes, filename);
    return parseTable(table);
  }

  static Parsed parseTable(List<List<String>> table) {
    for (int i = 0; i < Math.min(HEADER_SCAN_ROWS, table.size()); i++) {
      Map<String, Integer> bank = bankHeaders(table.get(i));
      if (bank.containsKey("date") && (bank.containsKey("withdraw") || bank.containsKey("deposit"))) {
        return bankRows(table, i, bank);
      }
      Map<String, Integer> spend = spendHeaders(table.get(i));
      Format spendFormat = spendFormat(table.get(i), spend);
      if (spendFormat != null) {
        return spendRows(table, i, spend, spendFormat);
      }
    }
    CrefiaCardSalesFileParser.Result card;
    try {
      card = CrefiaCardSalesFileParser.toResult(table);
    } catch (IllegalArgumentException e) {
      if (e.getMessage() != null && e.getMessage().startsWith("머리글")) {
        throw new IllegalArgumentException(UNKNOWN_HEADER);
      }
      throw e;
    }
    long approvals = 0;
    long cancels = 0;
    for (SiteRow row : card.rows()) {
      if ("IN".equals(row.direction())) {
        approvals = Math.addExact(approvals, row.amount());
      } else {
        cancels = Math.addExact(cancels, row.amount());
      }
    }
    return new Parsed(Format.CREFIA_CARDSALES, card.rows(), card.count(), approvals, cancels, card.from(),
        card.to(), card.ignoredColumns());
  }

  private static Parsed bankRows(List<List<String>> table, int headerAt, Map<String, Integer> columns) {
    List<String> header = table.get(headerAt);
    List<String> ignored = new ArrayList<>();
    for (int c = 0; c < header.size(); c++) {
      String label = header.get(c) == null ? "" : header.get(c).trim();
      if (!label.isEmpty() && !columns.containsValue(c)) {
        ignored.add(label);
      }
    }
    List<SiteRow> rows = new ArrayList<>();
    long deposits = 0;
    long withdrawals = 0;
    LocalDate from = null;
    LocalDate to = null;
    Long footerDeposit = null;
    Long footerWithdraw = null;
    for (int i = headerAt + 1; i < table.size(); i++) {
      List<String> cells = table.get(i);
      int lineNo = i + 1;
      if (cells.stream().allMatch(v -> v == null || v.isBlank())) {
        continue;
      }
      LocalDate date = CrefiaCardSalesFileParser.parseDate(cell(cells, columns, "date"));
      if (date == null) {
        if (cells.stream().anyMatch(v -> v != null && v.matches(".*(합계|소계|총계).*"))) {
          footerDeposit = amount(cell(cells, columns, "deposit"));
          footerWithdraw = amount(cell(cells, columns, "withdraw"));
          continue;
        }
        throw new IllegalArgumentException(lineNo + "번째 줄의 거래일을 읽지 못했습니다. 저장하지 않았습니다.");
      }
      Long out = amount(cell(cells, columns, "withdraw"));
      Long in = amount(cell(cells, columns, "deposit"));
      if (out == null || in == null) {
        throw new IllegalArgumentException(lineNo + "번째 줄의 금액을 읽지 못했습니다. 저장하지 않았습니다.");
      }
      if ((out > 0) == (in > 0)) {
        throw new IllegalArgumentException(lineNo + "번째 줄은 입금과 출금 중 하나에만 금액이 있어야 합니다. 저장하지 않았습니다.");
      }
      boolean income = in > 0;
      long value = income ? in : out;
      String counterparty = cell(cells, columns, "counterparty");
      String description = join(cell(cells, columns, "summary"), cell(cells, columns, "memo"));
      Long balance = amount(cell(cells, columns, "balance"));
      rows.add(new SiteRow(date.toString(), income ? "IN" : "OUT", value, counterparty,
          description == null ? (income ? "입금" : "출금") : description, null, balance, null));
      if (income) {
        deposits = Math.addExact(deposits, value);
      } else {
        withdrawals = Math.addExact(withdrawals, value);
      }
      from = from == null || date.isBefore(from) ? date : from;
      to = to == null || date.isAfter(to) ? date : to;
    }
    if (rows.isEmpty()) {
      throw new IllegalArgumentException("거래 행이 없습니다.");
    }
    if (rows.size() > EasySiteCollectionService.MAX_ROWS) {
      throw new IllegalArgumentException("한 번에 " + EasySiteCollectionService.MAX_ROWS + "건까지 읽습니다. 기간을 나눠 내려받아 주세요.");
    }
    checkFooter("입금", footerDeposit, deposits);
    checkFooter("출금", footerWithdraw, withdrawals);
    return new Parsed(Format.BANK, List.copyOf(rows), rows.size(), deposits, withdrawals, from, to,
        List.copyOf(ignored));
  }

  /** 파일의 합계 줄이 읽은 행의 합과 다르면 빠진 행이 있는 것이다. 저장하지 않는다. */
  private static void checkFooter(String label, Long footer, long parsed) {
    if (footer != null && footer != parsed) {
      throw new IllegalArgumentException("파일의 " + label + " 합계(" + footer + "원)와 읽은 거래의 " + label + " 합("
          + parsed + "원)이 다릅니다. 빠진 줄이 없는지 확인해 주세요. 저장하지 않았습니다.");
    }
  }

  /** 빈칸은 0원. 읽을 수 없는 글자·음수는 null(오류). */
  private static Long amount(String raw) {
    if (raw == null || raw.isBlank() || raw.trim().equals("-")) {
      return 0L;
    }
    Long value = EasyCsvFileAdapter.parseAmount(raw);
    return value == null || value < 0 ? null : value;
  }

  private static String join(String a, String b) {
    if (a == null) {
      return b;
    }
    return b == null || b.equals(a) ? a : a + " " + b;
  }

  private static String cell(List<String> cells, Map<String, Integer> columns, String field) {
    Integer index = columns.get(field);
    if (index == null || index >= cells.size()) {
      return null;
    }
    String value = cells.get(index);
    return value == null || value.isBlank() ? null : value.trim();
  }

  /**
   * 카드 사용·홈택스 표의 종류. 머리글에 날짜와 금액(또는 공급가액)이 있어야 하고, 홈택스 표는 공급가액 + 표마다 다른 표시 열로 가린다.
   * 표시 열이 없으면서 가맹점 열이 있으면 카드사 사용내역이다. 여신금융협회 카드매출(가맹점 열 없음)과 은행 표는 여기서 고르지 않는다.
   */
  static Format spendFormat(List<String> header, Map<String, Integer> columns) {
    if (!columns.containsKey("date") || !(columns.containsKey("amount") || columns.containsKey("supply"))) {
      return null;
    }
    java.util.Set<String> labels = new java.util.HashSet<>();
    for (String raw : header) {
      labels.add(normalize(raw));
    }
    if (columns.containsKey("supply")) {
      if (labels.stream().anyMatch(l -> l.startsWith("공급받는자") || l.startsWith("공급자사업자") || l.equals("작성일자")
          || l.startsWith("세금계산서"))) {
        return Format.HOMETAX_TAX_INVOICE;
      }
      if (labels.stream().anyMatch(l -> l.equals("발급수단") || l.equals("발행구분") || l.equals("용도구분")
          || l.equals("신분확인뒷자리") || l.equals("거래자구분"))) {
        return Format.HOMETAX_CASH_RECEIPT;
      }
      if (labels.stream().anyMatch(l -> l.equals("가맹점사업자번호") || l.equals("가맹점사업자등록번호") || l.equals("공제여부")
          || l.equals("매입세액공제여부") || l.equals("카드번호"))) {
        return Format.HOMETAX_CARD_PURCHASE;
      }
    }
    return columns.containsKey("merchant") && columns.containsKey("amount") ? Format.CARD_PURCHASE : null;
  }

  /** 카드 사용·홈택스 행. 사용·발급은 OUT, 취소(음수 금액이나 구분 열의 「취소」)는 IN. 카드번호·사업자번호 열은 읽지 않는다. */
  private static Parsed spendRows(List<List<String>> table, int headerAt, Map<String, Integer> columns, Format format) {
    List<String> header = table.get(headerAt);
    List<String> ignored = new ArrayList<>();
    for (int c = 0; c < header.size(); c++) {
      String label = header.get(c) == null ? "" : header.get(c).trim();
      if (!label.isEmpty() && !columns.containsValue(c)) {
        ignored.add(label);
      }
    }
    List<SiteRow> rows = new ArrayList<>();
    long cancels = 0;
    long spends = 0;
    LocalDate from = null;
    LocalDate to = null;
    for (int i = headerAt + 1; i < table.size(); i++) {
      List<String> cells = table.get(i);
      int lineNo = i + 1;
      if (cells.stream().allMatch(v -> v == null || v.isBlank())) {
        continue;
      }
      LocalDate date = CrefiaCardSalesFileParser.parseDate(cell(cells, columns, "date"));
      if (date == null) {
        if (cells.stream().anyMatch(v -> v != null && v.matches(".*(합계|소계|총계).*"))) {
          continue;
        }
        throw new IllegalArgumentException(lineNo + "번째 줄의 날짜를 읽지 못했습니다. 저장하지 않았습니다.");
      }
      Long amount = spendAmount(cells, columns);
      if (amount == null || amount == 0) {
        throw new IllegalArgumentException(lineNo + "번째 줄의 금액을 읽지 못했습니다. 저장하지 않았습니다.");
      }
      String type = cell(cells, columns, "type");
      String cancelFlag = cell(cells, columns, "cancelFlag");
      boolean cancel = amount < 0 || (type != null && type.contains("취소"))
          || (cancelFlag != null && cancelFlag.trim().matches("(?i)y|yes|예|o|취소"));
      long abs = Math.abs(amount);
      String originalDate = null;
      if (cancel) {
        LocalDate original = CrefiaCardSalesFileParser.parseDate(cell(cells, columns, "originalDate"));
        originalDate = original == null ? null : original.toString();
      }
      String counterparty = cell(cells, columns, "merchant");
      if (counterparty == null) {
        counterparty = cell(cells, columns, "buyer");
      }
      String description = format.label() + (cancel ? " 취소" : "");
      String installment = cell(cells, columns, "installment");
      if (installment != null && !installment.matches("0+|일시불|00개월|0개월")) {
        description += " 할부 " + installment;
      }
      rows.add(new SiteRow(date.toString(), cancel ? "IN" : "OUT", abs, counterparty, description,
          cell(cells, columns, "approvalNo"), null, originalDate));
      if (cancel) {
        cancels = Math.addExact(cancels, abs);
      } else {
        spends = Math.addExact(spends, abs);
      }
      from = from == null || date.isBefore(from) ? date : from;
      to = to == null || date.isAfter(to) ? date : to;
    }
    if (rows.isEmpty()) {
      throw new IllegalArgumentException("거래 행이 없습니다.");
    }
    if (rows.size() > EasySiteCollectionService.MAX_ROWS) {
      throw new IllegalArgumentException("한 번에 " + EasySiteCollectionService.MAX_ROWS + "건까지 읽습니다. 기간을 나눠 내려받아 주세요.");
    }
    return new Parsed(format, List.copyOf(rows), rows.size(), cancels, spends, from, to, List.copyOf(ignored));
  }

  /** 합계(총금액) 열이 있으면 그 값, 없으면 공급가액 + 세액 + 봉사료. */
  private static Long spendAmount(List<String> cells, Map<String, Integer> columns) {
    String total = cell(cells, columns, "amount");
    if (total != null) {
      return EasyCsvFileAdapter.parseAmount(total);
    }
    Long supply = EasyCsvFileAdapter.parseAmount(cell(cells, columns, "supply"));
    if (supply == null) {
      return null;
    }
    long sum = supply;
    for (String field : List.of("tax", "service")) {
      String raw = cell(cells, columns, field);
      if (raw != null) {
        Long v = EasyCsvFileAdapter.parseAmount(raw);
        if (v == null) {
          return null;
        }
        sum = Math.addExact(sum, v);
      }
    }
    return sum;
  }

  /** 카드 사용·홈택스 머리글 이름 → 필드. 카드번호·사업자번호·주민번호 열은 일부러 매핑하지 않는다. */
  static Map<String, Integer> spendHeaders(List<String> header) {
    Map<String, Integer> out = new LinkedHashMap<>();
    for (int i = 0; i < header.size(); i++) {
      String label = normalize(header.get(i));
      String field = switch (label) {
        case "이용일자", "이용일", "이용일시", "사용일자", "사용일", "사용일시", "승인일자", "승인일", "승인일시", "거래일자", "거래일",
            "거래일시", "매출일자", "매출일시", "작성일자", "발급일자", "발행일자" -> "date";
        case "가맹점", "가맹점명", "이용가맹점", "이용가맹점명", "이용하신곳", "사용처", "상호", "가맹점상호", "공급자상호" -> "merchant";
        case "공급받는자상호" -> "buyer";
        case "이용금액", "사용금액", "승인금액", "결제금액", "거래금액", "금액", "합계금액", "합계", "총금액", "총액", "매출금액" -> "amount";
        case "공급가액" -> "supply";
        case "세액", "부가세", "부가가치세" -> "tax";
        case "봉사료" -> "service";
        case "승인번호" -> "approvalNo";
        case "승인구분", "거래구분", "구분", "상태", "매출구분" -> "type";
        case "취소여부", "취소" -> "cancelFlag";
        case "할부", "할부기간", "할부개월", "할부개월수" -> "installment";
        case "원거래일자", "원승인일자", "원거래일" -> "originalDate";
        default -> null;
      };
      if (field != null) {
        out.putIfAbsent(field, i);
      }
    }
    return out;
  }

  /**
   * 은행 거래내역 머리글 이름 → 필드. 공백·「(원)」 표기는 무시한다. 계좌번호·상대계좌·카드번호 열은 일부러 매핑하지 않는다.
   */
  static Map<String, Integer> bankHeaders(List<String> header) {
    Map<String, Integer> out = new LinkedHashMap<>();
    for (int i = 0; i < header.size(); i++) {
      String label = normalize(header.get(i));
      String field = switch (label) {
        case "거래일시", "거래일자", "거래일", "거래날짜", "거래일시분", "일자", "날짜" -> "date";
        case "출금", "출금액", "출금금액", "찾으신금액", "지급금액", "인출금액" -> "withdraw";
        case "입금", "입금액", "입금금액", "맡기신금액" -> "deposit";
        case "잔액", "거래후잔액", "잔고" -> "balance";
        case "적요", "거래구분", "구분", "거래종류" -> "summary";
        case "보낸분/받는분", "받는분/보낸분", "보낸분", "받는분", "기재내용", "내용", "거래내용", "거래처", "의뢰인/수취인",
            "상대방" -> "counterparty";
        case "송금메모", "메모", "비고" -> "memo";
        default -> null;
      };
      if (field != null) {
        out.putIfAbsent(field, i);
      }
    }
    return out;
  }

  private static String normalize(String raw) {
    return raw == null ? "" : raw.replaceAll("\\s+", "").replaceAll("[(\\[]원[)\\]]", "");
  }
}
