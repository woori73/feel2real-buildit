package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.core.io.ClassPathResource;

final class HitReportPdf {
  static final String LOGO = "static/img/F2R_logo_pure.png";
  // The footer logo ends at 58 pt. Leave a 20 pt gap below the report body.
  private static final float CONTENT_BOTTOM = 78;
  private static final float PARAGRAPH_LINE_HEIGHT = 11;
  private static final float PARAGRAPH_GAP = 12;
  private static final float REPORT_SUMMARY_GAP = 18;
  private static final float STUDENT_SUMMARY_GAP = 5;
  private static final String FONT = "pre-high-english/fonts/NotoSansKR-Regular.ttf";

  private HitReportPdf() {}

  static byte[] render(HitReports.Report report) throws IOException {
    try (var doc = new PDDocument(); var fontSource = new ClassPathResource(FONT).getInputStream();
         var logoSource = new ClassPathResource(LOGO).getInputStream(); var out = new ByteArrayOutputStream()) {
      var font = PDType0Font.load(doc, fontSource);
      var logo = PDImageXObject.createFromByteArray(doc, logoSource.readAllBytes(), "F2R");
      var rows = report.items();
      String basis = report.basisType() == HitReports.BasisType.ALL ? "시험 전체" : report.basisNote();
      String rate = report.rate().display() == null ? "" : report.rate().display() + " · ";
      String overall = report.basisType() == HitReports.BasisType.RANGE && report.overall().display() != null
          ? " · 시험 전체 " + report.overall().display() : "";
      var rateLines = paragraphLines(font, rate + basis + overall);
      var students = report.studentSummary();
      var studentLines = students == null ? List.<String>of() : paragraphLines(font,
          students.count() + "명 · 평균 " + students.average().toPlainString()
              + "점 · 최고 " + students.highest().toPlainString() + "점");
      float summaryHeight = REPORT_SUMMARY_GAP + paragraphHeight(rateLines)
          + (studentLines.isEmpty() ? 0 : STUDENT_SUMMARY_GAP + paragraphHeight(studentLines));

      int start = 0;
      for (int index = 0; ; index++) {
        var page = new PDPage(PDRectangle.A4);
        doc.addPage(page);
        try (var canvas = new PDPageContentStream(doc, page)) {
          float y = 802;
          if (report.heading().status() == HitReports.Status.DRAFT) {
            String draft = report.unverified() == 0 ? "초안 — 최종 확정 대기" : "초안 — 확인 중 " + report.unverified() + "문항";
            line(canvas, font, draft, 11, 38, y, 515);
            y -= 18;
          }
          if (index == 0) {
            line(canvas, font, "학교별 적중 리포트", 19, 38, y, 515);
            line(canvas, font, report.heading().title() + " · 실제 시험 " + report.heading().totalQuestions() + "문항",
                11, 38, y -= 23, 515);
            y = paragraph(canvas, font, "출제 경향 분석", paragraphLines(font, report.trendSummary()), y - 21);
            y = paragraph(canvas, font, "준비 범위", paragraphLines(font,
                report.preparedRounds() + "회 · " + report.preparedQuestions() + "문항 · " + report.preparedSummary()), y - 5);
            line(canvas, font, "적중 비교", 10, 38, y - 5, 515);
            y -= 20;
          }
          line(canvas, font, "번호", 9, 38, y, 40);
          line(canvas, font, "유형 · 평가 요소", 9, 86, y, 252);
          line(canvas, font, "판정", 9, 352, y, 95);
          line(canvas, font, "예상문제 근거", 9, 454, y, 103);
          float rowHeight = index == 0 ? 12 : 10;
          int remaining = rows.size() - start;
          boolean last = index > 0 || remaining * rowHeight + summaryHeight <= y - CONTENT_BOTTOM;
          int end = last ? rows.size() : Math.min(rows.size() - 1, start + (int) ((y - CONTENT_BOTTOM) / rowHeight));
          if (index > 0) {
            rowHeight = Math.min(rowHeight, (y - CONTENT_BOTTOM - summaryHeight) / remaining);
          }
          for (var row : rows.subList(start, end)) {
            y -= rowHeight;
            line(canvas, font, row.questionNo() + (row.inBasis() ? "" : " (제외)"), 8, 38, y, 45);
            String note = row.note() == null || row.note().isBlank() ? "" : " · " + row.note();
            line(canvas, font, row.questionType() + note, 8, 86, y, 252);
            line(canvas, font, row.verdict().label(), 8, 352, y, 95);
            line(canvas, font, row.evidence() == null ? "" : row.evidence().label(), 8, 454, y, 103);
          }
          if (last) {
            y = paragraph(canvas, font, "적중률", rateLines, y - REPORT_SUMMARY_GAP);
            if (!studentLines.isEmpty()) {
              paragraph(canvas, font, "수강생 결과", studentLines, y - STUDENT_SUMMARY_GAP);
            }
          }
          float logoHeight = 20;
          canvas.drawImage(logo, 38, 38, Math.min(80, logoHeight * logo.getWidth() / logo.getHeight()), logoHeight);
          line(canvas, font, report.academyName() + " · F2R 코디 · " + report.createdAt().toLocalDate(),
              9, 124, 49, 425);
          line(canvas, font, "적중 판정은 실제 시험지와 문항별로 대조한 결과입니다", 8, 124, 36, 425);
          if (last) break;
          start = end;
        }
      }
      doc.save(out);
      return out.toByteArray();
    }
  }

  private static List<String> paragraphLines(PDType0Font font, String text) throws IOException {
    return wrap(font, printable(font, text), 9, 515);
  }

  private static float paragraphHeight(List<String> rows) {
    return rows.size() * PARAGRAPH_LINE_HEIGHT + PARAGRAPH_GAP;
  }

  private static float paragraph(PDPageContentStream canvas, PDType0Font font, String title, List<String> rows, float y)
      throws IOException {
    line(canvas, font, title, 10, 38, y, 515);
    for (String row : rows) {
      line(canvas, font, row, 9, 38, y -= PARAGRAPH_LINE_HEIGHT, 515);
    }
    return y - PARAGRAPH_GAP;
  }

  private static List<String> wrap(PDType0Font font, String text, float size, int width) throws IOException {
    var rows = new ArrayList<String>();
    var row = new StringBuilder();
    float used = 0;
    for (int cp : text.codePoints().toArray()) {
      String glyph = Character.toString(cp);
      float next = font.getStringWidth(glyph) * size / 1000;
      if (used + next > width) {
        rows.add(row.toString());
        row.setLength(0);
        used = 0;
      }
      row.append(glyph);
      used += next;
    }
    if (!row.isEmpty()) rows.add(row.toString());
    return rows;
  }

  private static String printable(PDType0Font font, String text) throws IOException {
    var safe = new StringBuilder();
    for (int cp : text.codePoints().toArray()) {
      String glyph = Character.toString(cp);
      try {
        font.getStringWidth(glyph);
        safe.append(glyph);
      } catch (IllegalArgumentException e) {
        safe.append('?');
      }
    }
    return safe.toString();
  }

  private static void line(PDPageContentStream canvas, PDType0Font font, String text, float size,
                           float x, float y, float width) throws IOException {
    String value = printable(font, text);
    float naturalWidth = font.getStringWidth(value) * size / 1000;
    canvas.beginText();
    canvas.setFont(font, naturalWidth > width ? width * size / naturalWidth : size);
    canvas.newLineAtOffset(x, y);
    canvas.showText(value);
    canvas.endText();
  }
}
