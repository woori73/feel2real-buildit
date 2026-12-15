package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStatementFileParser.Format;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 합성 파일만 쓴다(StatementFixtures). 실제 계좌·이름·거래 없음. */
class EasyStatementFileParserTest {

  @Test
  void givenKbStyleCsvWithTitleRowsAndFooter_whenParse_thenBankRowsAndTotals() {
    // given
    byte[] file = StatementFixtures.kbStyleCsv();

    // when
    var parsed = EasyStatementFileParser.parse(file, "statement.csv");

    // then
    assertThat(parsed.format()).isEqualTo(Format.BANK);
    assertThat(parsed.count()).isEqualTo(3);
    assertThat(parsed.depositTotal()).isEqualTo(1_000_000);
    assertThat(parsed.withdrawTotal()).isEqualTo(2_000);
    assertThat(parsed.from()).isEqualTo(LocalDate.of(2026, 11, 3));
    assertThat(parsed.to()).isEqualTo(LocalDate.of(2026, 11, 10));
    var first = parsed.rows().get(0);
    assertThat(first.direction()).isEqualTo("IN");
    assertThat(first.amount()).isEqualTo(500_000);
    assertThat(first.counterparty()).isEqualTo("가나다학부모");
    assertThat(first.description()).isEqualTo("타행이체 11월 수강료");
    assertThat(first.balance()).isEqualTo(1_500_000);
    assertThat(parsed.rows().get(1).direction()).isEqualTo("OUT");
    assertThat(parsed.ignoredColumns()).containsExactly("거래점");
  }

  @Test
  void givenShinhanStyleXlsxWithAccountNumberColumn_whenParse_thenAccountNumbersNeverEnterRows() throws Exception {
    // given
    byte[] file = StatementFixtures.shinhanStyleXlsx();

    // when
    var parsed = EasyStatementFileParser.parse(file, "statement.xlsx");

    // then
    assertThat(parsed.format()).isEqualTo(Format.BANK);
    assertThat(parsed.count()).isEqualTo(3);
    assertThat(parsed.withdrawTotal()).isEqualTo(450_000);
    assertThat(parsed.depositTotal()).isEqualTo(1_234);
    assertThat(parsed.rows().get(0).counterparty()).isEqualTo("임대료");
    assertThat(parsed.rows().get(0).description()).isEqualTo("전자금융");
    assertThat(parsed.ignoredColumns()).contains("상대계좌번호", "거래시간");
    assertThat(parsed.rows().toString()).doesNotContain("111222333444");
  }

  @Test
  void givenCrefiaCardSalesXlsx_whenParse_thenApprovalsAsDepositsAndCancelsAsWithdrawals() throws Exception {
    // given
    byte[] file = StatementFixtures.cardSalesXlsx();

    // when
    var parsed = EasyStatementFileParser.parse(file, "statement.xlsx");

    // then
    assertThat(parsed.format()).isEqualTo(Format.CREFIA_CARDSALES);
    assertThat(parsed.count()).isEqualTo(3);
    assertThat(parsed.depositTotal()).isEqualTo(500_000);
    assertThat(parsed.withdrawTotal()).isEqualTo(200_000);
    assertThat(parsed.rows().get(2).cancelOfDate()).isEqualTo("2026-11-03");
    assertThat(parsed.rows().toString()).doesNotContain("7890");
  }

