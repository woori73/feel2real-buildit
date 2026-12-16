package kr.co.feel2real.codi;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

public class GameWatchTest {

  @Test
  public void keepsAtMostServerLimitSpreadOverWholeGame() {
    // given
    GameWatch watch = new GameWatch();
    // when: 100장을 차례로 받는다
    for (int i = 0; i < 100; i++) watch.add(new byte[] {(byte) i});
    // then: 서버 한도 이하로, 처음 장면과 뒷부분 장면이 함께 남는다
    List<byte[]> frames = watch.frames();
    assertTrue(frames.size() <= GameWatch.MAX_FRAMES);
    assertEquals(0, frames.get(0)[0]);
    assertTrue(frames.get(frames.size() - 1)[0] >= 80);
  }

  @Test
  public void ignoresEmptyFrames() {
    // given
    GameWatch watch = new GameWatch();
    // when
    watch.add(null);
    watch.add(new byte[0]);
    // then
    assertEquals(0, watch.frames().size());
  }

  @Test
  public void askAndReviewTellCodiNotToTouchTheScreen() {
    // given / when
    String ask = GameWatch.ask(" 적 어디 있어? ");
    String review = GameWatch.review(12, 0);
    // then
    assertTrue(ask.startsWith("적 어디 있어?"));
    assertTrue(ask.contains("누르지 마세요"));
    assertTrue(review.contains("12장"));
    assertTrue(review.contains("약 1분"));
    assertTrue(review.contains("고칠 점 세 가지"));
  }

  @Test
  public void scalesLongEdgeDownOnly() {
    // given / when / then
    assertArrayEquals(new int[] {1280, 576}, GameWatch.scaled(2560, 1152, 1280));
    assertArrayEquals(new int[] {720, 1600}, GameWatch.scaled(720, 1600, 1600));
  }

  @Test
  public void multipartHasRequestJsonAndPhotos() {
    // given
    String json = "{\"message\":\"hi\"}";
    // when
    String body = new String(GameWatch.multipart("B", json, List.of(new byte[] {1}, new byte[] {2})), StandardCharsets.ISO_8859_1);
    // then
    assertTrue(body.startsWith("--B\r\nContent-Disposition: form-data; name=\"request\""));
    assertTrue(body.contains("Content-Type: application/json"));
    assertEquals(2, body.split("name=\"photos\"", -1).length - 1);
    assertTrue(body.endsWith("--B--\r\n"));
  }
}
