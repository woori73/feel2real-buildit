package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStatusReport.Answers;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStatusReport.Course;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStatusReport.Line;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStatusReport.Open;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStatusReport.Report;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class EasyStatusReportTest {
  private static final LocalDate DUE = LocalDate.of(2027, 2, 10);
  private static final List<Line> LINES = List.of(
      new Line(true, "INCOME_TUITION", "수강료", "CREDIT_CARD", "카드", 700),
      new Line(true, "INCOME_TUITION", "수강료", null, "계좌", 200),
      new Line(true, "INCOME_OTHER", "기타수입", null, "계좌", 100),
      new Line(false, "EXPENSE_RENT", "임차료", "TAX_INVOICE", "계좌이체", 50),
      new Line(false, "EXPENSE_PRINT", "교재·인쇄", null, "CARD", 30),
      new Line(false, "EXPENSE_SALARY", "급여/강사비", null, "계좌이체", 40),
      new Line(false, "EXPENSE_SUPPLIES", "소모품", "CREDIT_CARD", "카드", 7),
      new Line(false, "EXPENSE_FEE", "지급수수료", null, "계좌이체", 5));

  private static Report build(boolean academy, Open open, LocalDate today, Answers answers) {
    return EasyStatusReport.build(1, "시험 학원", 2026, DUE, today, academy, LINES,
        List.of(new Course("영어", 9, 100)), 3, open, answers);
  }

  private static Answers answers(Long cash, Long teacherPay, Long staffPay, Long support, List<Course> courses) {
    return new Answers(33.5, 2, 0d, 12, 0d, 0, 3, 1, teacherPay, 0, staffPay, cash, support, 1000L, 0L, 0L, courses, null);
  }

  @Test
  void givenLedger_whenNothingAnswered_thenFillsFromLedgerAndListsOnlyUnknowns() {
    // given / when
    Report r = build(true, new Open(0, 0, 0), LocalDate.of(2027, 1, 11), Answers.EMPTY);
    // then
    assertThat(r.sales()).isEqualTo(new EasyStatusReport.Sales(1000, 0, 700, 0, 300, false));
    assertThat(r.evidence()).isEqualTo(new EasyStatusReport.Evidence(87, 0, 50, 37));
    assertThat(r.income()).isEqualTo(new EasyStatusReport.Income(1000, 900, 0, 100));
    assertThat(r.costs()).isEqualTo(new EasyStatusReport.Costs(30, 0, null, 50, null, null, 7));
    assertThat(r.daysLeft()).isEqualTo(30);
    assertThat(r.missing()).contains("cashReceiptSales", "roomArea", "carCost", "courses").hasSize(17);
    assertThat(r.checks()).isEmpty();
  }

  @Test
  void givenHometaxCashReceiptTotal_whenAnswered_thenMovesFromOtherAndTotalStays() {
    // given / when
    Report r = build(true, new Open(0, 0, 0), LocalDate.of(2027, 1, 11),
        answers(200L, 40L, 0L, 30L, List.of(new Course("영어", 9, 100))));
    // then
    assertThat(r.sales()).isEqualTo(new EasyStatusReport.Sales(1000, 0, 700, 200, 100, true));
    assertThat(r.income()).isEqualTo(new EasyStatusReport.Income(1000, 900, 30, 70));
    assertThat(r.missing()).isEmpty();
    assertThat(r.checks()).isEmpty();
  }

  @Test
  void givenNumbersThatDisagree_whenBuilt_thenSaysWhatToCheckInsteadOfHiding() {
    // given / when
    Report r = build(true, new Open(2, 1, 5000), LocalDate.of(2026, 12, 30),
        answers(400L, 10L, 0L, 500L, List.of(new Course("영어", 8, 100))));
    // then
    assertThat(r.checks()).hasSize(7);
    assertThat(String.join("\n", r.checks())).contains("아직 끝나지", "2건", "5,000원", "100원 많아요", "100원 적어요",
        "장부의 급여·강사비 40원", "지원금");
  }

  @Test
  void givenNonAcademy_whenBuilt_thenAsksOnlyCashReceipt() {
    // given / when
    Report r = build(false, new Open(0, 0, 0), LocalDate.of(2027, 1, 11), Answers.EMPTY);
    // then
    assertThat(r.missing()).containsExactly("cashReceiptSales");
  }

  @Test
  void givenDate_whenDefaultYear_thenFirstHalfMeansLastYear() {
    // given / when / then
    assertThat(EasyStatusReport.defaultYear(LocalDate.of(2026, 12, 30))).isEqualTo(2026);
    assertThat(EasyStatusReport.defaultYear(LocalDate.of(2027, 2, 9))).isEqualTo(2026);
  }

  @Test
  void givenLastYearAnswers_whenCarriedOver_thenOnlyFacilitiesRemain() {
    // given / when
    Answers next = answers(200L, 40L, 0L, 30L, List.of(new Course("영어", 9, 100))).facilities();
    // then
    assertThat(next.roomArea()).isEqualTo(33.5);
    assertThat(next.deposit()).isEqualTo(1000L);
    assertThat(next.cashReceiptSales()).isNull();
    assertThat(next.teacherCount()).isNull();
    assertThat(next.courses()).isNull();
  }

  @Test
  void givenBadNumbers_whenValidated_thenRejected() {
    // given / when / then
    assertThatThrownBy(() -> EasyStatusReport.valid(answers(-1L, 0L, 0L, 0L, null))).hasMessageContaining("0 이상");
    assertThatThrownBy(() -> EasyStatusReport.valid(answers(1L, 0L, 0L, 0L, List.of(new Course(" ", 1, 1)))))
        .hasMessageContaining("과목 이름");
    assertThat(EasyStatusReport.valid(null)).isEqualTo(Answers.EMPTY);
  }

  @Test
  void givenEvidenceOrPayMethod_whenProof_thenEvidenceWins() {
    // given / when / then
    assertThat(EasyStatusReport.proof(new Line(true, "", "", "CASH_RECEIPT", "카드", 1))).isEqualTo("CASH");
    assertThat(EasyStatusReport.proof(new Line(true, "", "", null, "현금영수증", 1))).isEqualTo("CASH");
    assertThat(EasyStatusReport.proof(new Line(true, "", "", "NONE", "카드", 1))).isEqualTo("NONE");
    assertThat(EasyStatusReport.proof(new Line(true, "", "", null, null, 1))).isEqualTo("NONE");
  }

  @Test
  void givenSaidValues_whenMerged_thenOthersStayAndUnknownRejected() {
    // given
    var json = tools.jackson.databind.json.JsonMapper.builder().build();
    Answers before = answers(200L, 40L, 0L, 30L, List.of(new Course("영어", 9, 100)));
    // when
    Answers after = EasyStatusReport.merge(json, before, json.readTree("{\"roomCount\":5,\"deposit\":null}"));
    // then
    assertThat(after.roomCount()).isEqualTo(5);
    assertThat(after.deposit()).isNull();
    assertThat(after.courses()).isEqualTo(before.courses());
    assertThatThrownBy(() -> EasyStatusReport.merge(json, before, json.readTree("{\"rooms\":5}"))).hasMessageContaining("rooms");
    assertThatThrownBy(() -> EasyStatusReport.merge(json, before, json.readTree("{\"roomCount\":\"많음\"}")))
        .hasMessageContaining("다시 확인");
  }

  @Test
  void givenEmptyLedger_whenTotalsTyped_thenReportIsFilledFromThem() {
    // given
    var json = tools.jackson.databind.json.JsonMapper.builder().build();
    Answers cash = EasyStatusReport.merge(json, Answers.EMPTY, json.readTree("{\"cashReceiptSales\":200,\"totals\":{\"cardSales\":700}}"));
    // when
    Answers all = EasyStatusReport.merge(json, cash, json.readTree("{\"totals\":{\"invoiceSales\":0,\"otherSales\":100,"
        + "\"etcIncome\":50,\"rent\":30,\"books\":5,\"ads\":0,\"gotTaxInvoice\":30,\"gotInvoice\":0,\"gotCard\":20}}"));
    Report half = empty(cash);
    Report r = empty(all);
    // then
    assertThat(half.typed()).isTrue();
    assertThat(half.missing()).contains("totals.rent", "totals.gotCard").doesNotContain("totals.cardSales");
    assertThat(r.missing()).noneMatch(m -> m.startsWith("totals."));
    assertThat(r.sales()).isEqualTo(new EasyStatusReport.Sales(1000, 0, 700, 200, 100, true));
    assertThat(r.income()).isEqualTo(new EasyStatusReport.Income(1000, 950, 0, 50));
    assertThat(r.evidence()).isEqualTo(new EasyStatusReport.Evidence(50, 0, 30, 20));
    assertThat(r.costs().rent()).isEqualTo(30);
    assertThat(r.costs().otherEvidence()).isEqualTo(15);
  }

  private static Report empty(Answers answers) {
    return EasyStatusReport.build(1, "새 학원", 2026, DUE, LocalDate.of(2027, 1, 11), true, List.of(), List.of(), 0,
        new Open(0, 0, 0), answers);
  }
}
