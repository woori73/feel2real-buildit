package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class ExamSheetPdfTest {
  static final ExamSheetPdf.Heading HEADER = new ExamSheetPdf.Heading("테스트학교", "2학년", "국어", null);

  static ExamVersions.Snapshot exam(int count, int lines) {
    var qs =
        IntStream.rangeClosed(1, count)
            .mapToObj(
                i ->
                    new ExamVersions.Question(
                        (long) i,
                        "KO",
                        "TEST",
                        "창작 발문 " + i,
                        "창작 문장\n".repeat(lines),
                        null,
                        List.of(),
                        List.of(),
                        "가",
                        true,
                        "창작 해설",
                        i,
                        3,
                        null))
            .toList();
    return new ExamVersions.Snapshot("TEST46", "테스트 작업", null, 900, qs, Map.of());
  }

  @Test
  void givenFiveShortQuestions_whenTypeset_thenOneColumnAndSeparateAnswerTable() throws Exception {
    var exam = exam(5, 0);
    var sheets = ExamSheetPdf.render(exam, HEADER, Map.of());
    var paper = sheets.paper();
    assertThat(paper.blocks())
        .allMatch(
            b ->
                b.firstColumn() == 0
                    && b.lastColumn() == 0
                    && b.firstPage() == 1
                    && b.lastPage() == 1);
    try (var doc = Loader.loadPDF(paper.pdf());
        var key = Loader.loadPDF(sheets.key().pdf())) {
      assertThat(doc.getNumberOfPages()).isOne();
      assertThat(doc.getPage(0).getResources().getXObjectNames()).isNotEmpty();
      assertThat(new PDFTextStripper().getText(doc))
          .contains("테스트학교", "2학년", "국어", "이름", "테스트 작업")
          .doesNotContain("창작 해설");
      var first = new PDFTextStripper();
      first.setEndPage(1);
      assertThat(first.getText(key)).contains("합계 15점", "문항 번호").doesNotContain("창작 해설");
      first.setStartPage(2);
      first.setEndPage(2);
      assertThat(first.getText(key)).contains("창작 해설");
      assertThat(sheets.key().table())
          .extracting(ExamSheetPdf.Answer::points)
          .containsExactly(3, 3, 3, 3, 3);
    }
  }

  @Test
  void givenThreePages_whenBlocksCannotFit_thenMoveWholeAndWriteFinalPageTotals() throws Exception {
    var paper = ExamSheetPdf.render(exam(6, 29), HEADER, Map.of()).paper();
    assertThat(paper.blocks())
        .allMatch(b -> b.firstColumn() == b.lastColumn() && b.firstPage() == b.lastPage());
    assertThat(paper.blocks().get(1).firstColumn()).isOne();
    try (var doc = Loader.loadPDF(paper.pdf())) {
      assertThat(doc.getNumberOfPages()).isEqualTo(3);
      for (int i = 1; i <= 3; i++) {
        var strip = new PDFTextStripper();
        strip.setStartPage(i);
        strip.setEndPage(i);
        assertThat(strip.getText(doc)).contains(i + "/3");
      }
    }
  }

  @Test
  void givenPassageAndThreeQuestions_whenSpaceRunsOut_thenPlacePassageWithFirstQuestion()
      throws Exception {
    var paper =
        ExamSheetPdf.render(
                exam(4, 18),
                HEADER,
                Map.of(2, new ExamSheetPdf.Print("[2~4] 다음 글\n" + "공통 내용\n".repeat(10), 0)))
            .paper();
    assertThat(paper.blocks().get(1)).isEqualTo(new ExamSheetPdf.Block(2, 1, 1, 1, 1, false));
    try (var doc = Loader.loadPDF(paper.pdf())) {
      assertThat(new PDFTextStripper().getText(doc)).contains("[2~4] 다음 글");
    }
  }

  @Test
  void givenThreeAnswerLinesAndMissingGlyph_whenRendered_thenDrawThreeRulesAndCountReplacement()
      throws Exception {
    var plain = ExamSheetPdf.render(exam(1, 0), HEADER, Map.of()).paper();
    var ruled =
        ExamSheetPdf.render(exam(1, 0), HEADER, Map.of(1, new ExamSheetPdf.Print("😀", 3))).paper();
    assertThat(ruled.replacements()).containsEntry("U+1F600", 1);
    try (var a = Loader.loadPDF(plain.pdf());
        var b = Loader.loadPDF(ruled.pdf())) {
      assertThat(new PDFTextStripper().getText(b)).doesNotContain("_");
      var base = new PDFStreamParser(a.getPage(0)).parse();
      var rules = new PDFStreamParser(b.getPage(0)).parse();
      assertThat(
              rules.stream()
                      .filter(token -> token instanceof Operator op && op.getName().equals("S"))
                      .count()
                  - base.stream()
                      .filter(token -> token instanceof Operator op && op.getName().equals("S"))
                      .count())
          .isEqualTo(3);
    }
  }
}
