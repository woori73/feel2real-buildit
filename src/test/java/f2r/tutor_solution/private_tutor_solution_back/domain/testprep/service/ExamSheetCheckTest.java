package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ExamSheetCheckTest {
  @Test
  void givenOversizedBlockAndMissingGlyph_whenChecked_thenAllowFilesWithNumberAndGlyphWarning() {
    var exam = ExamSheetPdfTest.exam(1, 60);
    var sheets =
        ExamSheetPdf.render(
            exam, ExamSheetPdfTest.HEADER, Map.of(1, new ExamSheetPdf.Print("😀", 0)));
    var report = ExamSheetCheck.inspect(exam, sheets);
    assertThat(report.ok()).isTrue();
    assertThat(report.warnings())
        .anyMatch(w -> w.contains("1번"))
        .anyMatch(w -> w.contains("U+1F600 (1개)"));
  }

  @Test
  void givenIncorrectLayoutTableAndFooter_whenChecking_thenExplainEachFailure() {
    var exam = ExamSheetPdfTest.exam(2, 0);
    var sheets = ExamSheetPdf.render(exam, ExamSheetPdfTest.HEADER, Map.of());
    var bad =
        new ExamSheetPdf.Output(
            sheets.paper().pdf(),
            List.of(new ExamSheetPdf.Block(2, 1, 0, 1, 1, false)),
            List.of(),
            List.of(9),
            Map.of());
    var report = ExamSheetCheck.inspect(exam, new ExamSheetPdf.Sheets(bad, bad));
    assertThat(report.ok()).isFalse();
    assertThat(report.problems())
        .anyMatch(p -> p.contains("갈라졌"))
        .anyMatch(p -> p.contains("쪽수"))
        .anyMatch(p -> p.contains("정답표 문항"))
        .anyMatch(p -> p.contains("배점 합계"));
  }

  @Test
  void givenMissingFirstNumber_whenCheckingRenderedDocuments_thenReject() {
    var all = ExamSheetPdfTest.exam(2, 0);
    var gap =
        new ExamVersions.Snapshot(
            all.examCode(), all.title(), null, 900, List.of(all.questions().getLast()), Map.of());
    var report =
        ExamSheetCheck.inspect(gap, ExamSheetPdf.render(gap, ExamSheetPdfTest.HEADER, Map.of()));
    assertThat(report.problems()).anyMatch(p -> p.contains("연속"));
  }
}
