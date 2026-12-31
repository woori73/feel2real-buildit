package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SelfUpdateTest {
  private static final String HASH = "ab".repeat(32);

  private static String told(int code, String hash) {
    return "{\"versionCode\":" + code + ",\"versionName\":\"0.5.0\",\"sha256\":\"" + hash + "\"}";
  }

  @Test
  public void givenANewerVersion_whenRead_thenItIsOffered() {
    // given / when
    SelfUpdate.Latest latest = SelfUpdate.newer(told(80, HASH.toUpperCase()), 79);
    // then
    assertEquals(new SelfUpdate.Latest(80, "0.5.0", HASH), latest);
  }

  @Test
  public void givenTheSameOrOlderVersion_whenRead_thenNothingIsOffered() {
    // given / when / then
    assertNull(SelfUpdate.newer(told(79, HASH), 79));
    assertNull(SelfUpdate.newer(told(78, HASH), 79));
  }

  @Test
  public void givenSomethingElse_whenRead_thenNothingIsOffered() {
    // given / when / then
    assertNull(SelfUpdate.newer("<html>", 79));
    assertNull(SelfUpdate.newer(told(80, "abc"), 79));
  }

  @Test
  public void givenBytes_whenWrittenAsHex_thenLeadingZerosStay() {
    // given / when / then
    assertEquals("0a00ff", SelfUpdate.hex(new byte[] {10, 0, (byte) 255}));
  }

  @Test
  public void givenANewVersion_whenNoticeIsConsidered_thenEachVersionIsToldOnce() {
    // given
    SelfUpdate.Latest found = new SelfUpdate.Latest(82, "0.4.73", "0".repeat(64));
    // when / then
    org.junit.Assert.assertTrue(UpdateNotice.due(found, 0));
    org.junit.Assert.assertTrue(UpdateNotice.due(found, 81));
    org.junit.Assert.assertFalse(UpdateNotice.due(found, 82));
    org.junit.Assert.assertFalse(UpdateNotice.due(null, 0));
  }

  @Test
  public void givenEachApp_whenGuidingTheUpdate_thenOnlyTheHandsAppPausesTheCheck() {
    // given / when
    String hands = SelfUpdate.steps(true), basic = SelfUpdate.steps(false);
    // then
    assertTrue(hands.indexOf("일시중지") < hands.indexOf("「업데이트」"));
    assertTrue(hands.indexOf("「업데이트」") < hands.indexOf("검사 없이 설치"));
    assertFalse(basic.contains("일시중지") || basic.contains("검사 없이"));
  }
}
