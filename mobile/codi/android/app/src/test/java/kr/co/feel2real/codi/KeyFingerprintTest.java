package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

public class KeyFingerprintTest {
  @Test
  public void givenSameKey_whenFingerprinted_thenStableShortCode() {
    // "abc" 의 SHA-256 은 ba7816bf... 로 시작한다(공개 시험 벡터).
    assertEquals("BA78-16BF", KeyFingerprint.of("abc".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
  }

  @Test
  public void givenDifferentKey_thenDifferentCode() {
    assertNotEquals(KeyFingerprint.of("abc".getBytes(java.nio.charset.StandardCharsets.US_ASCII)), KeyFingerprint.of("abd".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
  }
}
