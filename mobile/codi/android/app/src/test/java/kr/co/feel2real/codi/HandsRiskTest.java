package kr.co.feel2real.codi;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HandsRiskTest {
  @Test
  public void givenKnownKind_whenText_thenPlainWarningAndUnknownIsIgnored() {
    // given 서버가 보내는 종류 / when 글 고르기 / then 모두 글이 있고, 모르는 종류는 띄우지 않음
    for (String kind : new String[] {"IMPERSONATION", "INSTALL", "SECRET_CODE", "HIDDEN_ORDER"}) assertNotNull(kind, HandsRisk.text(kind));
    assertTrue(HandsRisk.text("INSTALL,SECRET_CODE").contains("\n"));
    assertNull(HandsRisk.text("아무 글이나"));
    assertNull(HandsRisk.text(null));
  }

  @Test
  public void givenUserPressedConfirm_whenAsked_thenOnlyThatWarningForTenMinutes() {
    // given
    assertFalse(HandsRisk.allowed("a", 100));
    // when
    HandsRisk.allow(null, "a", 100);
    // then
    assertTrue(HandsRisk.allowed("a", 200));
    assertFalse(HandsRisk.allowed("b", 200));
    assertFalse(HandsRisk.allowed("a", 100 + HandsRisk.ALLOWED_MS));
  }
}
