package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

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
}
