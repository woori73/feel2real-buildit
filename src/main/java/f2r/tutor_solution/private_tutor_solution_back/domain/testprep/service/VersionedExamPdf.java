package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.core.io.ClassPathResource;

final class VersionedExamPdf implements AutoCloseable {
  private static final PDRectangle PAPER = PDRectangle.A4;
  private static final float MARGIN = 40;
  private static final float GUTTER = 26;
  private static final float WIDTH = (PAPER.getWidth() - 2 * MARGIN - GUTTER) / 2;
  private static final float TOP = PAPER.getHeight() - 90;
  private static final float BOTTOM = 52;
  private static final float TEXT_SIZE = 10;
  private static final float LINE = 15;
  private static final String CIRCLED = "①②③④⑤";
  private static final Pattern TEXT_PART = Pattern.compile("<u>|</u>|\\R|\\h+|[^\\s<]+|<");

  private final PDDocument document;
  private final PDType0Font font;
  private final ExamVersions.Version version;
  private final Map<String, PDImageXObject> images = new HashMap<>();
  private final Map<Integer, String> glyphs = new HashMap<>();
  private final String label;
  private PDPageContentStream canvas;
  private int column;
  private int pageNo;
  private float y;

  private interface Row {
    float height();
    void draw(float x, float y) throws IOException;
  }

  private VersionedExamPdf(PDDocument document, ExamVersions.Version version, boolean answers) throws IOException {
    this.document = document;
    this.version = version;
    this.label = answers ? "정답·해설" : "문제지";
    try (var input = new ClassPathResource("pre-high-english/fonts/NotoSansKR-Regular.ttf").getInputStream()) {
      this.font = PDType0Font.load(document, input);
    }
  }

