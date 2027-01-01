package kr.co.feel2real.codi;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

/** 「화면 이어받기」의 사진 크기·상태·사람 동작 구분. */
public class HandsTakeTest {
  @Test
  public void givenFoldScreen_whenScaled_thenWidthIs540AndShapeIsKept() {
    assertArrayEquals(new int[] {540, 1325}, HandsTake.scaled(968, 2376));
    assertArrayEquals(new int[] {400, 800}, HandsTake.scaled(400, 800));
  }

  @Test
  public void givenScreenAndLock_whenState_thenOffWinsThenLocked() {
    assertEquals("off", HandsTake.state(false, true));
    assertEquals("locked", HandsTake.state(true, true));
    assertEquals("on", HandsTake.state(true, false));
  }

  @Test
  public void givenScreenOff_whenFrame_thenNoPicture() throws Exception {
    assertFalse(HandsTake.frame("off", 968, 2376, null).has("image"));
    assertEquals("abc", HandsTake.frame("on", 968, 2376, "abc").getString("image"));
  }

  @Test
  public void givenPersonTap_whenAsked_thenItIsNotCodiAndNoticeSaysOtherDevice() throws Exception {
    // given
    JSONObject person = new JSONObject().put("x", 1).put("y", 2).put("human", true);
    // then
    assertTrue(HandsTake.human(person));
    assertFalse(HandsTake.human(new JSONObject().put("x", 1)));
    assertFalse(HandsWire.busy("take/frame"));
    assertTrue(HandsWire.busy("state"));
    assertTrue(HandsShare.reads("take/frame"));
    assertTrue(HandsShare.blocks(true, "take/frame"));
    assertTrue(HandsShare.blocks(true, "web/open"));
    assertEquals("다른 기기에서 이 화면을 보고 있어요", HandsShare.title(false, true));
    assertEquals("AI 비서가 화면을 보고 있어요", HandsShare.title(false, false));
  }
}
