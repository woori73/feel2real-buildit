package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;

class CodiHwpxTest {

  static Map<String, String> unzip(byte[] bytes, Map<String, Integer> methods) throws Exception {
    var out = new LinkedHashMap<String, String>();
    try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
        out.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
        methods.put(e.getName(), e.getMethod());
      }
    }
    return out;
  }

  @Test
  void givenTitleAndBody_whenBuild_thenMimetypeFirstStoredAndParagraphsWritten() throws Exception {
    // given
    String body = "# 핵심\n오답 노트는 이유를 쓴다\n- 3분 정리";
    // when
    byte[] file = CodiHwpx.build("영상 요약", body);
    // then
    var methods = new LinkedHashMap<String, Integer>();
    var parts = unzip(file, methods);
    assertThat(parts.keySet().iterator().next()).isEqualTo("mimetype");
    assertThat(methods.get("mimetype")).isEqualTo(ZipEntry.STORED);
    assertThat(parts.get("mimetype")).isEqualTo("application/hwp+zip");
    String section = parts.get("Contents/section0.xml");
    assertThat(section).contains("<hp:secPr", "colCount=\"1\"", ">영상 요약<", ">핵심<", ">오답 노트는 이유를 쓴다<", ">- 3분 정리<")
        .doesNotContain("<hp:tbl", "<hp:header", "변형문제").endsWith("</hs:sec>");
    assertThat(section).contains("charPrIDRef=\"7\"><hp:t>핵심");
  }

  @Test
  void givenTemplateImage_whenBuild_thenImageAndItsManifestEntryRemoved() throws Exception {
    // given / when
    var parts = unzip(CodiHwpx.build("제목", "본문"), new LinkedHashMap<>());
    // then
    assertThat(parts.keySet()).noneMatch(n -> n.startsWith("BinData/")).doesNotContain("Preview/PrvImage.png");
    assertThat(parts.get("Contents/content.hpf")).doesNotContain("image1").contains("section0");
    assertThat(parts.get("Preview/PrvText.txt")).isEqualTo("제목\n본문");
  }

  @Test
  void givenMarkupAndControlCharacters_whenEscape_thenXmlSafe() {
    // given
    String text = "A<B & \"C\">\u0001\tD";
    // when
    String safe = CodiHwpx.escape(text);
    // then
    assertThat(safe).isEqualTo("A&lt;B &amp; &quot;C&quot;&gt; D");
  }

  @Test
  void givenWindowsLineEndsAndTrailingBlanks_whenLines_thenOneLinePerParagraph() {
    // given / when
    var lines = CodiHwpx.lines("첫 줄\r\n\r\n셋째 줄\n\n  \n");
    // then
    assertThat(lines).containsExactly("첫 줄", "", "셋째 줄");
  }
}
