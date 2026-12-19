package kr.co.feel2real.codi;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class HandsGestureTest {

  @Test
  public void givenNoOrOddDuration_whenLongPressMs_thenDefaultOrClamped() {
    // given / when / then
    assertEquals(1000, HandsGesture.longPressMs(0));
    assertEquals(1000, HandsGesture.longPressMs(-5));
    assertEquals(500, HandsGesture.longPressMs(100));
    assertEquals(1500, HandsGesture.longPressMs(1500));
    assertEquals(3000, HandsGesture.longPressMs(60_000));
  }

  @Test
  public void givenNegativeCoordinate_whenCoord_thenZero() {
    // given / when / then
    assertEquals(0, HandsGesture.coord(-3));
    assertEquals(540, HandsGesture.coord(540));
  }

  @Test
  public void givenDefaults_whenDrag_thenHoldMoveAndRestAtDropPoint() {
    // given: 아이콘(200,1800)을 폴더 자리(800,600)로, 시간은 서버가 비워 보냄
    // when
    List<HandsGesture.Segment> plan = HandsGesture.drag(200, 1800, 800, 600, 0, 0, -1);
    // then: 제자리 0.9초 → 0.7초 동안 옮김 → 놓을 자리 0.4초
    assertEquals(3, plan.size());
    assertSegment(plan.get(0), 200, 1800, 200, 1800, 900);
    assertSegment(plan.get(1), 200, 1800, 800, 600, 700);
    assertSegment(plan.get(2), 800, 600, 800, 600, 400);
  }

  @Test
  public void givenNoEndHoldAndOutOfRangeTimes_whenDrag_thenClampedAndNoRest() {
    // given / when
    List<HandsGesture.Segment> plan = HandsGesture.drag(-10, 50, 1079, -1, 100, 9000, 0);
    // then: 좌표는 0 아래로 가지 않고, 시간은 범위 안, 끝 머물기 없음
    assertEquals(2, plan.size());
    assertSegment(plan.get(0), 0, 50, 0, 50, 500);
    assertSegment(plan.get(1), 0, 50, 1079, 0, 3000);
  }

  @Test
  public void givenLongEdgeHold_whenDrag_thenRestCappedAtThreeSeconds() {
    // given / when: 옆 페이지로 넘기려고 가장자리에서 오래 머묾
    List<HandsGesture.Segment> plan = HandsGesture.drag(500, 1000, 1079, 1000, 900, 700, 5000);
    // then
    assertSegment(plan.get(2), 1079, 1000, 1079, 1000, 3000);
  }

  @Test
  public void givenDefaultDrag_whenTrace_thenOneLineKeepsHoldMoveRestTimes() {
    // given: 아이콘(200,1800) → (800,600), 기본 시간(0.9초·0.7초·0.4초)
    List<HandsGesture.Segment> plan = HandsGesture.drag(200, 1800, 800, 600, 0, 0, -1);
    // when
    HandsGesture.Trace trace = HandsGesture.trace(plan);
    // then: 한 줄로 약 2초, 시작점에서 출발해 놓을 자리에서 끝남
    assertTrue(Math.abs(trace.durationMs - 2000) <= 60);
    assertArrayEquals(new int[] {200, 1800}, trace.points.get(0));
    assertArrayEquals(new int[] {800, 600}, trace.points.get(trace.points.size() - 1));
  }

  @Test
  public void givenDrag_whenTrace_thenHoldStaysWithinTouchSlop() {
    // given
    List<HandsGesture.Segment> plan = HandsGesture.drag(200, 1800, 800, 600, 0, 0, -1);
    // when
    HandsGesture.Trace trace = HandsGesture.trace(plan);
    // then: 옮기기 전 점들은 시작점에서 8픽셀 안, 점 수도 적당함
    int i = 0;
    while (trace.points.get(i)[1] == 1800) {
      assertTrue(Math.abs(trace.points.get(i)[0] - 200) <= HandsGesture.WIGGLE_MAX_PX);
      i++;
    }
    assertTrue(i > 2);
    assertTrue(trace.points.size() <= 2 * HandsGesture.WIGGLE_MAX_POINTS + 3);
  }

  @Test
  public void givenTinyMove_whenTrace_thenStillHoldsLongEnough() {
    // given: 4픽셀만 옮김(거의 제자리)
    List<HandsGesture.Segment> plan = HandsGesture.drag(500, 500, 504, 500, 900, 700, 0);
    // when
    HandsGesture.Trace trace = HandsGesture.trace(plan);
    // then: 최소 빠르기로 그려 0.9초 이상 머묾
    assertTrue(trace.durationMs >= 900);
  }

  @Test
  public void givenKeyboardKeyLabels_whenCheckingEnterKey_thenOnlyEnterKeysMatch() {
    // given / when / then: 삼성·지보드 엔터 키 이름은 맞고, 보내기·스페이스는 아님
    assertTrue(HandsGesture.enterKey("Enter"));
    assertTrue(HandsGesture.enterKey("엔터"));
    assertTrue(HandsGesture.enterKey(" 줄 바꿈 "));
    assertFalse(HandsGesture.enterKey("보내기"));
    assertFalse(HandsGesture.enterKey("Space"));
    assertFalse(HandsGesture.enterKey(null));
  }

  @Test
  public void givenKeyboardSizedOrCenterBox_whenEnterKeyBox_thenRejected() {
    // given: 키보드 0,1600~1080,2400
    int[] keyboard = {0, 1600, 1080, 2400};
    // when / then: 오른쪽 아래 작은 키는 맞음, 키보드 전체·가운데(숫자 5 자리) 칸은 아님
    assertTrue(HandsGesture.enterKeyBox(new int[] {950, 2150, 1075, 2290}, keyboard));
    assertFalse(HandsGesture.enterKeyBox(new int[] {0, 1600, 1080, 2400}, keyboard));
    assertFalse(HandsGesture.enterKeyBox(new int[] {480, 1620, 600, 1740}, keyboard));
  }

  @Test
  public void givenFiveInsertedInsteadOfEnter_whenAddedText_thenFiveReported() {
    // given / when / then
    assertEquals("5", HandsGesture.addedText("마감 다음 날", "마감 다음5 날"));
    assertEquals("", HandsGesture.addedText("주소 https://a.kr", "주소 https://a.kr\n"));
    assertEquals("", HandsGesture.addedText("같음", "같음"));
  }

  @Test
  public void givenFiveAddedAroundNewline_whenStrayRange_thenOnlyFiveSelected() {
    // given: 엔터와 함께 「55」가 들어감(블로그 2-③ 2026-12-19)
    String before = "주소 https://a.kr";
    // when / then: 줄 바꿈은 남기고 5만 고른다
    assertArrayEquals(new int[] {16, 18}, HandsGesture.strayRange(before, before + "\n55"));
    assertArrayEquals(new int[] {3, 4}, HandsGesture.strayRange("마감 날", "마감 5날"));
    // 줄 바꿈만 들어감·글자 사이에 줄 바꿈 섞임·변화 없음은 고르지 않는다
    assertNull(HandsGesture.strayRange(before, before + "\n"));
    assertNull(HandsGesture.strayRange(before, before + "5\n5"));
    assertNull(HandsGesture.strayRange(before, before));
    // 원래 글자가 바뀐 경우(abc → aXYZc)는 순수 삽입이 아니라 고르지 않는다
    assertNull(HandsGesture.strayRange("abc", "aXYZc"));
  }

  private static void assertSegment(HandsGesture.Segment s, int fx, int fy, int tx, int ty, long ms) {
    assertEquals(fx, s.fromX);
    assertEquals(fy, s.fromY);
    assertEquals(tx, s.toX);
    assertEquals(ty, s.toY);
    assertEquals(ms, s.durationMs);
  }
}
