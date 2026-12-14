package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.PreHighAppExams;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** 학생 코디 문항 그림: 서버 저장소에서만 읽고, 최대 2장, 큰 그림은 줄인다. */
class StudentCodiItemImagesTest {

  static byte[] png(int w, int h) {
    try {
      var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
      for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) image.setRGB(x, y, (x * 7919 + y * 104729) & 0xffffff);
      var out = new ByteArrayOutputStream();
      ImageIO.write(image, "png", out);
      return out.toByteArray();
    } catch (java.io.IOException e) {
      throw new IllegalStateException(e);
    }
  }

  static ReviewItem item(String prompt, String body, List<String> choices) {
    return new ReviewItem(1L, "READING", "READ_PASSAGE", prompt, body, null, choices, "②", "④", false, true, "", 3, null, 1);
  }

  static ReviewView review(Map<String, String> images) {
    return new ReviewView(72L, "예비고1", "NAESIN", "2026-12-12T10:00:00", false, null, null, List.of(), List.of(), null, 0, 1,
        null, images);
  }

  @Test
  void givenMarksInPromptBodyAndChoices_whenPathsRead_thenOrderedUniqueAndOnlySiteImageFolders() {
    // given
    var item = item("[[img:/naesin/a/q.webp]] 문제", "[[img:/naesin/a/p.webp]]\n[[img:/naesin/a/q.webp]]",
        List.of("[[img:/testprep/img/x.png]]", "[[img:/testprep/img/y.svg]]", "[[img:https://evil.test/a.webp]]",
            "[[img:/naesin/../secret.webp]]", "[[img:/etc/passwd.webp]]"));

    // when
    var paths = StudentCodiItemImages.paths(item);

    // then
    assertThat(paths).containsExactly("/naesin/a/q.webp", "/naesin/a/p.webp", "/testprep/img/x.png");
  }

  @Test
  void givenThreeReadableImages_whenLoaded_thenAtMostTwoFromEmbeddedPreHighStoreAndFiles() {
    // given: ① 해설에 실린 그림 ② 재원생 앱 예비고1 그림 ③ 사이트 고정 그림
    byte[] small = png(20, 10);
    var preHigh = mock(PreHighAppExams.class);
    when(preHigh.image("p1/r01/2-passage.webp")).thenReturn(small);
    var asked = new ArrayList<String>();
    var images = new StudentCodiItemImages(preHigh, path -> { asked.add(path); return small; });
    var item = item("[[img:/testprep/img/prehigh/p1/r01/2-passage.webp]]", "[[img:/naesin/prehigh/q3.webp]]",
        List.of("[[img:/naesin/set/r01/c.webp]]"));

    // when
    var loaded = images.load(review(Map.of("/naesin/prehigh/q3.webp", Base64.getEncoder().encodeToString(small))), item);

    // then
    assertThat(loaded).hasSize(StudentCodiItemImages.MAX_IMAGES);
    assertThat(loaded.get(0).label()).isEqualTo("3번 문항 그림 1/2");
    assertThat(loaded.get(0).mimeType()).isEqualTo("image/webp");
    assertThat(loaded.get(0).bytes()).isEqualTo(small);
    assertThat(asked).isEmpty();
  }

  @Test
  void givenUnreadableOrMissingImage_whenLoaded_thenSkippedNotFailed() {
    // given
    var images = new StudentCodiItemImages(null, path -> path.endsWith("good.png") ? png(8, 8) : new byte[] {1, 2, 3});
    var item = item("", "[[img:/naesin/a/bad.webp]]\n[[img:/testprep/img/prehigh/p1/r01/1-question.webp]]\n[[img:/naesin/a/good.png]]",
        List.of());

    // when
    var loaded = images.load(review(null), item);

    // then
    assertThat(loaded).singleElement().satisfies(i -> {
      assertThat(i.mimeType()).isEqualTo("image/png");
      assertThat(i.label()).isEqualTo("3번 문항 그림 1/1");
    });
  }

  @Test
  void givenLargeImage_whenShapedForModel_thenLongestEdgeIsCappedAndReencodedAsJpeg() throws Exception {
    // given
    byte[] big = png(3200, 400);

    // when
    var shaped = StudentCodiItemImages.forModel(big, "image/png");

    // then
    assertThat(shaped.mime()).isEqualTo("image/jpeg");
    var decoded = ImageIO.read(new ByteArrayInputStream(shaped.bytes()));
    assertThat(decoded.getWidth()).isEqualTo(StudentCodiItemImages.MAX_EDGE);
    assertThat(decoded.getHeight()).isEqualTo(200);
  }

  @Test
  void givenSmallImage_whenShapedForModel_thenOriginalBytesKept() {
    // given
    byte[] small = png(30, 30);

    // when
    var shaped = StudentCodiItemImages.forModel(small, "image/png");

    // then
    assertThat(shaped.mime()).isEqualTo("image/png");
    assertThat(shaped.bytes()).isEqualTo(small);
  }

  @Test
  void givenTextWithMarks_whenMarksRemoved_thenSitePathsBecomePlaceholders() {
    // given & when & then
    assertThat(StudentCodiItemImages.withoutMarks("독해\n[[img:/naesin/a/q.webp]]")).isEqualTo("독해\n[그림]");
    assertThat(StudentCodiItemImages.withoutMarks(null)).isNull();
    assertThat(StudentCodiItemImages.mime("/naesin/a/q.JPG")).isEqualTo("image/jpeg");
  }

  @Test
  void givenRealSiteImagePath_whenReadFromClasspath_thenBytesComeFromStorageNotHttp() {
    // given: 저장소에 있는 고정 그림과 없는 그림
    // when
    byte[] present = StudentCodiItemImages.classpath("/testprep/img/toeic_full01_p1_01.webp");
    byte[] missing = StudentCodiItemImages.classpath("/naesin/none/zz.webp");

    // then
    assertThat(present).isNotEmpty();
    assertThat(missing).isNull();
  }
}
