package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExamVersion;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class VersionedExamPdfTest {
  @Test
  void givenPinnedQuestions_whenRenderingBothPdfs_thenEveryPageUsesTheVersionHashAndOnlyTheKeyShowsAnswers() throws Exception {
    // given: enough questions for multiple pages, independent of the database.
    String hash = "ab".repeat(32);
    var questions = IntStream.rangeClosed(1, 60).mapToObj(order -> new ExamVersions.Question((long) order,
        "EN", "NAESIN_MC5", "원본 발문 " + order, "시험 지문", "NONE", List.of("보기 갑", "보기 을"), List.of("a", "b"),
        "B", true, "보존된 해설", order, 4, null)).toList();
    var version = new ExamVersions.Version(new TpExamVersion(1L, 2, hash, "{}", LocalDateTime.now()),
        new ExamVersions.Snapshot("NAESIN-PDF", "버전 시험", null, 900, questions, Map.of()));

    // when
    try (var paper = Loader.loadPDF(VersionedExamPdf.render(version, false));
         var key = Loader.loadPDF(VersionedExamPdf.render(version, true))) {
      // then
      assertThat(paper.getNumberOfPages()).isGreaterThan(1);
      for (var doc : List.of(paper, key)) {
        assertThat(doc.getDocumentInformation().getCustomMetadataValue("ExamVersionSHA256")).isEqualTo(hash);
        for (int page = 1; page <= doc.getNumberOfPages(); page++) {
          var pageText = new PDFTextStripper();
          pageText.setStartPage(page);
          pageText.setEndPage(page);
          assertThat(pageText.getText(doc)).contains("SHA-256 " + hash);
        }
      }
      assertThat(new PDFTextStripper().getText(paper)).contains("원본 발문 60", "보기 을")
          .doesNotContain("보존된 해설", "정답 ②");
      assertThat(new PDFTextStripper().getText(key)).contains("정답 ②", "보존된 해설");
    }
  }
}
