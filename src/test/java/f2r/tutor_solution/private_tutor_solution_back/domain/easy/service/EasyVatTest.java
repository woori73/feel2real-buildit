package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EasyVatTest {

  @ParameterizedTest
  @CsvSource(nullValues = "-", value = {
      // 수입: 적힌 부가세 우선, 수강료·책은 면세, 그 밖은 11분의 1 어림
      "INCOME_OTHER,INCOME,1100000,100000,-,가게,100000,-",
      "INCOME_OTHER,INCOME,1100000,0,-,가게,0,-",
      "INCOME_OTHER,INCOME,1000000,-,-,가게,90909,SALE",
      "INCOME_OTHER,INCOME,1100000,900000,-,가게,100000,WRONG",
      "INCOME_BOOKS,INCOME,1100000,-,-,서점,0,-",
      "INCOME_TUITION,INCOME,1100000,-,-,학생,0,-",
      // 지출: 부가세를 알고 증빙이 맞을 때만 공제
      "EXPENSE_PRINT,EXPENSE,1100000,100000,TAX_INVOICE,인쇄소,100000,-",
      "EXPENSE_SUPPLIES,EXPENSE,11000,1000,CREDIT_CARD,문구점,1000,-",
      "EXPENSE_SUPPLIES,EXPENSE,11000,1000,CASH_RECEIPT,문구점,1000,-",
      "EXPENSE_SUPPLIES,EXPENSE,11000,-,CREDIT_CARD,문구점,0,UNKNOWN",
      "EXPENSE_SUPPLIES,EXPENSE,11000,0,CREDIT_CARD,문구점,0,-",
      "EXPENSE_SUPPLIES,EXPENSE,11000,9000,CREDIT_CARD,문구점,0,WRONG",
      "EXPENSE_SUPPLIES,EXPENSE,11000,1000,NONE,문구점,0,EVIDENCE",
      "EXPENSE_RENT,EXPENSE,11000,-,-,건물주,0,EVIDENCE",
      "EXPENSE_RENT,EXPENSE,11000,-,NONE,건물주,0,-",
      // 불공제 계정과 카드 공제가 안 되는 업종
      "EXPENSE_ENTERTAIN,EXPENSE,11000,1000,CREDIT_CARD,식당,0,-",
      "EXPENSE_SALARY,EXPENSE,11000,1000,TAX_INVOICE,강사,0,-",
      "EXPENSE_TRAVEL,EXPENSE,11000,1000,CREDIT_CARD,개인택시,0,CARD",
      "EXPENSE_TRAVEL,EXPENSE,11000,1000,CREDIT_CARD,전세버스회사,1000,-",
      "EXPENSE_TRAVEL,EXPENSE,11000,1000,CREDIT_CARD,카카오T일반,0,CARD",
      "EXPENSE_TRAVEL,EXPENSE,11000,1000,CREDIT_CARD,행복주유소,0,CAR"})
  void givenTransaction_whenSplitting_thenOnlyKnownDeductibleVatIsUsed(String code, String direction, long amount, Long vat,
      EasyEvidenceType evidence, String merchant, long expected, String check) {
    // given
    var txn = EasyTransaction.builder().occurredOn(LocalDate.of(2027, 1, 5)).direction(EasyTxnDirection.valueOf(direction))
        .amount(amount).vatAmount(vat).evidenceType(evidence).counterparty(merchant)
        .account(EasyAccount.builder().code(code).name(code).direction(EasyAccountDirection.valueOf(direction)).active(true).build())
        .build();
    // when
    var split = EasyVat.of(txn);
    // then
    assertThat(split.vat()).isEqualTo(expected);
    assertThat(split.check()).isEqualTo(check == null ? null : switch (check) {
      case "SALE" -> EasyVat.SALE_ESTIMATED;
      case "WRONG" -> EasyVat.VAT_WRONG;
      case "UNKNOWN" -> EasyVat.VAT_UNKNOWN;
      case "EVIDENCE" -> EasyVat.EVIDENCE_UNKNOWN;
      case "CARD" -> EasyVat.CARD_NOT_ALLOWED;
      default -> EasyVat.CAR;
    });
  }

  @Test
  void givenNoAccount_whenSplitting_thenNothing() {
    // given
    var txn = EasyTransaction.builder().amount(1100).vatAmount(100L).build();
    // when / then
    assertThat(EasyVat.of(txn)).isEqualTo(new EasyVat.Split(0, null));
  }

  @ParameterizedTest
  @CsvSource({"590000,13000000,6000000,186315", "590000,13000000,0,0", "590000,0,6000000,590000", "0,1,1,0",
      "49999,50,50,0", "4999999,9600,400,0", "5000000,9600,400,200000", "1000000,9500,500,50000"})
  void givenMixedSales_whenSharing_thenFollowsArticle81(long input, long taxable, long exempt, long expected) {
    // given 공통매입세액과 과세·면세 공급가액 / when
    long share = EasyVat.exemptShare(input, taxable, exempt);
    // then
    assertThat(share).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"2026-12-31,2027-01-25", "2027-06-30,2027-07-26", "2027-03-31,2027-07-26"})
  void givenPeriodEnd_whenDue_thenTheNextMonths25thMovesOffWeekends(LocalDate end, LocalDate expected) {
    // given 반기 안의 마지막 날 / when / then
    assertThat(EasyVatService.due(end)).isEqualTo(expected);
  }
}
