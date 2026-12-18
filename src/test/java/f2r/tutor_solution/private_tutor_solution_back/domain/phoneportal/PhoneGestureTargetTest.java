package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 홈 화면 정리(길게 누르기·끌어 옮기기)의 누를 곳·머무는 시간·옛 휴대폰 거절 판단(원장 2026-12-18). */
class PhoneGestureTargetTest {
  static PhoneScreen.Node icon(int n, int left, int top) {
    return new PhoneScreen.Node(n, "TextView", "앱", "", "", left, top, left + 200, top + 200, true, false, false, false);
  }

  @Test
  void givenNumberOrSpot_whenTarget_thenNodeCenterOrScreenPoint() {
    // given
    var home = new PhoneScreen("One UI 홈", "com.sec.android.app.launcher", false, 1080, 2400, List.of(icon(1, 100, 400)));

    // when / then: 번호면 그 아이콘 가운데, 0이면 사진 위치, 없는 번호면 null
    assertThat(PhoneTaskLoop.target(home, 1, 0, 0)).containsExactly(200, 500);
    assertThat(PhoneTaskLoop.target(home, 0, 500, 500)).containsExactly(540, 1200);
    assertThat(PhoneTaskLoop.target(home, "0", 1000, 0)).containsExactly(1079, 0);
    assertThat(PhoneTaskLoop.target(home, 5, 500, 500)).isNull();
    assertThat(PhoneTaskLoop.target(home, 0, 1200, 500)).isNull();
  }

  @Test
  void givenUnknownScreenSize_whenTargetBySpot_thenNull() {
    // given
    var noSize = new PhoneScreen("홈", "com.sec.android.app.launcher", false, 0, 0, List.of(icon(1, 100, 400)));

    // when / then: 번호는 되고 사진 위치는 안 된다
    assertThat(PhoneTaskLoop.target(noSize, 0, 500, 500)).isNull();
    assertThat(PhoneTaskLoop.target(noSize, 1, 0, 0)).containsExactly(200, 500);
  }

  @Test
  void givenDropX_whenDropHoldMs_thenLongAtSideEdgesOnly() {
    // given / when / then
    assertThat(PhoneTaskLoop.dropHoldMs(0, 1080)).isEqualTo(PhoneTaskLoop.EDGE_HOLD_MS);
    assertThat(PhoneTaskLoop.dropHoldMs(1079, 1080)).isEqualTo(PhoneTaskLoop.EDGE_HOLD_MS);
    assertThat(PhoneTaskLoop.dropHoldMs(540, 1080)).isEqualTo(PhoneTaskLoop.DROP_HOLD_MS);
    assertThat(PhoneTaskLoop.dropHoldMs(540, 0)).isEqualTo(PhoneTaskLoop.DROP_HOLD_MS);
  }

  @Test
  void givenRefusals_whenUnknownCommand_thenOnlyUnknownMethodWords() {
    // given / when / then
    assertThat(PhoneTaskLoop.unknownCommand(new PhonePortalConnections.Refused("unknown_method drag"))).isTrue();
    assertThat(PhoneTaskLoop.unknownCommand(new PhonePortalConnections.Refused("Unknown method: long_press"))).isTrue();
    assertThat(PhoneTaskLoop.unknownCommand(new PhonePortalConnections.Refused("gesture_cancelled"))).isFalse();
    assertThat(PhoneTaskLoop.unknownCommand(new PhonePortalConnections.Refused(null))).isFalse();
  }

  @Test
  void givenPoints_whenBuildingCommands_thenLongPressAndDragCarryAllTimes() {
    // given / when
    var press = PortalProtocol.longPress(10, 20, 1000);
    var drag = PortalProtocol.drag(1, 2, 3, 4, 900, 700, 400);

    // then
    assertThat(press.method()).isEqualTo("long_press");
    assertThat(press.params()).containsEntry("x", 10).containsEntry("y", 20).containsEntry("durationMs", 1000);
    assertThat(drag.method()).isEqualTo("drag");
    assertThat(drag.params()).containsEntry("startX", 1).containsEntry("endY", 4).containsEntry("holdMs", 900)
        .containsEntry("moveMs", 700).containsEntry("endHoldMs", 400);
    assertThat(PortalProtocol.readOnly(drag)).isFalse();
  }
}
