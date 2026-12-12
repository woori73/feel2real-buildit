package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService.SiteRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasySiteCollectionService.SiteRowsRequest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.WorkbookFactory;

/**
 * [실험] 여신금융협회 카드매출 조회(cardsales.or.kr)에서 원장이 직접 내려받은 승인내역 엑셀·CSV를 장부 저장 행
 * ({@link SiteRow}, dataset=CARD_SALES)으로 바꾼다.
 *
 * <p>사이트 파일의 실제 열 이름·순서는 아직 실파일로 확인하지 못했다. 그래서 열 위치가 아니라 머리글 이름(별칭)으로 찾고, 모르는
 * 행은 조용히 버리지 않고 오류로 멈춘다. 카드번호 열은 읽지 않는다(어디에도 옮기지 않는다).
 */
public final class CrefiaCardSalesFileParser {

  static final int MAX_BYTES = 10 * 1024 * 1024;
  private static final int HEADER_SCAN_ROWS = 30;

  /** 파싱 결과. grossTotal은 취소를 빼지 않은 합(save_easy_site_rows의 expectedTotal), netTotal은 승인−취소(사이트 화면 합계와 비교). */
  public record Result(List<SiteRow> rows, int count, long grossTotal, long netTotal,
      LocalDate from, LocalDate to, List<String> ignoredColumns) {}

  private CrefiaCardSalesFileParser() {}

  public static Result parse(byte[] bytes, String filename) {
    return toResult(readTable(bytes, filename));
  }

