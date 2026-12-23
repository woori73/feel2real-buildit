package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import kr.co.feel2real.codi.FloatingIsland.Line;
import kr.co.feel2real.codi.FloatingIsland.State;
import org.junit.Test;

public class FloatingIslandTest {
  @Test
  public void givenIdleCircle_whenTapped_thenIslandOpensAndMayListen() {
    // given
    State idle = State.IDLE;
    // when
    State next = FloatingIsland.tapCircle(idle);
    // then
    assertEquals(State.ISLAND_LISTENING, next);
    assertTrue(FloatingIsland.mayListen(next));
    assertTrue(FloatingIsland.islandShown(next));
    assertFalse(FloatingIsland.circleShown(next));
    assertTrue(FloatingIsland.islandTouchable(next));
  }

  @Test
  public void givenListeningIsland_whenHandStartsWorking_thenWorkingIslandIsPassThroughAndNeverListens() {
    // given
    State listening = State.ISLAND_LISTENING;
    // when
    State next = FloatingIsland.work(listening, true);
    // then
    assertEquals(State.ISLAND_WORKING, next);
    assertFalse(FloatingIsland.mayListen(next));
    assertFalse(FloatingIsland.islandTouchable(next));
    assertFalse(FloatingIsland.circleShown(next));
  }

  @Test
  public void givenWorkingIsland_whenCircleTappedOrFolded_thenStaysWorking() {
    // given
    State working = State.ISLAND_WORKING;
    // when
    State tapped = FloatingIsland.tapCircle(working);
    State folded = FloatingIsland.fold(working);
    // then
    assertEquals(State.ISLAND_WORKING, tapped);
    assertEquals(State.ISLAND_WORKING, folded);
  }

  @Test
  public void givenWorkingIsland_whenWorkEnds_thenBackToCircleWithoutListening() {
    // given
    State working = State.ISLAND_WORKING;
    // when
    State next = FloatingIsland.work(working, false);
    // then
    assertEquals(State.IDLE, next);
    assertTrue(FloatingIsland.circleShown(next));
    assertFalse(FloatingIsland.mayListen(next));
  }

  @Test
  public void givenNotWorking_whenWorkEndsReported_thenStateUnchanged() {
    // given
    State listening = State.ISLAND_LISTENING;
    // when
    State next = FloatingIsland.work(listening, false);
    // then
    assertEquals(State.ISLAND_LISTENING, next);
  }

  @Test
  public void givenListeningIsland_whenFolded_thenIdleCircle() {
    // given
    State listening = State.ISLAND_LISTENING;
    // when
    State next = FloatingIsland.fold(listening);
    // then
    assertEquals(State.IDLE, next);
    assertFalse(FloatingIsland.islandShown(next));
  }

  @Test
  public void givenPhoneAndWideScreen_whenIslandWidth_thenEightyPercentCappedAtMax() {
    // given
    int max = 1080;
    // when
    int phone = FloatingIsland.islandWidth(1000, max);
    int wide = FloatingIsland.islandWidth(2200, max);
    // then
    assertEquals(800, phone);
    assertEquals(1080, wide);
  }

  @Test
  public void givenCenteredIsland_whenStopChipX_thenInsideRightEnd() {
    // given
    int screen = 1000, island = 800, chip = 100, inset = 20;
    // when
    int x = FloatingIsland.stopChipX(screen, island, chip, inset);
    // then: 섬 오른쪽 끝은 900 → 900 - 100 - 20
    assertEquals(780, x);
  }

  @Test
  public void givenCircleDroppedLeftOrRightOfCenter_whenSnap_thenNearestEdge() {
    // given
    int size = 100, screen = 1000, margin = 10;
    // when
    int left = FloatingIsland.snapX(300, size, screen, margin);
    int right = FloatingIsland.snapX(600, size, screen, margin);
    // then
    assertEquals(10, left);
    assertEquals(890, right);
  }

