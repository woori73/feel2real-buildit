package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HandsGuideTest {

  @Test
  public void givenOldAndroid_whenRestricted_thenNeverLocked() {
    // given: 안드로이드 12(잠금 없음), 읽은 값도 잠김
    // when
    Boolean locked = HandsGuide.restricted(32, 2);
    // then
    assertEquals(Boolean.FALSE, locked);
  }

  @Test
  public void givenAndroid13_whenModeErroredOrIgnored_thenLocked() {
    // given / when / then
    assertEquals(Boolean.TRUE, HandsGuide.restricted(33, 2));
    assertEquals(Boolean.TRUE, HandsGuide.restricted(34, 1));
  }

  @Test
  public void givenAndroid13_whenAllowedOrDefault_thenNotLocked() {
    // given / when / then: 허용(0)·기본(3)은 잠기지 않음
    assertEquals(Boolean.FALSE, HandsGuide.restricted(33, 0));
    assertEquals(Boolean.FALSE, HandsGuide.restricted(35, 3));
  }

  @Test
  public void givenUnreadableMode_whenRestricted_thenUnknown() {
    // given: 이 휴대폰이 그 권한 이름을 모름
    // when
    Boolean locked = HandsGuide.restricted(33, null);
    // then
    assertNull(locked);
  }

  @Test
  public void givenSteps_whenLine_thenSaysWhereToTap() {
    // given / when
    String restricted = HandsGuide.line(HandsGuide.RESTRICTED);
    String access = HandsGuide.line(HandsGuide.ACCESSIBILITY);
    // then
    assertTrue(restricted.contains("⋮") && restricted.contains("제한된 설정 허용"));
    assertTrue(access.contains("「코디 손」") && access.contains("허용") && access.contains("맨 위 스위치") && access.contains("바로가기 아님"));
    assertTrue(restricted.startsWith("코디 손 켜기") && access.startsWith("코디 손 켜기"));
    assertTrue(restricted.length() <= 45 && access.length() <= 45);
    assertEquals("", HandsGuide.line("other"));
  }

  @Test
  public void givenRestrictedDone_whenNextScreenOpenedOrNot_thenRightLine() {
    // given / when
    String opened = HandsGuide.done(HandsGuide.RESTRICTED, true);
    String back = HandsGuide.done(HandsGuide.RESTRICTED, false);
    // then
    assertTrue(opened.contains("열었어요"));
    assertTrue(back.contains("「뒤로」"));
    assertTrue(HandsGuide.done(HandsGuide.ACCESSIBILITY, false).contains("돌아갈게요"));
  }

  @Test
  public void givenTicks_whenKeepGoing_thenStopsWhenDoneOrTooLong() {
    // given / when / then
    assertTrue(HandsGuide.keepGoing(0, false));
    assertFalse(HandsGuide.keepGoing(3, true));
    assertFalse(HandsGuide.keepGoing(HandsGuide.MAX_TICKS, false));
  }

  @Test
  public void givenMark_whenShouldReturn_thenOnlyWithinTenMinutes() {
    // given
    long marked = 1_000_000L;
    // when / then
    assertTrue(HandsGuide.shouldReturn(marked, marked + 60_000));
    assertFalse(HandsGuide.shouldReturn(marked, marked + HandsGuide.PENDING_MS + 1));
    assertFalse(HandsGuide.shouldReturn(0, marked));
    assertFalse(HandsGuide.shouldReturn(marked, marked - 1));
  }

  @Test
  public void givenStepNames_whenKnown_thenOnlyTwo() {
    // given / when / then
    assertTrue(HandsGuide.known("restricted"));
    assertTrue(HandsGuide.known("accessibility"));
    assertFalse(HandsGuide.known("install"));
    assertFalse(HandsGuide.known(null));
  }

  @Test
  public void givenAccessibilityStepButCodiLocked_whenStepFor_thenUnlockFirst() {
    // given: 접근성 목록에서 「코디」가 흐리게 잠겨 있음(원장 2026-12-16 폴드6)
    // when
    String locked = HandsGuide.stepFor(HandsGuide.ACCESSIBILITY, true);
    String open = HandsGuide.stepFor(HandsGuide.ACCESSIBILITY, false);
    String unknown = HandsGuide.stepFor(HandsGuide.ACCESSIBILITY, null);
    // then
    assertEquals(HandsGuide.RESTRICTED, locked);
    assertEquals(HandsGuide.ACCESSIBILITY, open);
    assertEquals(HandsGuide.ACCESSIBILITY, unknown);
  }

  @Test
  public void givenGuideTicks_whenDecidingToShowLine_thenOnlyEveryThirdTickSoAndroidDoesNotBlockIt() {
    // given: 3.5초마다 도는 길잡이(원장 2026-12-16: 매번 띄우면 알림 한도로 막혔다)
    // when / then: 0·3·6번째만 띄운다
    assertTrue(HandsGuide.showLine(0));
    assertFalse(HandsGuide.showLine(1));
    assertFalse(HandsGuide.showLine(2));
    assertTrue(HandsGuide.showLine(3));
  }
}
