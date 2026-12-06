package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/** Serve a static first page so phone WebViews do not need a PDF plug-in. */
final class InboxPdfPreview {
  private static final int MAX_EDGE = 1000;

  static byte[] firstPage(byte[] pdf) throws IOException {
    try (var document = Loader.loadPDF(pdf)) {
      if (document.getNumberOfPages() == 0) throw InboxFiles.invalid();
      var box = document.getPage(0).getCropBox();
      float edge = Math.max(box.getWidth(), box.getHeight());
      if (!Float.isFinite(edge) || box.getWidth() <= 0 || box.getHeight() <= 0)
        throw InboxFiles.invalid();
      var renderer = new PDFRenderer(document);
      renderer.setSubsamplingAllowed(true);
      BufferedImage image = renderer.renderImage(0, Math.min(1.5f, MAX_EDGE / edge), ImageType.RGB);
      try (var out = new ByteArrayOutputStream()) {
        ImageIO.write(image, "png", out);
        return out.toByteArray();
      } finally {
        image.flush();
      }
    } catch (IOException invalidPdf) {
      throw InboxFiles.invalid();
    }
  }
}
