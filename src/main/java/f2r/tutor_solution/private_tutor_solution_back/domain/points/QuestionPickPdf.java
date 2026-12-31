package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.multipdf.LayerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.util.Matrix;
import org.springframework.core.io.ClassPathResource;

/** 고른 문항 조각을 A4 두 단에 차례로 놓는다. 앞에 문제, 새 쪽부터 정답과 해설이다. */
final class QuestionPickPdf {
  static final float COLUMN = 249.5f; // 88mm
  static final float MAX_STRIP = 700;
  private static final float LEFT = 36;
  private static final float GAP = 24;
  private static final float TOP = 800;
  private static final float BOTTOM = 46;
  private static final float LABEL = 17;
  private static final float SPACE = 16;
  private static final String FONT = "pre-high-english/fonts/NotoSansKR-Regular.ttf";

  /** 조각 하나. {@code page}는 문제 쪽이고 해설은 바로 다음 쪽이다. */
  record Strip(long source, int page, String label) {}

  private final PDDocument out = new PDDocument();
  private final Map<Long, PDDocument> open = new HashMap<>();
  private LayerUtility layers;
  private PDType0Font font;
  private PDPageContentStream canvas;
  private int column;
  private float top;
  private float y;

  private QuestionPickPdf() {}

  static byte[] render(String book, Map<Long, byte[]> sources, List<Strip> strips) throws IOException {
    var made = new QuestionPickPdf();
    try (var fontSource = new ClassPathResource(FONT).getInputStream(); var bytes = new ByteArrayOutputStream()) {
      made.font = PDType0Font.load(made.out, fontSource);
      made.layers = new LayerUtility(made.out);
      for (var source : sources.entrySet()) made.open.put(source.getKey(), Loader.loadPDF(source.getValue()));
      made.section(book + " 변형문제", strips.size() + "문항      이름                              ", strips, 0);
      made.section("정답과 해설", "", strips, 1);
      made.canvas.close();
      made.numbers();
      made.out.save(bytes);
      return bytes.toByteArray();
    } finally {
      for (var source : made.open.values()) source.close();
      made.out.close();
    }
  }

  private void section(String title, String right, List<Strip> strips, int offset) throws IOException {
    newPage();
    text(title, 15, LEFT, TOP - 6);
    text(right, 10, LEFT + 2 * COLUMN + GAP - width(right, 10), TOP - 4);
    line(LEFT, TOP - 16, LEFT + 2 * COLUMN + GAP, TOP - 16);
    top = y = TOP - 34;
    int number = 1;
    for (var strip : strips) {
      var form = layers.importPageAsForm(open.get(strip.source()), strip.page() + offset);
      var box = form.getBBox();
      if (y - LABEL - box.getHeight() < BOTTOM && y < top) nextColumn();
      float x = LEFT + column * (COLUMN + GAP);
      text(number + ".", 11, x, y - 10);
      text(strip.label(), 8, x + COLUMN - width(strip.label(), 8), y - 10);
      y -= LABEL + box.getHeight();
      canvas.saveGraphicsState();
      canvas.transform(Matrix.getTranslateInstance(x - box.getLowerLeftX(), y - box.getLowerLeftY()));
      canvas.drawForm(form);
      canvas.restoreGraphicsState();
      y -= SPACE;
      number++;
    }
  }

  private void nextColumn() throws IOException {
    if (column == 0) {
      column = 1;
      y = top;
    } else {
      newPage();
    }
  }

  private void newPage() throws IOException {
    if (canvas != null) canvas.close();
    var page = new PDPage(PDRectangle.A4);
    out.addPage(page);
    canvas = new PDPageContentStream(out, page);
    column = 0;
    top = y = TOP;
  }

  private void numbers() throws IOException {
    int count = out.getNumberOfPages();
    for (int i = 0; i < count; i++) {
      try (var foot = new PDPageContentStream(out, out.getPage(i), PDPageContentStream.AppendMode.APPEND, true, true)) {
        canvas = foot;
        String at = i + 1 + " / " + count;
        text(at, 9, (PDRectangle.A4.getWidth() - width(at, 9)) / 2, 26);
        text("F2R", 9, LEFT + 2 * COLUMN + GAP - width("F2R", 9), 26);
      }
    }
  }

  private float width(String text, float size) throws IOException {
    return font.getStringWidth(text) / 1000 * size;
  }

  private void text(String text, float size, float x, float at) throws IOException {
    canvas.beginText();
    canvas.setFont(font, size);
    canvas.newLineAtOffset(x, at);
    canvas.showText(text);
    canvas.endText();
  }

  private void line(float x1, float y1, float x2, float y2) throws IOException {
    canvas.setLineWidth(.8f);
    canvas.moveTo(x1, y1);
    canvas.lineTo(x2, y2);
    canvas.stroke();
  }
}
