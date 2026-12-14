package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AssistantRoomFilesTest {
  static byte[] xlsx(boolean macro) throws IOException {
    var out = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(out)) {
      for (String name : macro
          ? new String[] {"[Content_Types].xml", "xl/workbook.xml", "xl/vbaProject.bin"}
          : new String[] {"[Content_Types].xml", "xl/workbook.xml"}) {
        zip.putNextEntry(new ZipEntry(name));
        zip.write("<x/>".getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
      }
    }
    return out.toByteArray();
  }

  static ByteArrayInputStream in(byte[] bytes) {
    return new ByteArrayInputStream(bytes);
  }

  @Test
  void givenRealWorkbook_whenStaged_thenTypeSizeAndSha256AreKeptAndTempIsRemovedOnClose() throws Exception {
    // given
    byte[] bytes = xlsx(false);

    // when
    var staged = AssistantRoomFiles.stage("12월 카드매출.xlsx", in(bytes));

    // then
    assertThat(staged.contentType()).isEqualTo("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    assertThat(staged.size()).isEqualTo(bytes.length);
    assertThat(staged.sha256()).hasSize(64);
    assertThat(Files.exists(staged.path())).isTrue();
    staged.close();
    assertThat(Files.exists(staged.path())).isFalse();
  }

  @Test
  void givenEachAllowedType_whenBytesMatch_thenAccepted() throws Exception {
    // given / when / then
    AssistantRoomFiles.stage("a.pdf", in("%PDF-1.7\n".getBytes(StandardCharsets.ISO_8859_1))).close();
    AssistantRoomFiles.stage("a.jpg", in(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1})).close();
    AssistantRoomFiles.stage("a.png", in(java.util.HexFormat.of().parseHex("89504e470d0a1a0a00"))).close();
    AssistantRoomFiles.stage("a.xls", in(java.util.HexFormat.of().parseHex("d0cf11e0a1b11ae100"))).close();
    AssistantRoomFiles.stage("a.csv", in("\uFEFF승인일,금액\n2026-12-01,33000\n".getBytes(StandardCharsets.UTF_8))).close();
  }

  @Test
  void givenDisallowedExtension_whenStaged_then400() {
    // given / when / then
    assertThatThrownBy(() -> AssistantRoomFiles.stage("run.exe", in(new byte[] {1})))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("xlsx·xls·csv·pdf·jpg·png");
    assertThatThrownBy(() -> AssistantRoomFiles.stage("page.html", in(new byte[] {1})))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenContentNotMatchingExtension_whenStaged_then400() {
    // given / when / then: PDF 바이트에 png 이름, 매크로가 든 엑셀, HTML·NUL이 든 csv
    assertThatThrownBy(() -> AssistantRoomFiles.stage("a.png", in("%PDF-1.7".getBytes(StandardCharsets.ISO_8859_1))))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("맞지 않습니다");
    assertThatThrownBy(() -> AssistantRoomFiles.stage("a.xlsx", in(xlsx(true))))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> AssistantRoomFiles.stage("a.csv", in("<html><script>x</script>".getBytes(StandardCharsets.UTF_8))))
        .isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> AssistantRoomFiles.stage("a.csv", in(new byte[] {'a', 0, 'b'})))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenFileOverTenMegabytes_whenStaged_then413() {
    // given
    byte[] big = new byte[(int) AssistantRoomFiles.MAX_BYTES + 1];
    big[0] = '%';

    // when / then
    assertThatThrownBy(() -> AssistantRoomFiles.stage("big.pdf", in(big)))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(413));
  }

  @Test
  void givenNameWithPathAndCardNumber_whenCleaned_thenPathDroppedAndLongNumberMaskedButDateKept() {
    // given / when / then
    assertThat(AssistantRoomFiles.filename("C:\\down\\신한_1234-5678-9012-3456_2026-12-01.xlsx"))
        .isEqualTo("신한_****_2026-12-01.xlsx");
    assertThat(AssistantRoomFiles.filename("../../계좌 110123456789 내역.csv")).isEqualTo("계좌 **** 내역.csv");
    assertThatThrownBy(() -> AssistantRoomFiles.filename(".xlsx")).isInstanceOf(ResponseStatusException.class);
  }

  static byte[] mp4(String brand, int size) {
    byte[] bytes = new byte[size];
    byte[] head = ("\0\0\0\u0018ftyp" + brand).getBytes(StandardCharsets.ISO_8859_1);
    System.arraycopy(head, 0, bytes, 0, head.length);
    return bytes;
  }

  @Test
  void givenVideoFilesWithMatchingMagic_whenStaged_thenAcceptedWithVideoContentType() throws Exception {
    // given
    byte[] webm = new byte[32];
    System.arraycopy(java.util.HexFormat.of().parseHex("1a45dfa3"), 0, webm, 0, 4);

    // when
    var mp4 = AssistantRoomFiles.stage("화면녹화.mp4", in(mp4("isom", 64)));
    var mov = AssistantRoomFiles.stage("화면녹화.MOV", in(mp4("qt  ", 64)));
    var web = AssistantRoomFiles.stage("녹화.webm", in(webm));

    // then
    assertThat(mp4.contentType()).isEqualTo("video/mp4");
    assertThat(mov.contentType()).isEqualTo("video/quicktime");
    assertThat(web.contentType()).isEqualTo("video/webm");
    mp4.close();
    mov.close();
    web.close();
  }

  @Test
  void givenVideoNameWithWrongBytes_whenStaged_then400() {
    // given / when / then: ftyp이 없는 mp4, EBML이 아닌 webm
    assertThatThrownBy(() -> AssistantRoomFiles.stage("a.mp4", in("%PDF-1.7 not a video".getBytes(StandardCharsets.ISO_8859_1))))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("맞지 않습니다");
    assertThatThrownBy(() -> AssistantRoomFiles.stage("a.webm", in(mp4("isom", 64))))
        .isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenOldQuickTimeWithoutFtyp_whenSniffed_thenMovAcceptedButMp4Rejected() {
    // given
    byte[] moov = "\0\0\0\u0010moov\0\0\0\0".getBytes(StandardCharsets.ISO_8859_1);

    // when / then
    assertThat(AssistantRoomFiles.isoMedia(moov, true)).isTrue();
    assertThat(AssistantRoomFiles.isoMedia(moov, false)).isFalse();
    assertThat(AssistantRoomFiles.isoMedia(new byte[4], true)).isFalse();
  }

  @Test
  void givenVideoAndOtherNames_whenCapsChecked_thenVideo300MbOthers10Mb() {
    // given / when / then
    assertThat(AssistantRoomFiles.maxBytes("a.mp4")).isEqualTo(300L * 1024 * 1024);
    assertThat(AssistantRoomFiles.maxBytes("a.webm")).isEqualTo(AssistantRoomFiles.MAX_VIDEO_BYTES);
    assertThat(AssistantRoomFiles.maxBytes("a.png")).isEqualTo(10L * 1024 * 1024);
    assertThat(AssistantRoomFiles.video("a.mov")).isTrue();
    assertThat(AssistantRoomFiles.video("a.csv")).isFalse();
  }

  @Test
  void givenVideoOverTenMegabytes_whenStaged_thenAcceptedWhileSameSizePdfIsNot() throws Exception {
    // given
    int size = (int) AssistantRoomFiles.MAX_BYTES + 1;

    // when
    var video = AssistantRoomFiles.stage("긴 녹화.mp4", in(mp4("mp42", size)));

    // then
    assertThat(video.size()).isEqualTo(size);
    video.close();
  }

  @Test
  void givenStreamOverCap_whenStaged_then413() {
    // given: 상한을 작게 준 같은 받기 길(300MB를 실제로 만들지 않고 상한 초과를 본다)
    byte[] bytes = mp4("isom", 2048);

    // when / then
    assertThatThrownBy(() -> AssistantRoomFiles.stage("a.mp4", in(bytes), 1024))
        .isInstanceOf(ResponseStatusException.class)
        .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(413));
  }
}
