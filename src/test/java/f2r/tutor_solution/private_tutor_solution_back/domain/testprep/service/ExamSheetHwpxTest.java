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
    var sheets = ExamSheetPdf.render(exam, ExamSheetPdfTest.HEADER, print);
    var layout = sheets.paper();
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
    assertThat(section.getXmlStandalone()).isTrue();
    assertThat(header.getXmlStandalone()).isTrue();
    var text = section.getDocumentElement().getTextContent();
    assertThat(text)
        .contains("국어", "테스트 작업", "공통 지문 & 확인")
        .doesNotContain("{{body}}", "_", "창작 해설");
    assertThat(text).contains("총쪽수 " + layout.blocks().getLast().lastPage()).doesNotContain("○학년");
    try (var logo = new org.springframework.core.io.ClassPathResource("static/img/F2R_logo_pure.png").getInputStream()) {
      assertThat(entries.get("BinData/image1.png")).isEqualTo(logo.readAllBytes());
    }
    assertThat(count(section, "/*/*[local-name()='p'][contains(.,'창작 발문')]"))
        .isEqualTo(exam.questions().size());
    var end = layout.blocks().getLast();
    assertThat(count(section, "/*/*[@columnBreak='1']"))
        .isEqualTo((end.lastPage() - 1) * 2 + end.lastColumn());
    assertThat(count(section, "//*[local-name()='colPr'][@colCount='2']")).isOne();
    assertThat(count(section, "//*[local-name()='autoNum'][@numType='PAGE']")).isPositive();
    assertThat(count(header, "//*[@keepWithNext='1'][@keepLines='1']")).isPositive();
    assertThat(count(header, "//*[local-name()='underline'][@type='BOTTOM']")).isPositive();
    var xpath = XPathFactory.newInstance().newXPath();
    String answerParagraphs = "/*/*[local-name()='p'][.//*[local-name()='tab']]";
    assertThat(count(section, answerParagraphs)).isEqualTo(3);
    assertThat(count(section, answerParagraphs + "[.=' .']")).isEqualTo(3);
    assertThat(
            count(
                section,
                answerParagraphs + "//*[local-name()='tab'][@type='RIGHT' and @leader='SOLID']"))
        .isEqualTo(3);
    assertThat(count(section, answerParagraphs + "/*[local-name()='run'][@charPrIDRef!='0']"))
        .isZero();
    for (int i = 1; i <= 3; i++) {
      String id = xpath.evaluate("(" + answerParagraphs + ")[" + i + "]/@paraPrIDRef", section);
      String style = "//*[local-name()='paraPr'][@id='" + id + "']";
      assertThat(count(header, style + "//*[local-name()='left'][number(@value)>0]")).isPositive();
      String tab = xpath.evaluate(style + "/@tabPrIDRef", header);
      assertThat(
              count(
                  header,
                  "//*[local-name()='tabPr'][@id='"
                      + tab
                      + "']/*[@type='RIGHT' and @leader='SOLID' and @pos='24661']"))
          .isOne();
    }
    assertThat(count(section, "/*/*[1]//*[local-name()='colPr'][@colCount='1']")).isOne();
    String firstQuestion = "/*/*[local-name()='p'][contains(.,'창작 발문')][1]";
    assertThat(
            count(
                section,
                firstQuestion + "/preceding-sibling::*[1]//*[local-name()='colPr'][@colCount='2']"))
        .isOne();
    assertThat(
            count(section, "/*/*[contains(.,'창작 발문') or .=' .']//*[local-name()='linesegarray']"))
        .isZero();
    for (var block : layout.blocks()) {
      String question = "/*/*[local-name()='p'][contains(.,'창작 발문 " + block.number() + "')]";
      String br = xpath.evaluate(question + "/@columnBreak", section);
      var prev = block.number() == 1 ? null : layout.blocks().get(block.number() - 2);
      boolean moved =
          prev != null
              && (block.firstColumn() != prev.lastColumn() || block.firstPage() != prev.lastPage());
      assertThat(br).isEqualTo(moved ? "1" : "0");
    }
    // The director can open this synthetic fixture in Hangul from the CI test-report artifact.
    var samples = java.nio.file.Files.createDirectories(java.nio.file.Path.of("build/reports/exam-typeset"));
    java.nio.file.Files.write(samples.resolve("exam.hwpx"), bytes);
    java.nio.file.Files.write(samples.resolve("exam.pdf"), layout.pdf());
    java.nio.file.Files.write(samples.resolve("answers.pdf"), sheets.key().pdf());
  }

  @Test
  void givenCachedTemplateParagraphs_whenReplacingCellText_thenDropCellAndTableLineSegmentsOnly()
      throws Exception {
    var doc =
        xml(
            """
<hs:sec xmlns:hs="http://www.hancom.co.kr/hwpml/2011/section" xmlns:hp="http://www.hancom.co.kr/hwpml/2011/paragraph">
  <hp:p><hp:run><hp:tbl><hp:p><hp:run><hp:t>{{course}}</hp:t></hp:run><hp:linesegarray/></hp:p></hp:tbl></hp:run><hp:linesegarray/></hp:p>
  <hp:p><hp:linesegarray/></hp:p>
</hs:sec>
"""
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    ExamSheetHwpx.replaceHeading(
        (org.w3c.dom.Element) doc.getElementsByTagNameNS("*", "t").item(0), "국어");
    assertThat(count(doc, "/*/*[1]//*[local-name()='linesegarray']")).isZero();
    assertThat(count(doc, "/*/*[2]/*[local-name()='linesegarray']")).isOne();
    assertThat(doc.getDocumentElement().getTextContent()).contains("국어");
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
