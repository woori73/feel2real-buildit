package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static java.nio.charset.StandardCharsets.UTF_8;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.*;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EasyTaxReports {

  public static final String DISCLAIMER = "참고용 자료이며 최종 신고 책임은 사업자에게 있습니다. 판단이 어려운 항목은 세무사 확인을 권합니다.";
  private static final List<String> FILING_STEPS = List.of(
      "홈택스에 로그인하고 종합소득세 신고에서 귀속연도와 사업장을 확인하세요.",
      "안내받은 신고 유형을 확인하고, 손익과 재무상태 항목을 기초 자료와 대조하세요.",
      "공제·조정 항목과 증빙을 확인한 다음 신고 내용을 검토하고 직접 제출하세요.",
      "항목 매핑은 참고용입니다. 조정·공제·분류의 적용 여부는 사업자가 확인합니다.");
  private static final Map<String, String> STANDARD_ITEMS = Map.ofEntries(
      Map.entry("INCOME_TUITION", "매출액"), Map.entry("INCOME_BOOKS", "매출액"),
      Map.entry("INCOME_BOOK_PRODUCTION", "매출액"),
      Map.entry("INCOME_OTHER", "기타수익(확인)"),
      Map.entry("EXPENSE_RENT", "임차료"), Map.entry("EXPENSE_SALARY", "급여(강사료 포함 확인)"),
      Map.entry("EXPENSE_ADMIN", "관리비"), Map.entry("EXPENSE_PRINT", "인쇄비·교재비(확인)"),
      Map.entry("EXPENSE_AD", "광고선전비"), Map.entry("EXPENSE_TAX", "세금과공과"),
      Map.entry("EXPENSE_SUPPLIES", "소모품비"), Map.entry("EXPENSE_ENTERTAIN", "기업업무추진비"),
      Map.entry("EXPENSE_WELFARE", "복리후생비"), Map.entry("EXPENSE_FEE", "지급수수료"),
      Map.entry("EXPENSE_INSURANCE", "보험료"), Map.entry("EXPENSE_COMMUNICATION", "통신비"),
      Map.entry("SETTLEMENT", "정산계정(잔액 확인)"), Map.entry("CARD_PAYABLE", "미지급금"),
      Map.entry("VAT_PAID", "부가세대급금"), Map.entry("VAT_RECEIVED", "부가세예수금"));

  private final EasyLedgerInquiryService inquiry;
  private final EasyFinancialStatementService financial;
  private final EasyTransactionRepository transactions;
  private final EasyJournalEntryRepository entries;
  private final EasyLedgerAutopilot autopilot;
  private final EasyTaxGrade grade;

  public record Pack(String filename, byte[] bytes) {}

  public Pack export(Long bid, LocalDate from, LocalDate to) {
    if (to.isBefore(from) || to.isAfter(from.plusYears(2))) throw new IllegalArgumentException("내보낼 기간은 2년 이내로 입력해 주세요.");
    return pack("ledger-" + from + "-" + to + ".zip", ledgerCsv(bid, from, to));
  }

  public Pack accountant(Long bid, int year) {
    LocalDate from = LocalDate.of(year, 1, 1);
    LocalDate to = LocalDate.of(year, 12, 31);
    requireReviewed(bid, from, to);
    Map<String, byte[]> data = ledgerCsv(bid, from, to);
    StringBuilder trial = header("계정코드", "계정", "차변", "대변", "잔액");
    for (var row : inquiry.trialBalance(bid, from, to).rows())
      csv(trial, row.accountCode(), row.accountName(), row.totalDebit(), row.totalCredit(), row.endingBalance());
    data.put("trial-balance.csv", bytes(trial));
    StringBuilder evidence = header("거래번호", "날짜", "출처", "원본참조", "증빙", "원거래번호", "거래 확인");
    StringBuilder basis = header("분개번호", "거래번호", "날짜", "상태", "자동", "근거");
    for (var txn : transactions.findByBusiness_BusinessIdAndOccurredOnBetweenOrderByOccurredOnDescTxnIdDesc(bid, from, to)) {
      csv(evidence, txn.getTxnId(), txn.getOccurredOn(), txn.getSourceKind(), txn.getSourceRef(),
          txn.getReceiptRef(), txn.getOriginalTxnId(), txn.getLedgerQuestion());
    }
    for (var entry : entries.findByBusiness_BusinessIdAndOccurredOnBetweenAndAutoBasisIsNotNullOrderByEntryIdAsc(bid, from, to)) {
      csv(basis, entry.getEntryId(), entry.getTxn() == null ? null : entry.getTxn().getTxnId(),
          entry.getOccurredOn(), entry.getStatus(), entry.isAutomatic(), entry.getAutoBasis());
    }
    data.put("evidence-references.csv", bytes(evidence));
    data.put("automatic-basis.csv", bytes(basis));
    return pack("accountant-" + year + ".zip", data);
  }

  private void requireReviewed(Long bid, LocalDate from, LocalDate to) {
    long pending = autopilot.count(bid, from, to);
    if (pending != 0) throw new IllegalArgumentException("확인할 거래 " + pending + "건을 먼저 정리해 주세요.");
  }

  public Pack filing(Long bid, int year) {
    LocalDate from = LocalDate.of(year, 1, 1);
    LocalDate to = LocalDate.of(year, 12, 31);
    requireReviewed(bid, from, to);
    var filingGrade = grade.forFiling(bid, year);
    if (filingGrade == EasyTaxGrade.Grade.EXTERNAL_ADJUST || filingGrade == EasyTaxGrade.Grade.SINCERE_CHECK) {
      throw new IllegalArgumentException("세무사 확인이 필요한 사업장입니다. 세무사용 묶음을 준비해 주세요.");
    }
    var profit = financial.incomeStatement(bid, from, to);
    var balance = financial.balanceSheet(bid, to);
    Map<String, byte[]> data = new LinkedHashMap<>();
    StringBuilder pl = header("구분", "표준 항목", "금액");
    profitRows(pl, "수익", profit.revenueLines(), "기타수익(확인)");
    profitRows(pl, "비용", profit.expenseLines(), "기타비용(확인)");
    csv(pl, "합계", "수입", profit.revenue());
    csv(pl, "합계", "비용", profit.expense());
    csv(pl, "합계", "당기순손익", profit.netIncome());
    data.put("income-statement.csv", bytes(pl));
    StringBuilder bs = header("구분", "표준 항목", "금액");
    balanceRows(bs, "자산", balance.assetLines(), "기타자산(확인)");
    balanceRows(bs, "부채", balance.liabilityLines(), "기타부채(확인)");
    balanceRows(bs, "자본", balance.equityLines(), "기타자본(확인)");
    csv(bs, "합계", "자산", balance.assets());
    csv(bs, "합계", "부채", balance.liabilities());
    csv(bs, "합계", "자본", balance.equity());
    csv(bs, "참고", "결산 대체 전 누적손익", balance.unclosedNetIncome());
    csv(bs, "참고", "누적손익 포함 시 차이", balance.difference() - balance.unclosedNetIncome());
    data.put("balance-sheet.csv", bytes(bs));
    data.put("hometax-guide.html", guideHtml(year).getBytes(UTF_8));
    data.put("hometax-guide.pdf", guidePdf(year));
    return pack("filing-" + year + ".zip", data);
  }

  private Map<String, byte[]> ledgerCsv(Long bid, LocalDate from, LocalDate to) {
    StringBuilder journal = header("분개번호", "거래번호", "날짜", "거래처", "계정코드", "계정", "차변", "대변", "내용");
    StringBuilder accounts = header("계정코드", "계정", "날짜", "분개번호", "이월", "차변", "대변", "잔액", "원본참조");
    var rows = inquiry.journal(bid, from, to);
    var accountRows = new TreeMap<String, List<EasyLedgerInquiryService.JournalEntryRow>>();
    for (var row : rows) {
      for (var line : row.lines()) {
        csv(journal, row.journalEntryId(), row.transactionId(), row.date(), row.counterparty(), line.accountCode(),
            line.accountName(), line.debit(), line.credit(), row.description());
        var entries = accountRows.computeIfAbsent(line.accountCode(), key -> new ArrayList<>());
        if (entries.isEmpty() || entries.getLast() != row) entries.add(row);
      }
    }
    var opening = new HashMap<String, EasyLedgerInquiryService.TrialBalanceRow>();
    for (var row : inquiry.trialBalance(bid, null, from.minusDays(1)).rows()) opening.put(row.accountCode(), row);
    var period = inquiry.trialBalance(bid, from, to);
    var evidenceByTxn = new HashMap<Long, String>();
    for (var txn : transactions.findByBusiness_BusinessIdAndOccurredOnBetweenOrderByOccurredOnDescTxnIdDesc(bid, from, to))
      evidenceByTxn.put(txn.getTxnId(), txn.getSourceRef());
    for (var row : period.rows()) {
      String code = row.accountCode();
      boolean debitNormal = switch (row.direction()) {
        case EXPENSE, ASSET -> true;
        default -> false;
      };
      long running = opening.containsKey(code) ? opening.remove(code).endingBalance() : 0;
      csv(accounts, code, row.accountName(), from, null, running, 0, 0, running, null);
      for (var entry : accountRows.getOrDefault(code, List.of())) {
        for (var line : entry.lines()) {
          if (!code.equals(line.accountCode())) continue;
          running += debitNormal ? line.debit() - line.credit() : line.credit() - line.debit();
          csv(accounts, code, row.accountName(), entry.date(), entry.journalEntryId(), null,
              line.debit(), line.credit(), running, evidenceByTxn.get(entry.transactionId()));
        }
      }
    }
    for (var row : new TreeMap<>(opening).values())
      csv(accounts, row.accountCode(), row.accountName(), from, null, row.endingBalance(), 0, 0, row.endingBalance(), null);
    Map<String, byte[]> data = new LinkedHashMap<>();
    data.put("journal.csv", bytes(journal));
    data.put("general-ledger.csv", bytes(accounts));
    return data;
  }

  private static void profitRows(StringBuilder out, String side, List<EasyFinancialStatementService.ProfitLine> lines, String fallback) {
    Map<String, Long> grouped = new TreeMap<>();
    for (var line : lines) grouped.merge(STANDARD_ITEMS.getOrDefault(line.accountCode(), fallback), line.amount(), Long::sum);
    grouped.forEach((label, amount) -> csv(out, side, label, amount));
  }

  private static void balanceRows(StringBuilder out, String side, List<EasyFinancialStatementService.BalanceLine> lines, String fallback) {
    Map<String, Long> grouped = new TreeMap<>();
    for (var line : lines) grouped.merge(STANDARD_ITEMS.getOrDefault(line.accountCode(), fallback), line.balance(), Long::sum);
    grouped.forEach((label, amount) -> csv(out, side, label, amount));
  }

  private static String guideHtml(int year) {
    StringBuilder html = new StringBuilder("<!doctype html><html lang=\"ko\"><meta charset=\"utf-8\"><title>홈택스 입력 안내</title><h1>")
        .append(year).append("년 귀속 홈택스 입력 안내</h1><ol>");
    FILING_STEPS.forEach(step -> html.append("<li>").append(HtmlUtils.htmlEscape(step)).append("</li>"));
    return html.append("</ol><p>").append(HtmlUtils.htmlEscape(DISCLAIMER)).append("</p></html>").toString();
  }

  private static byte[] guidePdf(int year) {
    try (PDDocument document = new PDDocument();
         InputStream fontStream = new ClassPathResource("pre-high-english/fonts/NotoSansKR-Regular.ttf").getInputStream();
         ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
      PDPage page = new PDPage(PDRectangle.A4);
      document.addPage(page);
      var font = PDType0Font.load(document, fontStream);
      try (var text = new PDPageContentStream(document, page)) {
        text.beginText();
        text.setFont(font, 11);
        text.setLeading(19);
        text.newLineAtOffset(52, 782);
        text.showText(year + "년 귀속 홈택스 입력 안내");
        text.newLine();
        List<String> paragraphs = new ArrayList<>(FILING_STEPS);
        paragraphs.add(DISCLAIMER);
        for (String paragraph : paragraphs) {
          String line = "";
          for (String word : paragraph.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (font.getStringWidth(next) * 11 / 1000 > 485) {
              text.showText(line);
              text.newLine();
              line = word;
            } else line = next;
          }
          text.showText(line);
          text.newLine();
          text.newLine();
        }
        text.endText();
      }
      document.save(bytes);
      return bytes.toByteArray();
    } catch (IOException e) {
      throw new IllegalStateException("홈택스 안내 PDF를 준비할 수 없습니다.", e);
    }
  }

  private static StringBuilder header(String... names) {
    StringBuilder out = new StringBuilder("\uFEFF");
    csv(out, (Object[]) names);
    return out;
  }

  private static byte[] bytes(StringBuilder text) { return text.toString().getBytes(UTF_8); }

  private static void csv(StringBuilder out, Object... values) {
    StringJoiner row = new StringJoiner(",");
    for (Object value : values) {
      String text = value == null ? "" : value.toString();
      String stripped = text.stripLeading();
      if (value instanceof String && !stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0)
        text = "'" + text;
      row.add("\"" + text.replace("\"", "\"\"") + "\"");
    }
    out.append(row).append("\r\n");
  }

  private static Pack pack(String filename, Map<String, byte[]> files) {
    var bytes = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(bytes, UTF_8)) {
      for (var file : files.entrySet()) {
        zip.putNextEntry(new ZipEntry(file.getKey()));
        zip.write(file.getValue());
        zip.closeEntry();
      }
    } catch (IOException e) {
      throw new IllegalStateException("세무 자료를 묶을 수 없습니다.", e);
    }
    return new Pack(filename, bytes.toByteArray());
  }
}
