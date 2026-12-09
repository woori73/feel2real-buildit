package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

public class SendPolicyTest {
  @Test
  public void givenDefaultBuild_whenAtSendButton_thenOwnerTaps() {
    assertEquals(SendPolicy.OWNER_TAPS, SendPolicy.of(BuildConfig.CODI_TAPS_SEND));
    assertEquals(SendPolicy.OWNER_TAPS, SendPolicy.of(false));
  }

  @Test
  public void givenExplicitBuildSwitch_whenAtSendButton_thenCodiTapsAfterApproval() {
    assertEquals(SendPolicy.CODI_TAPS_AFTER_APPROVAL, SendPolicy.of(true));
  }

  @Test
  public void ownerMessageDoesNotClaimItWasSent() {
    assertFalse(SendPolicy.OWNER_MESSAGE.contains("보냈"));
    assertFalse(SendPolicy.OWNER_MESSAGE.contains("전송했"));
  }
}
