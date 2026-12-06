package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

class FactoryFilesTest {
  private static final String BASE = "https://feel2real.co.kr";
  private static final String ID = "af430cc2-029c-4086-953a-2c2c6b9f1734";

  @TempDir Path dir;

  @Test
  void givenKoreanFilenameAndEmptyLabel_whenPreparing_thenPreservesDisplayName() {
    // given
    String original = "  시험 문제지.PDF  ";

    // when
    var upload = FactoryFiles.prepare("job", "claim", original, "");

    // then
    assertThat(upload.filename()).isEqualTo("시험 문제지.PDF");
    assertThat(upload.label()).isEqualTo(upload.filename());
  }

  @ParameterizedTest
  @ValueSource(strings = { "../문제지.pdf", "folder\\문제지.pdf", "evil\u0007.pdf", ".pdf", "no-extension" })
  void givenUnsafeFilename_whenPreparing_thenRejectsIt(String original) {
    assertThatThrownBy(() -> FactoryFiles.prepare("job", "claim", original, null))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
  }

  @Test
  void givenUnsupportedFilename_whenPreparing_thenReturns415() {
    assertThatThrownBy(() -> FactoryFiles.prepare("job", "claim", "file.exe", null))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(415));
  }

  @Test
  void givenPdfHtmlAndZipHeaders_whenValidating_thenSupportsTheFourFileTypes() throws Exception {
    Path pdf = Files.writeString(dir.resolve("sheet.pdf"), "%PDF-1.7\n%%EOF\n");
    Path html = Files.writeString(dir.resolve("sheet.html"), "\uFEFF<!-- sheet -->\n<!doctype html><html></html>");
    Path zip = archive("sheet.zip", "application/octet-stream");
    Path hwpx = archive("sheet.hwpx", "application/hwp+zip");

    FactoryFiles.validateSignature(pdf, "sheet.pdf");
    FactoryFiles.validateSignature(html, "sheet.html");
    FactoryFiles.validateSignature(zip, "sheet.zip");
    FactoryFiles.validateSignature(hwpx, "sheet.hwpx");
  }

  @Test
  void givenMismatchedPayloads_whenValidating_thenRejectsEachSignature() throws Exception {
    Path text = Files.writeString(dir.resolve("plain.txt"), "Plain text");
    Path archive = archive("regular.zip", "application/octet-stream");
    for (String name : new String[] {"sheet.html", "sheet.pdf", "sheet.zip"}) {
      assertThatThrownBy(() -> FactoryFiles.validateSignature(text, name))
          .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(415));
    }
    assertThatThrownBy(() -> FactoryFiles.validateSignature(archive, "sheet.hwpx"))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(415));
  }

  @Test
  void givenLectureKind_whenPreparing_thenAllowsOnlyMp4() {
    // given + when
    var upload = FactoryFiles.prepare(CoordLectureService.KIND, "job", "claim", "관계대명사 인강.mp4", "인강");

    // then
    assertThat(upload.kind()).isEqualTo(CoordLectureService.KIND);
    assertThatThrownBy(() -> FactoryFiles.prepare(CoordLectureService.KIND, "job", "claim", "sheet.pdf", null))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(415));
  }

  @Test
  void givenPcTaskKind_whenPreparingMp4_thenRejectsIt() {
    // given + when + then (문제제작 작업에는 영상을 올리지 않는다)
    assertThatThrownBy(() -> FactoryFiles.prepare("job", "claim", "clip.mp4", null))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(415));
  }

  @Test
  void givenMp4Header_whenValidating_thenAcceptsFtypAndRejectsOthers() throws Exception {
    // given
    byte[] mp4 = {0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm', 0, 0, 2, 0};
    Path video = Files.write(dir.resolve("lecture.mp4"), mp4);
    Path text = Files.writeString(dir.resolve("fake.mp4"), "not a video file");

    // when + then
    FactoryFiles.validateSignature(video, "lecture.mp4");
    assertThatThrownBy(() -> FactoryFiles.validateSignature(text, "fake.mp4"))
        .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(415));
  }

  @Test
  void givenEquivalentFactoryRoutes_whenFindingDownloadId_thenValidatesTheSameResource() {
    assertThat(FactoryFiles.downloadFileId(BASE + "/factory/files/" + ID + "?source=mail")).contains(ID);
    assertThat(FactoryFiles.downloadFileId(BASE + "//factory;v=1/%2e/files/" + ID)).contains(ID);
    assertThat(FactoryFiles.downloadFileId(BASE + "/old/%2e%2e/factory%2ffiles%2f" + ID)).contains(ID);
    assertThat(FactoryFiles.downloadFileId(BASE + "/learn?next=/factory/files/" + ID)).isEmpty();
  }

  private Path archive(String name, String mime) throws Exception {
    Path target = dir.resolve(name);
    try (var zip = new ZipOutputStream(Files.newOutputStream(target))) {
      zip.putNextEntry(new ZipEntry("mimetype"));
      zip.write(mime.getBytes(StandardCharsets.US_ASCII));
      zip.closeEntry();
    }
    return target;
  }
}