  @Test
  public void givenCircleDraggedOffScreen_whenClampY_thenKeptInsideMargins() {
    // given
    int size = 100, screen = 2000, top = 50, bottom = 80;
    // when
    int above = FloatingIsland.clampY(-300, size, screen, top, bottom);
    int below = FloatingIsland.clampY(5000, size, screen, top, bottom);
    int inside = FloatingIsland.clampY(700, size, screen, top, bottom);
    // then
    assertEquals(50, above);
    assertEquals(1820, below);
    assertEquals(700, inside);
  }

  @Test
  public void givenCircleNearOrFarFromCloseTarget_whenChecked_thenOnlyNearCloses() {
    // given
    float tx = 500, ty = 1800, radius = 100;
    // when
    boolean near = FloatingIsland.inCloseTarget(560, 1760, tx, ty, radius);
    boolean far = FloatingIsland.inCloseTarget(500, 1500, tx, ty, radius);
    // then
    assertTrue(near);
    assertFalse(far);
  }

  @Test
  public void givenNothingHeard_whenListeningLine_thenAsksToSpeak() {
    // given
    String heard = "  \n ";
    // when
    String line = FloatingIsland.listeningLine(heard);
    // then
    assertEquals(FloatingIsland.SAY_NOW, line);
    assertEquals(FloatingIsland.SAY_NOW, FloatingIsland.listeningLine(null));
  }

  @Test
  public void givenMultiLineHeard_whenListeningLine_thenOneLine() {
    // given
    String heard = "유튜브\n  열어 줘 ";
    // when
    String line = FloatingIsland.listeningLine(heard);
    // then
    assertEquals("유튜브 열어 줘", line);
  }

  @Test
  public void givenLongOrEmptyStep_whenWorkingLine_thenShortStepAfterDot() {
    // given
    String longStep = "카카오톡을 열고 김 선생님 대화방을 찾아 메시지 칸을 누르는 중";
    // when
    String line = FloatingIsland.workingLine(longStep);
    String empty = FloatingIsland.workingLine(" ");
    // then
    assertTrue(line.startsWith(FloatingIsland.WORKING + " · 카카오톡을 열고"));
    assertFalse(line.contains("…"));
    assertEquals((FloatingIsland.WORKING + " · ").length() + FloatingIsland.STEP_CHARS, line.length());
    assertEquals(FloatingIsland.WORKING, empty);
  }

  @Test
  public void givenLineKinds_whenOverflow_thenHeardKeepsLatestWordsOthersKeepStart() {
    // given / when / then
    assertTrue(FloatingIsland.keepTail(Line.HEARD));
    assertFalse(FloatingIsland.keepTail(Line.ANSWER));
    assertFalse(FloatingIsland.keepTail(Line.WORKING));
  }

  @Test
  public void givenShortAndLongAnswers_whenAutoDetail_thenOnlyLongOneOpens() {
    // given
    String shortOne = "유튜브를 열었어요.";
    String longOne = "나: 오늘 일정 알려 줘\n\n코디: 오늘은 오후 세 시 김 선생님 반 수업, 다섯 시 상담 한 건, 저녁 일곱 시 학부모 전화가 있어요.";
    // when / then
    assertFalse(FloatingIsland.autoDetail(shortOne));
    assertFalse(FloatingIsland.autoDetail(null));
    assertTrue(FloatingIsland.autoDetail(longOne));
  }

  @Test
  public void givenNoWorkingNews_whenLongEnough_thenStale() {
    // given
    long last = 1_000;
    // when / then: 알림이 2초마다 오면 그대로, 20초 넘게 끊기면 접는다
    assertFalse(FloatingIsland.workingStale(last, last + 2_000));
    assertTrue(FloatingIsland.workingStale(last, last + FloatingIsland.WORKING_STALE_MS));
  }

  @Test
  public void givenHandsWorked_whenTimePasses_thenRingSteadyThenBreathesThenOff() {
    // given / when / then
    assertTrue(FloatingIsland.glow(0) == 255 && FloatingIsland.glow(FloatingIsland.GLOW_STEADY_MS - 1) == 255);
    assertTrue(FloatingIsland.glow(FloatingIsland.GLOW_STEADY_MS + 750) == FloatingIsland.GLOW_LOW);
    assertTrue(FloatingIsland.glow(FloatingIsland.GLOW_MS) == 0 && FloatingIsland.glow(-1) == 0);
  }
}