  static byte[] render(ExamVersions.Version version, boolean answers) {
    try (var doc = new PDDocument()) {
      try (var layout = new VersionedExamPdf(doc, version, answers)) {
        for (var item : version.snapshot().questions()) layout.add(item, answers);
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

  private void add(ExamVersions.Question q, boolean answers) throws IOException {
    var rows = new ArrayList<Row>();
    if (answers) {
      addContent(rows, q.order() + ". 정답 " + answerLabel(q));
      addContent(rows, q.explanation());
      if (q.points() != null) addContent(rows, "배점 " + q.points() + "점");
    } else {
      addContent(rows, q.order() + ". " + q.prompt());
      addContent(rows, q.body());
      var choices = new ArrayList<String>();
      boolean choicesInImage = !q.choices().isEmpty() && q.choices().size() <= CIRCLED.length()
          && java.util.stream.IntStream.range(0, q.choices().size())
              .allMatch(i -> choiceLabel(i).equals(q.choices().get(i).strip()));
      if (!choicesInImage) {
        for (int i = 0; i < q.choices().size(); i++) choices.add(choiceLabel(i) + " " + q.choices().get(i));
      }
      String singleLine = String.join("    ", choices);
      if (!singleLine.isBlank() && !singleLine.contains("\n") && !singleLine.contains("<u>")
          && !ExamVersions.IMAGE.matcher(singleLine).find()
          && width(supported(singleLine), TEXT_SIZE) <= WIDTH) {
        rows.add(textRow(supported(singleLine), new BitSet()));
      } else {
        for (String choice : choices) addContent(rows, choice);
      }
    }
    if (canvas == null) nextPage();
    float blockHeight = (float) rows.stream().mapToDouble(Row::height).sum();
    if (blockHeight <= TOP - BOTTOM && y - blockHeight < BOTTOM) nextColumn();
    for (Row row : rows) {
      if (y - row.height() < BOTTOM) nextColumn();
      row.draw(MARGIN + column * (WIDTH + GUTTER), y);
      y -= row.height();
    }
    y -= 10;
  }

  private void addContent(List<Row> rows, String content) throws IOException {
    if (content == null || content.isBlank()) return;
    var matcher = ExamVersions.IMAGE.matcher(content);
    int start = 0;
    while (matcher.find()) {
      addText(rows, content.substring(start, matcher.start()));
      rows.add(imageRow(matcher.group(1)));
      start = matcher.end();
    }
    addText(rows, content.substring(start));
  }

  private static String choiceLabel(int i) {
    return i >= 0 && i < CIRCLED.length() ? String.valueOf(CIRCLED.charAt(i)) : (i + 1) + ".";
  }

  private static String answerLabel(ExamVersions.Question q) {
    if (!Boolean.TRUE.equals(q.autoScore()) || q.answerKey() == null) return "교사 채점";
    if (q.choiceIds().isEmpty()) return q.answerKey();
    return Pattern.compile(",").splitAsStream(q.answerKey()).map(String::strip)
        .map(key -> key.matches("[A-E]") ? choiceLabel(key.charAt(0) - 'A') : key)
        .collect(java.util.stream.Collectors.joining(", "));
  }

  private void addText(List<Row> rows, String text) throws IOException {
    if (text.isBlank()) return;
    var parts = TEXT_PART.matcher(text.strip());
    var line = new StringBuilder();
    var underlines = new BitSet();
    boolean underline = false;
    while (parts.find()) {
      String part = parts.group();
      if ("<u>".equals(part) || "</u>".equals(part)) {
        underline = "<u>".equals(part);
      } else if (part.matches("\\R")) {
        rows.add(textRow(line.toString(), underlines));
        line = new StringBuilder();
        underlines = new BitSet();
      } else {
        String safe = supported(part);
        if (line.length() > 0 && !safe.isBlank() && width(line + safe, TEXT_SIZE) > WIDTH) {
          rows.add(textRow(line.toString().stripTrailing(), underlines));
          line = new StringBuilder();
          underlines = new BitSet();
        }
        if (underline) underlines.set(line.length(), line.length() + safe.length());
        line.append(safe);
      }
    }
    if (!line.isEmpty()) rows.add(textRow(line.toString(), underlines));
  }

  private Row textRow(String value, BitSet underlines) {
    return new Row() {
      public float height() { return LINE; }
      public void draw(float x, float y) throws IOException {
        float baseline = y - TEXT_SIZE;
        float rowWidth = width(value, TEXT_SIZE);
        float size = rowWidth > WIDTH ? TEXT_SIZE * WIDTH / rowWidth : TEXT_SIZE;
        line(value, x, baseline, size, WIDTH);
        for (int start = underlines.nextSetBit(0); start >= 0 && start < value.length();
            start = underlines.nextSetBit(underlines.nextClearBit(start))) {
          int end = Math.min(value.length(), underlines.nextClearBit(start));
          canvas.setLineWidth(0.45f);
          canvas.moveTo(x + width(value.substring(0, start), size), baseline - 2);
          canvas.lineTo(x + width(value.substring(0, end), size), baseline - 2);
          canvas.stroke();
        }
      }
    };
  }

  private Row imageRow(String path) throws IOException {
    PDImageXObject drawing = images.get(path);
    if (drawing == null) {
      var data = Base64.getDecoder().decode(version.snapshot().images().get(path));
      try (var input = new ByteArrayInputStream(data)) {
        drawing = LosslessFactory.createFromImage(document, ImageIO.read(input));
      }
      images.put(path, drawing);
    }
    PDImageXObject image = drawing;
    float scale = Math.min(WIDTH / image.getWidth(), 260f / image.getHeight());
    float height = image.getHeight() * scale;
    return new Row() {
      public float height() { return height + 6; }
      public void draw(float x, float y) throws IOException {
        canvas.drawImage(image, x, y - height, image.getWidth() * scale, height);
      }
    };
  }

  private void nextColumn() throws IOException {
    if (column == 0) {
      column = 1;
      y = TOP;
    } else {
      nextPage();
    }
  }

  private void nextPage() throws IOException {
    close();
    var page = new PDPage(PAPER);
    document.addPage(page);
    canvas = new PDPageContentStream(document, page);
    pageNo++;
    column = 0;
    y = TOP;
    float fullWidth = PAPER.getWidth() - 2 * MARGIN;
    line(supported(version.snapshot().title()), MARGIN, PAPER.getHeight() - MARGIN, 17, fullWidth);
    line(label + "  ·  v" + version.number(), MARGIN, PAPER.getHeight() - MARGIN - 22, 11, fullWidth);
    line("SHA-256 " + version.hash() + "  ·  " + pageNo, MARGIN, 32, 8, fullWidth);
  }

  private String supported(String text) throws IOException {
    var safe = new StringBuilder();
    for (int i = 0; i < text.length();) {
      int codePoint = text.codePointAt(i);
      i += Character.charCount(codePoint);
      if (codePoint == '\r' || codePoint == '\n') safe.appendCodePoint(codePoint);
      else if (Character.isWhitespace(codePoint)) safe.append(' ');
      else {
        String glyph = glyphs.get(codePoint);
        if (glyph == null) {
          glyph = Character.toString(codePoint);
          try {
            font.getStringWidth(glyph);
          } catch (IllegalArgumentException unsupported) {
            glyph = "□";
          }
          glyphs.put(codePoint, glyph);
        }
        safe.append(glyph);
      }
    }
    return safe.toString();
  }

  private float width(String value, float size) throws IOException {
    return font.getStringWidth(value) * size / 1000;
  }

  private void line(String value, float x, float y, float size, float maxWidth) throws IOException {
    if (value.isEmpty()) return;
    float width = width(value, size);
    canvas.beginText();
    canvas.setFont(font, width > maxWidth ? size * maxWidth / width : size);
    canvas.newLineAtOffset(x, y);
    canvas.showText(value);
    canvas.endText();
  }

  @Override
  public void close() throws IOException {
    if (canvas != null) {
      canvas.close();
      canvas = null;
    }
  }
}
