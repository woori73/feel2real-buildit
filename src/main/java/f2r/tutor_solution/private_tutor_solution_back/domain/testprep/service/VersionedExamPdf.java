package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.apache.pdfbox.pdmodel.PDDocument;

final class VersionedExamPdf extends ExamPdfLayout {
  private final ExamVersions.Version version;
  private final String label;

  private VersionedExamPdf(PDDocument document, ExamVersions.Version version, boolean answers) throws IOException {
    super(document, version.snapshot(), false);
    this.version = version;
    this.label = answers ? "정답·해설" : "문제지";
  }

  static byte[] render(ExamVersions.Version version, boolean answers) {
    try (var doc = new PDDocument()) {
      try (var layout = new VersionedExamPdf(doc, version, answers)) {
        for (var item : version.snapshot().questions()) layout.place(layout.questionRows(item, answers, null, 0));
      }
      doc.getDocumentInformation().setTitle(version.snapshot().title());
      doc.getDocumentInformation().setCustomMetadataValue("ExamVersionSHA256", version.hash());
      var output = new ByteArrayOutputStream();
      doc.save(output);
      return output.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException("내신 시험 PDF를 만들 수 없습니다.", e);
    }
  }

  @Override
  void header() throws IOException {
    float fullWidth = PAPER.getWidth() - 2 * MARGIN;
    line(supported(version.snapshot().title()), MARGIN, PAPER.getHeight() - MARGIN, 17, fullWidth);
    line(label + "  ·  v" + version.number(), MARGIN, PAPER.getHeight() - MARGIN - 22, 11, fullWidth);
    line("SHA-256 " + version.hash() + "  ·  " + pageNo, MARGIN, 32, 8, fullWidth);
  }

}
