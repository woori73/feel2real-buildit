package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.*;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

class ExamSheetHwpxTest {
  private static Document xml(byte[] bytes) throws Exception {
    var f = DocumentBuilderFactory.newInstance();
    f.setNamespaceAware(true);
    return f.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
  }

  private static int count(Document doc, String path) throws Exception {
    return XPathFactory.newInstance()
        .newXPath()
        .evaluateExpression("count(" + path + ")", doc, Double.class)
        .intValue();
  }

  @Test
  void givenMultiPageExam_whenFillingForm_thenMatchColumnBreaksAndKeepOneQuestionParagraphPerItem()
      throws Exception {
    var exam = ExamSheetPdfTest.exam(6, 29);
    var print = Map.of(2, new ExamSheetPdf.Print("공통 <u>지문</u> & 확인", 3));
    var layout = ExamSheetPdf.render(exam, ExamSheetPdfTest.HEADER, print).paper();
    byte[] bytes = ExamSheetHwpx.render(exam, ExamSheetPdfTest.HEADER, print, layout.blocks());
    Map<String, byte[]> entries = new HashMap<>();
    try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      var first = zip.getNextEntry();
      assertThat(first.getName()).isEqualTo("mimetype");
      assertThat(first.getMethod()).isEqualTo(ZipEntry.STORED);
      assertThat(new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.US_ASCII))
          .isEqualTo("application/hwp+zip");
      for (ZipEntry e; (e = zip.getNextEntry()) != null; )
        entries.put(e.getName(), zip.readAllBytes());
    }
    var section = xml(entries.get("Contents/section0.xml"));
    var header = xml(entries.get("Contents/header.xml"));
    var text = section.getDocumentElement().getTextContent();
    assertThat(text)
        .contains("국어", "테스트 작업", "공통 지문 & 확인")
        .doesNotContain("{{body}}", "_", "창작 해설");
    assertThat(count(section, "/*/*[local-name()='p'][contains(.,'창작 발문')]"))
        .isEqualTo(exam.questions().size());
    var end = layout.blocks().getLast();
    assertThat(count(section, "/*/*[@columnBreak='1']"))
        .isEqualTo((end.lastPage() - 1) * 2 + end.lastColumn());
    assertThat(count(section, "//*[local-name()='colPr'][@colCount='2']")).isOne();
    assertThat(count(section, "//*[local-name()='autoNum'][@numType='PAGE']")).isPositive();
    assertThat(count(header, "//*[@keepWithNext='1'][@keepLines='1']")).isPositive();
    assertThat(count(header, "//*[local-name()='underline'][@type='BOTTOM']")).isPositive();
    assertThat(count(section, "/*/*[local-name()='p'][contains(.,'\u00a0\u00a0')]")).isEqualTo(3);
  }

  @Test
  void givenRepeatedImage_whenTypesetting_thenEmbedItOnceAndUseIndependentPictureControls()
      throws Exception {
    String path = "/naesin/test/new.webp";
    var pixels = new java.awt.image.BufferedImage(12, 9, java.awt.image.BufferedImage.TYPE_INT_RGB);
    var png = new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(pixels, "png", png);
    var exam = ExamSheetPdfTest.exam(2, 0);
    var imageExam =
        new ExamVersions.Snapshot(
            exam.examCode(),
            exam.title(),
            null,
            900,
            exam.questions(),
            Map.of(path, Base64.getEncoder().encodeToString(png.toByteArray())));
    var field = new ExamSheetPdf.Print("[[img:" + path + "]]", 0);
    var print = Map.of(1, field, 2, field);
    var layout = ExamSheetPdf.render(imageExam, ExamSheetPdfTest.HEADER, print).paper();
    var entries = new HashMap<String, byte[]>();
    try (var zip =
        new ZipInputStream(
            new ByteArrayInputStream(
                ExamSheetHwpx.render(
                    imageExam, ExamSheetPdfTest.HEADER, print, layout.blocks())))) {
      for (ZipEntry e; (e = zip.getNextEntry()) != null; )
        entries.put(e.getName(), zip.readAllBytes());
    }
    assertThat(entries)
        .containsKey("BinData/ExamImage1.png")
        .doesNotContainKey("BinData/ExamImage2.png");
    assertThat(
            count(xml(entries.get("Contents/section0.xml")), "//*[@binaryItemIDRef='ExamImage1']"))
        .isEqualTo(2);
    assertThat(
            count(xml(entries.get("Contents/content.hpf")), "//*[@href='BinData/ExamImage1.png']"))
        .isOne();
  }
}