  /** 엑셀(.xlsx·.xls)·CSV 파일을 글자 표로 읽는다. 은행 거래내역 변환기({@link EasyStatementFileParser})도 같이 쓴다. */
  static List<List<String>> readTable(byte[] bytes, String filename) {
    if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES) {
      throw new IllegalArgumentException("파일이 비었거나 10MB를 넘습니다.");
    }
    String name = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
    if (looksLikeHtml(bytes)) {
      throw new IllegalArgumentException("웹 표 형식으로 저장된 .xls 파일입니다. 엑셀에서 열어 .xlsx 또는 CSV로 다시 저장해 주세요.");
    }
    List<List<String>> table;
    if (name.endsWith(".csv")) {
      table = EasyCsvFileAdapter.parseCsv(EasyCsvFileAdapter.decode(bytes));
    } else if (name.endsWith(".xlsx") || name.endsWith(".xls")) {
      table = readExcel(bytes);
    } else {
      throw new IllegalArgumentException("엑셀(.xlsx, .xls) 또는 CSV 파일만 읽습니다.");
    }
    return table;
  }

  /**
   * 원장이 사이트 화면에서 본 건수·합계(승인−취소)가 파일과 같을 때만 저장 요청을 만든다. 같지 않으면 저장하지 않는다.
   */
  public static SiteRowsRequest toRequest(Result result, Long businessId, String accountRef,
      String idempotencyKey, Integer siteCount, Long siteNetTotal) {
    if (siteCount == null || siteNetTotal == null) {
      throw new IllegalArgumentException("사이트 화면의 조회 건수와 합계를 함께 알려 주세요.");
    }
    if (siteCount != result.count() || siteNetTotal != result.netTotal()) {
      throw new IllegalArgumentException("파일(" + result.count() + "건, " + result.netTotal() + "원)과 사이트 화면("
          + siteCount + "건, " + siteNetTotal + "원)이 다릅니다. 저장하지 않았습니다.");
    }
    return new SiteRowsRequest(businessId, "CREFIA_CARDSALES", "CARD_SALES", accountRef,
        result.from().toString(), result.to().toString(), result.count(), result.grossTotal(),
        idempotencyKey, result.rows());
  }

  static Result toResult(List<List<String>> table) {
    int headerAt = -1;
    Map<String, Integer> columns = Map.of();
    for (int i = 0; i < Math.min(HEADER_SCAN_ROWS, table.size()); i++) {
      Map<String, Integer> found = mapHeaders(table.get(i));
      if (found.containsKey("date") && found.containsKey("amount")) {
        headerAt = i;
        columns = found;
        break;
      }
    }
    if (headerAt < 0) {
      throw new IllegalArgumentException("머리글(승인일자·승인금액 등)을 찾지 못했습니다. 카드매출 승인내역 파일인지 확인해 주세요.");
    }
    List<String> ignored = new ArrayList<>();
    List<String> header = table.get(headerAt);
    for (int c = 0; c < header.size(); c++) {
      String label = header.get(c) == null ? "" : header.get(c).trim();
      if (!label.isEmpty() && !columns.containsValue(c)) {
        ignored.add(label);
      }
    }

    List<SiteRow> rows = new ArrayList<>();
    long gross = 0;
    long net = 0;
    LocalDate from = null;
    LocalDate to = null;
    for (int i = headerAt + 1; i < table.size(); i++) {
      List<String> cells = table.get(i);
      int lineNo = i + 1;
      if (cells.stream().allMatch(v -> v == null || v.isBlank())) {
        continue;
      }
      LocalDate date = parseDate(cell(cells, columns, "date"));
      if (date == null) {
        if (cells.stream().anyMatch(v -> v != null && v.matches(".*(합계|소계|총계).*"))) {
          continue;
        }
        throw new IllegalArgumentException(lineNo + "번째 줄의 날짜를 읽지 못했습니다. 저장하지 않았습니다.");
      }
      Long amount = EasyCsvFileAdapter.parseAmount(cell(cells, columns, "amount"));
      if (amount == null || amount == 0) {
        throw new IllegalArgumentException(lineNo + "번째 줄의 금액을 읽지 못했습니다. 저장하지 않았습니다.");
      }
      String type = cell(cells, columns, "type");
      boolean cancel = amount < 0 || (type != null && type.contains("취소"));
      long abs = Math.abs(amount);
      String originalDate = null;
      if (cancel) {
        LocalDate original = parseDate(cell(cells, columns, "originalDate"));
        originalDate = original == null ? null : original.toString();
      }
      rows.add(new SiteRow(date.toString(), cancel ? "OUT" : "IN", abs,
          cell(cells, columns, "cardCompany"),
          description(cancel, cell(cells, columns, "installment")),
          cell(cells, columns, "approvalNo"), null, originalDate));
      gross = Math.addExact(gross, abs);
      net = cancel ? Math.subtractExact(net, abs) : Math.addExact(net, abs);
      from = from == null || date.isBefore(from) ? date : from;
      to = to == null || date.isAfter(to) ? date : to;
    }
    if (rows.isEmpty()) {
      throw new IllegalArgumentException("거래 행이 없습니다.");
    }
    if (rows.size() > EasySiteCollectionService.MAX_ROWS) {
      throw new IllegalArgumentException("한 번에 " + EasySiteCollectionService.MAX_ROWS + "건까지 읽습니다. 기간을 나눠 내려받아 주세요.");
    }
    return new Result(List.copyOf(rows), rows.size(), gross, net, from, to, List.copyOf(ignored));
  }

  private static String description(boolean cancel, String installment) {
    String text = cancel ? "카드매출 취소" : "카드매출 승인";
    if (installment != null && !installment.matches("0+|일시불|00개월|0개월")) {
      text += " 할부 " + installment;
    }
    return text;
  }

  /** "2026-11-03 14:22:10" 같은 일시도 날짜만 읽는다. */
  static LocalDate parseDate(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    return EasyCsvFileAdapter.parseDate(raw.trim().split("\\s+")[0]);
  }

  private static String cell(List<String> cells, Map<String, Integer> columns, String field) {
    Integer index = columns.get(field);
    if (index == null || index >= cells.size()) {
      return null;
    }
    String value = cells.get(index);
    return value == null || value.isBlank() ? null : value.trim();
  }

  /** 머리글 이름 → 필드. 카드번호 열은 일부러 매핑하지 않는다. */
  static Map<String, Integer> mapHeaders(List<String> header) {
    Map<String, Integer> out = new LinkedHashMap<>();
    for (int i = 0; i < header.size(); i++) {
      String label = header.get(i) == null ? "" : header.get(i).replaceAll("\\s+", "");
      String field = switch (label) {
        case "승인일자", "승인일", "거래일자", "거래일", "매출일자", "승인일시", "거래일시" -> "date";
        case "승인금액", "매출금액", "거래금액", "금액" -> "amount";
        case "카드사", "카드사명", "매입사", "매입사명", "발급사" -> "cardCompany";
        case "승인번호" -> "approvalNo";
        case "승인구분", "거래구분", "구분", "상태", "취소여부" -> "type";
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

  private static boolean looksLikeHtml(byte[] bytes) {
    for (int i = 0; i < Math.min(bytes.length, 64); i++) {
      int b = bytes[i] & 0xFF;
      if (b == 0xEF || b == 0xBB || b == 0xBF || Character.isWhitespace(b)) {
        continue;
      }
      return b == '<';
    }
    return false;
  }

  private static List<List<String>> readExcel(byte[] bytes) {
    try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
      var sheet = workbook.getSheetAt(0);
      if (sheet.getLastRowNum() > EasySiteCollectionService.MAX_ROWS + HEADER_SCAN_ROWS) {
        throw new IllegalArgumentException("한 번에 " + EasySiteCollectionService.MAX_ROWS + "건까지 읽습니다. 기간을 나눠 내려받아 주세요.");
      }
      DataFormatter formatter = new DataFormatter(Locale.ROOT);
      FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
      List<List<String>> table = new ArrayList<>();
      for (int r = 0; r <= sheet.getLastRowNum(); r++) {
        Row row = sheet.getRow(r);
        List<String> cells = new ArrayList<>();
        if (row != null) {
          for (int c = 0; c < Math.max(0, row.getLastCellNum()); c++) {
            cells.add(text(row.getCell(c), formatter, evaluator));
          }
        }
        table.add(cells);
      }
      return table;
    } catch (IOException | org.apache.poi.EncryptedDocumentException e) {
      throw new IllegalArgumentException("엑셀 파일을 열지 못했습니다(암호가 걸렸거나 손상됨).");
    }
  }

  private static String text(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
    if (cell == null) {
      return "";
    }
    if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
      return cell.getLocalDateTimeCellValue().toLocalDate().toString();
    }
    if (cell.getCellType() == CellType.NUMERIC) {
      // 금액 칸의 천 단위 서식과 상관없이 원 단위 정수로 읽는다.
      double v = cell.getNumericCellValue();
      return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
    return formatter.formatCellValue(cell, evaluator);
  }
}
