package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.core.io.ClassPathResource;

/**
 * Factory printing shares measurement, wrapping, glyph fallback and pagination with published
 * exams.
 */
public final class ExamSheetPdf extends ExamPdfLayout {
  public record Heading(String school, String grade, String subject, String examName) {
    public String title(String fallback) {
      return examName == null || examName.isBlank() ? fallback : examName;
    }

    String course() {
      return java.util.stream.Stream.of(school, grade, subject)
          .filter(s -> s != null && !s.isBlank())
          .collect(java.util.stream.Collectors.joining("  ·  "));
    }
  }

  public record Print(String commonPassage, int answerLines) {}

  public record Block(
      int number,
      int firstPage,
      int firstColumn,
      int lastPage,
      int lastColumn,
      boolean oversized) {}

  public record Answer(int number, int points) {}

  public record Output(
      byte[] pdf,
      List<Block> blocks,
      List<Answer> table,
      List<Integer> footerTotals,
      Map<String, Integer> replacements) {}

  public record Sheets(Output paper, Output key) {}

  private final ExamVersions.Snapshot exam;
  private final Heading heading;
  private final boolean key;
  private final List<Block> blocks = new ArrayList<>();
  private final List<Answer> table = new ArrayList<>();

  private ExamSheetPdf(PDDocument doc, ExamVersions.Snapshot exam, Heading heading, boolean key)
      throws IOException {
    super(doc, exam, true);
    this.exam = exam;
    this.heading = heading;
    this.key = key;
  }

  public static Sheets render(
      ExamVersions.Snapshot exam, Heading heading, Map<Integer, Print> printing) {
    return new Sheets(
        renderOne(exam, heading, printing, false), renderOne(exam, heading, printing, true));
  }

  private static Output renderOne(
      ExamVersions.Snapshot exam, Heading heading, Map<Integer, Print> printing, boolean key) {
    try (var doc = new PDDocument();
        var layout = new ExamSheetPdf(doc, exam, heading, key)) {
      layout.nextPage();
      if (key) {
        layout.answerTable();
        layout.nextPage();
      }
      for (var question : exam.questions()) {
        var print = printing.getOrDefault(question.order(), new Print(null, 0));
        var span =
            layout.place(
                layout.questionRows(question, key, print.commonPassage(), print.answerLines()));
        layout.blocks.add(
            new Block(
                question.order(),
                span.start().page(),
                span.start().column(),
                span.end().page(),
                span.end().column(),
                span.oversized()));
      }
      layout.close();
      var totals = new ArrayList<Integer>();
      for (int n = 1; n <= doc.getNumberOfPages(); n++) {
        layout.canvas =
            new PDPageContentStream(
                doc, doc.getPage(n - 1), PDPageContentStream.AppendMode.APPEND, true, true);
        int total = doc.getNumberOfPages();
        layout.line(n + "/" + total, PAPER.getWidth() / 2 - 10, 29, 10, 65);
        totals.add(total);
        layout.close();
      }
      var bytes = new ByteArrayOutputStream();
      doc.save(bytes);
      return new Output(
          bytes.toByteArray(),
          List.copyOf(layout.blocks),
          List.copyOf(layout.table),
          List.copyOf(totals),
          Map.copyOf(layout.replacements));
    } catch (IOException e) {
      throw new UncheckedIOException("시험지 조판 실패", e);
    }
  }

  @Override
  float columnTop() {
    return pageNo == 1 ? TOP - 45 : TOP;
  }

  @Override
  void header() throws IOException {
    float top = PAPER.getHeight() - MARGIN;
    float full = PAPER.getWidth() - 2 * MARGIN;
    String title = heading.title(exam.title());
    if (pageNo > 1) {
      line(supported(title + (key ? "  ·  정답·해설" : "")), MARGIN, top, 14, full);
      return;
    }
    try (var in = new ClassPathResource("static/img/F2R_logo_pure.png").getInputStream()) {
      var logo = PDImageXObject.createFromByteArray(document, in.readAllBytes(), "F2R");
      float scale = Math.min(70f / logo.getWidth(), 45f / logo.getHeight());
      canvas.drawImage(
          logo, MARGIN + 5, top - 48, scale * logo.getWidth(), scale * logo.getHeight());
    }
    float x = MARGIN + 83;
    for (int n = 0; n <= 3; n++)
      rule(n == 0 || n == 3 ? MARGIN : x, top - n * 24, MARGIN + full, top - n * 24);
    for (float edge : List.of(MARGIN, x, MARGIN + full)) rule(edge, top, edge, top - 72);
    line(supported(heading.course()), x + 5, top - 17, 12, full - 90);
    line(supported(title + (key ? "  ·  정답·해설" : "")), x + 5, top - 41, 15, full - 90);
    line(
        "반 (        )     번호 (        )     이름 (                       )",
        x + 5,
        top - 65,
        11,
        full - 90);
  }

  private void answerTable() throws IOException {
    int count = exam.questions().size();
    int perGroup = Math.max(1, (count + 1) / 2);
    float height = Math.min(20, (columnTop() - BOTTOM - 50) / (perGroup + 1));
    int sum = 0;
    for (int i = 0; i < count; i++) {
      var q = exam.questions().get(i);
      int points = q.points() == null ? 0 : q.points();
      float x = MARGIN + (i / perGroup) * (WIDTH + GUTTER);
      float y = columnTop() - (i % perGroup + 1) * height;
      if (i % perGroup == 0) line("문항 번호         정답             배점", x, y + height, 11, WIDTH);
      line(String.valueOf(q.order()), x + 2, y, 10, 40);
      line(supported(answerLabel(q)), x + 82, y, 10, 92);
      line(points + "점", x + 175, y, 10, 50);
      rule(x, y - 3, x + WIDTH, y - 3);
      table.add(new Answer(q.order(), points));
      sum += points;
    }
    line("합계 " + sum + "점", MARGIN, columnTop() - (perGroup + 2) * height, 12, WIDTH);
  }
}
