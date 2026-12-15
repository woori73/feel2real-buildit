package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class HitReportTest {
  @Test
  void rangeRateUsesOnlyDecidedHitsAndKeepsTheWholeExamRate() {
    // given
    var report = report(36);
    report.basisType = HitReports.BasisType.RANGE;
    var rows = java.util.stream.IntStream.rangeClosed(1, 36).mapToObj(number -> {
      var row = new HitReportItem();
      row.questionNo = number;
      row.inBasis = number <= 31;
      row.verdict = number <= 29 ? HitReports.Verdict.SIMILAR : HitReports.Verdict.MISS;
      row.suggestedVerdict = HitReports.Verdict.SAME;
      return row;
    }).toList();
    // when
    var result = HitReports.view(report, "시험 학원", rows);
    // then
    assertThat(result.rate().display()).isEqualTo("29/31 · 93.5%");
    assertThat(result.overall().display()).isEqualTo("29/36 · 80.6%");
  }

  @Test
  void displayedRateIsAbsentWithZeroDenominator() {
    // given / when
    var result = HitReports.view(report(0), "시험 학원", List.of());
    // then
    assertThat(result.rate().display()).isNull();
    assertThat(result.overall().display()).isNull();
  }

  @Test
  void proposalCannotSupplyQuestionSourceOrFinalVerdict() {
    // given
    var json = JsonMapper.builder().build();
    var fields = Stream.of(HitReports.Proposal.class, HitReports.Item.class)
        .flatMap(type -> Stream.of(type.getRecordComponents())).map(RecordComponent::getName);
    // when / then
    assertThat(fields).doesNotContain("questionText", "passage", "options", "sourceText");
    assertThatThrownBy(() -> HitReports.decode(json.readTree(
        """
        {"items":[{"questionNo":1,"questionText":"본문"}]}
        """), HitReports.Create.class)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> HitReports.decode(json.readTree(
        """
        {"items":[{"questionNo":1,"verdict":"SAME"}]}
        """), HitReports.Create.class)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void confirmedPdfEmbedsLogoAndKoreanAndShowsFraction() throws Exception {
    // given
    var report = report(1);
    report.status = HitReports.Status.CONFIRMED;
    var row = new HitReportItem();
    row.questionNo = 1;
    row.questionType = "문법";
    row.verdict = HitReports.Verdict.SAME;
    row.evidenceRound = 1;
    row.evidenceQuestion = 3;
    var view = HitReports.view(report, "F2R 영어 교습소", List.of(row));
    // when
    try (var pdf = Loader.loadPDF(HitReportPdf.render(view))) {
      // then
      assertThat(pdf.getNumberOfPages()).isEqualTo(1);
      assertThat(new PDFTextStripper().getText(pdf)).contains("학교별 적중 리포트", "F2R 영어 교습소", "1/1 · 100.0%", "1회 3번");
      var resources = pdf.getPage(0).getResources();
      var hasLogo = false;
      for (var name : resources.getXObjectNames()) {
        hasLogo |= resources.getXObject(name) instanceof PDImageXObject;
      }
      assertThat(hasLogo).isTrue();
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2})
  void legacySmallStudentScoreGroupsAreOmittedFromTheReport(int count) {
    // given
    var report = report(0);
    report.studentSummary = new HitReports.StudentSummary(count, BigDecimal.valueOf(97), BigDecimal.valueOf(98));
    // when / then
    assertThat(HitReports.view(report, "시험 학원", List.of()).studentSummary()).isNull();
  }

  @ParameterizedTest
  @EnumSource(HitReports.Status.class)
  void hundredQuestionsAndLongSummaryLeaveClearanceAboveTheSecondPageLogo(HitReports.Status status) throws Exception {
    // given
    var report = report(100);
    report.status = status;
    report.trendSummary = "가".repeat(HitReports.TREND_SUMMARY_MAX);
    report.preparedSummary = "나".repeat(HitReports.PREPARED_SUMMARY_MAX);
    report.basisType = HitReports.BasisType.RANGE;
    report.basisNote = "다".repeat(HitReports.BASIS_NOTE_MAX);
    report.studentSummary = new HitReports.StudentSummary(3, new BigDecimal("91.25"), new BigDecimal("98.50"));
    var rows = IntStream.rangeClosed(1, 100).mapToObj(number -> {
      var row = new HitReportItem();
      row.questionNo = number;
      row.questionType = "문법";
      row.note = "문장 구조 평가";
      row.verdict = number == 100 && status == HitReports.Status.DRAFT
          ? HitReports.Verdict.UNVERIFIED : HitReports.Verdict.SAME;
      row.inBasis = number < 100;
      return row;
    }).toList();

    // when
    try (var pdf = Loader.loadPDF(HitReportPdf.render(HitReports.view(report, "시험 학원", rows)))) {
      // then
      assertThat(pdf.getNumberOfPages()).isEqualTo(2);
      var secondPage = pdf.getPage(1);
      var instructions = new PDFStreamParser(secondPage).parse();
      var bodyBaselines = new ArrayList<Float>();
      float imageTop = 0;
      for (int i = 0; i < instructions.size(); i++) {
        if (instructions.get(i) instanceof Operator operator) {
          if (operator.getName().equals("Td")) {
            bodyBaselines.add(((COSNumber) instructions.get(i - 1)).floatValue());
          } else if (operator.getName().equals("cm")) {
            imageTop = ((COSNumber) instructions.get(i - 3)).floatValue()
                + ((COSNumber) instructions.get(i - 1)).floatValue();
          } else if (operator.getName().equals("Do")) {
            break;
          }
        }
      }
      assertThat(imageTop).isPositive();
      float clearance = imageTop + 20;
      assertThat(bodyBaselines).isNotEmpty().allSatisfy(y -> assertThat(y).isGreaterThanOrEqualTo(clearance));
      var text = new PDFTextStripper();
      text.setStartPage(2);
      assertThat(text.getText(pdf)).contains("100 (제외)", "적중률", "시험 전체", "수강생 결과",
          "3명 · 평균 91.25점 · 최고 98.50점", "시험 학원 · F2R 코디");
    }
  }

  @Test
  void publicCardLinksToTheIndexablePageWithTheBasisRate() {
    // given
    var report = report(2);
    report.id = 41L;
    var rows = IntStream.rangeClosed(1, 2).mapToObj(number -> {
      var row = new HitReportItem();
      row.questionNo = number;
      row.inBasis = true;
      row.verdict = number == 1 ? HitReports.Verdict.SAME : HitReports.Verdict.MISS;
      return row;
    }).toList();
    // when
    var card = HitReports.card(HitReports.view(report, "시험 학원", rows));
    // then
    assertThat(card.path()).isEqualTo("/hit-reports/41");
    assertThat(card.rate()).isEqualTo("1/2 · 50.0%");
    assertThat(card.academyName()).isEqualTo("시험 학원");
    assertThat(card.title()).contains("시험중");
  }

  @Test
  void publicViewDropsTheStudentSummary() {
    // given
    var report = report(2);
    report.studentSummary = new HitReports.StudentSummary(3, BigDecimal.valueOf(90), BigDecimal.valueOf(99));
    var view = HitReports.view(report, "시험 학원", List.of());
    assertThat(view.studentSummary()).isNotNull();
    // when
    var shown = HitReports.withoutStudents(view);
    // then
    assertThat(shown.studentSummary()).isNull();
    assertThat(shown.heading()).isEqualTo(view.heading());
    assertThat(shown.rate()).isEqualTo(view.rate());
  }

  private static HitReport report(int questions) {
    var report = new HitReport();
    report.school = "시험중";
    report.grade = 3;
    report.examYear = 2026;
    report.semester = 2;
    report.examType = HitReports.ExamType.FINAL;
    report.subject = "영어";
    report.totalQuestions = questions;
    report.trendSummary = "문법 비중";
    report.preparedSummary = "관계대명사";
    report.createdAt = LocalDateTime.of(2026, 12, 3, 0, 0);
    return report;
  }
}
