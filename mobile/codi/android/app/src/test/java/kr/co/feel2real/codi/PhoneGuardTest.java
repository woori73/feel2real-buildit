package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import org.junit.Test;

public class PhoneGuardTest {
  @Test
  public void givenApproval_whenPageButtonOrSessionChanges_thenCannotReuseIt() {
    PhoneGuard g = new PhoneGuard();
    g.start();
    assertFalse(g.approve("screen/2"));
    g.await("screen/2");
    assertFalse(g.approve("other/2"));
    g.await("screen/2");
    assertFalse(g.approve("screen/3"));
    g.await("screen/2");
    assertTrue(g.approve("screen/2"));
    assertFalse(g.approve("screen/2"));
    g.await("screen/2");
    g.stop();
    assertFalse(g.approve("screen/2"));
    assertFalse(g.next());
  }

  @Test
  public void givenMapSearch_whenOnlyTwoNamesAreObserved_thenThreeCannotBeReported() {
    var observed = new java.util.HashSet<>(java.util.Arrays.asList("예시가게 하나", "예시가게 둘"));
    String three = "예시가게 하나\n예시가게 둘\n예시가게 셋";
    assertFalse(PhoneGuard.observedPlaces(three, observed, "근처 카페"));
    assertFalse(PhoneGuard.observedPlaces("예시가게 하나\n예시가게 둘\n예시가게 둘", observed, "근처 카페"));
    observed.add("예시가게 셋");
    assertTrue(PhoneGuard.observedPlaces(three, observed, "근처 카페"));
  }

  @Test
  public void givenActiveRun_whenFortyStepsComplete_thenStops() {
    PhoneGuard g = new PhoneGuard();
    g.start();
    for (int i = 0; i < 40; i++) assertTrue(g.next());
    assertFalse(g.next());
  }

  @Test
  public void givenAuthOrFinalControl_whenReading_thenHandOffOrRequireLocalApproval() {
    for (String s :
        new String[] {
          "비밀번호",
          "문자 인증번호",
          "OTP",
          "otp_input",
          "PIN",
          "verification_code",
          "captcha",
          "지문 인증",
          "password",
          "주민등록번호"
        }) assertTrue(s, PhoneGuard.sensitive(s));
    for (String s : new String[] {"전송", "보내기", "결제", "이체", "신청", "삭제", "send"})
      assertTrue(s, PhoneGuard.finalAction(s));
    assertFalse(PhoneGuard.sensitive("카페 검색"));
    assertFalse(PhoneGuard.finalAction("검색"));
    assertEquals("연락처 가림", PhoneGuard.redact("연락처 010-0000-1234"));
  }
}
