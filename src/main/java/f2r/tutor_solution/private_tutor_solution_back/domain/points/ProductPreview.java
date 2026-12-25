package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/** 자료를 사기 전에 보여 줄 첫 쪽 그림(JPEG). 한 번 만들어 자료와 함께 저장한다. */
final class ProductPreview {
  private static final float WIDTH = 900;

  /** 그릴 수 없는 PDF면 null. 자료는 그대로 넣고 미리보기만 없다. */
  static byte[] firstPage(byte[] pdf) {
    try (var document = Loader.loadPDF(pdf); var out = new ByteArrayOutputStream()) {
      if (document.getNumberOfPages() == 0) return null;
      float width = document.getPage(0).getCropBox().getWidth();
      if (!(width > 0)) return null;
      var renderer = new PDFRenderer(document);
      renderer.setSubsamplingAllowed(true);
      BufferedImage image = renderer.renderImage(0, Math.min(2f, WIDTH / width), ImageType.RGB);
      ImageIO.write(image, "jpg", out);
      return out.toByteArray();
    } catch (IOException | RuntimeException unreadable) {
      return null;
    }
  }
}
