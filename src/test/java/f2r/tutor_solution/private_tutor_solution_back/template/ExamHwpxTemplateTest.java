package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

class ExamHwpxTemplateTest {
  private static final Path TEMPLATE = Path.of("src/main/resources/exam-hwpx/base.hwpx");

  @Test
  void givenExamTemplate_whenOpenedAsZip_thenMimetypeIsFirstAndStored() throws Exception {
    // given
    try (var zip = new ZipFile(TEMPLATE.toFile())) {
      // when
      ZipEntry first = zip.entries().nextElement();
      // then
      assertThat(first.getName()).isEqualTo("mimetype");
      assertThat(first.getMethod()).isEqualTo(ZipEntry.STORED);
    }
  }

  @Test
  void givenExamTemplate_whenReadingSection_thenBodyIsTwoColumnsWithBlankStudentLine() throws Exception {
    // given
    try (var zip = new ZipFile(TEMPLATE.toFile())) {
      // when
      String section = new String(zip.getInputStream(zip.getEntry("Contents/section0.xml")).readAllBytes(),
          StandardCharsets.UTF_8);
      // then
      assertThat(section).contains("colCount=\"2\"", "sameGap=\"2268\"", "numType=\"PAGE\"");
      assertThat(section).contains("반 (    )번  이름 (               )");
      assertThat(section).doesNotContain("columnBreak=\"1\"");
    }
  }
}