  @Test
  void givenUnknownHeader_whenParse_thenAsksForHeaderRowInKorean() {
    // given
    byte[] file = StatementFixtures.unknownHeaderCsv();

    // when & then
    assertThatThrownBy(() -> EasyStatementFileParser.parse(file, "statement.csv"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("머리글(열 이름) 줄")
        .hasMessageContaining("거래일시");
  }

  @Test
  void givenFooterTotalDifferentFromRows_whenParse_thenRejectedWithoutSaving() {
    // given: 합계 줄의 입금은 1,500,000원인데 행은 1,000,000원뿐(한 줄이 빠진 파일)
    byte[] file = StatementFixtures.kbStyleCsv("2000", "1500000");

    // when & then
    assertThatThrownBy(() -> EasyStatementFileParser.parse(file, "statement.csv"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("입금 합계")
        .hasMessageContaining("저장하지 않았습니다");
  }

  @Test
  void givenRowWithBothDepositAndWithdrawal_whenParse_thenRejected() {
    // given
    var table = List.of(
        List.of("거래일자", "적요", "출금액", "입금액", "잔액"),
        List.of("2026-11-01", "이체", "1000", "2000", "5000"));

    // when & then
    assertThatThrownBy(() -> EasyStatementFileParser.parseTable(table))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("2번째 줄");
  }

  @Test
  void givenHeaderLabelsWithSpacesAndWonUnit_whenMapping_thenRecognised() {
    // given
    var header = List.of("거래 일시", "출금 (원)", "입금[원]", "거래후 잔액", "계좌번호");

    // when
    var columns = EasyStatementFileParser.bankHeaders(header);

    // then
    assertThat(columns).containsEntry("date", 0).containsEntry("withdraw", 1).containsEntry("deposit", 2)
        .containsEntry("balance", 3).doesNotContainValue(4);
  }

  @Test
  void givenUtf8CsvWithBlankAmountCells_whenParse_thenBlankMeansZero() {
    // given
    byte[] file = "거래일자,적요,출금,입금,잔액\n2026-11-01,급여,,300000,300000\n".getBytes(StandardCharsets.UTF_8);

    // when
    var parsed = EasyStatementFileParser.parse(file, "statement.csv");

    // then
    assertThat(parsed.count()).isEqualTo(1);
    assertThat(parsed.depositTotal()).isEqualTo(300_000);
  }

  @Test
  void givenCardCompanyUsageCsv_whenParse_thenUsesAreOutCancelsAreInAndCardNumberIgnored() {
    // given: 카드사 사용내역(합성) — 사용 2건, 취소 1건(음수·취소여부 Y), 합계 줄
    byte[] file = StatementFixtures.cardUsageCsv();

    // when
    var parsed = EasyStatementFileParser.parse(file, "statement.csv");

    // then
    assertThat(parsed.format()).isEqualTo(Format.CARD_PURCHASE);
    assertThat(parsed.count()).isEqualTo(3);
    assertThat(parsed.withdrawTotal()).isEqualTo(153_000);
    assertThat(parsed.depositTotal()).isEqualTo(33_000);
    assertThat(parsed.rows().get(0).direction()).isEqualTo("OUT");
    assertThat(parsed.rows().get(0).counterparty()).isEqualTo("가나문구");
    assertThat(parsed.rows().get(0).approvalNo()).isEqualTo("71110001");
    assertThat(parsed.rows().get(1).description()).isEqualTo("카드 사용내역 할부 03");
    assertThat(parsed.rows().get(2).direction()).isEqualTo("IN");
    assertThat(parsed.rows().get(2).amount()).isEqualTo(33_000);
    assertThat(parsed.rows().get(2).description()).isEqualTo("카드 사용내역 취소");
    assertThat(parsed.ignoredColumns()).contains("이용카드");
    assertThat(parsed.rows().toString()).doesNotContain("5678");
  }

  @Test
  void givenHometaxBusinessCardXlsx_whenParse_thenHometaxCardFormatWithTotalColumn() throws Exception {
    // given
    byte[] file = StatementFixtures.hometaxCardXlsx();

    // when
    var parsed = EasyStatementFileParser.parse(file, "statement.xlsx");

    // then
    assertThat(parsed.format()).isEqualTo(Format.HOMETAX_CARD_PURCHASE);
    assertThat(parsed.count()).isEqualTo(2);
    assertThat(parsed.withdrawTotal()).isEqualTo(153_000);
    assertThat(parsed.depositTotal()).isZero();
    assertThat(parsed.ignoredColumns()).contains("카드번호", "가맹점사업자번호");
    assertThat(parsed.rows().toString()).doesNotContain("5678").doesNotContain("000-00-0000");
  }

  @Test
  void givenHometaxTaxInvoiceWithoutTotalColumn_whenParse_thenEvidenceOnlyWithSupplyPlusTax() {
    // given
    byte[] file = StatementFixtures.hometaxTaxInvoiceCsv();

    // when
    var parsed = EasyStatementFileParser.parse(file, "statement.csv");

    // then
    assertThat(parsed.format()).isEqualTo(Format.HOMETAX_TAX_INVOICE);
    assertThat(parsed.format().evidenceOnly()).isTrue();
    assertThat(parsed.count()).isEqualTo(2);
    assertThat(parsed.withdrawTotal()).isEqualTo(385_000);
    assertThat(parsed.rows().get(0).counterparty()).isEqualTo("마바임대");
  }

  @Test
  void givenHometaxCashReceiptWithCancel_whenParse_thenEvidenceOnlyAndCancelCounted() {
    // given
    byte[] file = StatementFixtures.hometaxCashReceiptCsv();

    // when
    var parsed = EasyStatementFileParser.parse(file, "statement.csv");

    // then
    assertThat(parsed.format()).isEqualTo(Format.HOMETAX_CASH_RECEIPT);
    assertThat(parsed.format().evidenceOnly()).isTrue();
    assertThat(parsed.withdrawTotal()).isEqualTo(10_000);
    assertThat(parsed.depositTotal()).isEqualTo(10_000);
  }

  @Test
  void givenCrefiaHeaderWithoutMerchant_whenSpendFormat_thenNotTreatedAsCardUsage() {
    // given: 여신금융협회 카드매출 머리글(가맹점·공급가액 없음)
    var header = List.of("승인일자", "카드사", "승인번호", "승인금액");

    // when
    var format = EasyStatementFileParser.spendFormat(header, EasyStatementFileParser.spendHeaders(header));

    // then
    assertThat(format).isNull();
  }

  @Test
  void givenSpendHeaderAliases_whenMapping_thenCardAndBusinessNumbersNeverMapped() {
    // given
    var header = List.of("이용 일자", "이용하신곳", "결제금액", "카드번호", "가맹점사업자번호", "원승인일자");

    // when
    var columns = EasyStatementFileParser.spendHeaders(header);

    // then
    assertThat(columns).containsEntry("date", 0).containsEntry("merchant", 1).containsEntry("amount", 2)
        .containsEntry("originalDate", 5).doesNotContainValue(3).doesNotContainValue(4);
  }

  @Test
  void givenFormats_whenLabelAndEvidenceOnly_thenOnlyTaxInvoiceAndCashReceiptAreEvidence() {
    // given / when / then
    assertThat(Format.CARD_PURCHASE.evidenceOnly()).isFalse();
    assertThat(Format.HOMETAX_CARD_PURCHASE.evidenceOnly()).isFalse();
    assertThat(Format.HOMETAX_TAX_INVOICE.label()).isEqualTo("전자세금계산서");
    assertThat(Format.HOMETAX_CASH_RECEIPT.label()).isEqualTo("현금영수증");
  }
}
