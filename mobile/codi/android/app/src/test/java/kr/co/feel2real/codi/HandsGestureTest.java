package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;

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

  private static void assertSegment(HandsGesture.Segment s, int fx, int fy, int tx, int ty, long ms) {
    assertEquals(fx, s.fromX);
    assertEquals(fy, s.fromY);
    assertEquals(tx, s.toX);
    assertEquals(ty, s.toY);
    assertEquals(ms, s.durationMs);
  }
}
