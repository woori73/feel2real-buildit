package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import static org.assertj.core.api.Assertions.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;

class InboxPreviewTest {
  @Test
  void givenTwoLargePdfPages_whenPreviewing_thenReturnBoundedFirstPageAsPng() throws Exception {
    var bytes = new ByteArrayOutputStream();
    try (var doc = new PDDocument()) {
      doc.addPage(new PDPage(new PDRectangle(3000, 1000)));
      doc.addPage(new PDPage(new PDRectangle(1000, 3000)));
      doc.save(bytes);
    }
    var image =
        ImageIO.read(new ByteArrayInputStream(InboxPdfPreview.firstPage(bytes.toByteArray())));
    assertThat(image.getWidth()).isEqualTo(1000);
    assertThat(image.getHeight()).isBetween(332, 334);
  }

  @Test
  void givenOfficePackage_whenPreviewing_thenReturnOnlyBoundedText() throws Exception {
    var bytes = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(bytes)) {
      zip.putNextEntry(new ZipEntry("word/document.xml"));
      zip.write(
          ("<doc><t>연습</t><t>" + "가".repeat(2000) + "</t></doc>").getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
    }
    assertThat(InboxOfficePreview.excerpt("sample.docx", bytes.toByteArray()))
        .startsWith("연습 ")
        .hasSize(600);
  }
}
