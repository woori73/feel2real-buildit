package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import org.junit.Test;

public class RobotCommandTest {
  @Test
  public void givenExplicitInstruction_whenOwnerSpeaks_thenOnlyRequestedControlMatches() {
    assertEquals(RobotCommand.START, RobotCommand.parse("코디야, 교실 청소 시작해 줘"));
    assertEquals(RobotCommand.STOP, RobotCommand.parse("교실 청소 정지해 줘"));
    assertEquals(RobotCommand.DOCK, RobotCommand.parse("충전대로 복귀해 주세요."));
    assertFalse(RobotCommand.STOP.controls.contains("청소 시작"));
    assertFalse(RobotCommand.START.controls.contains("먼지통 비우기"));
    assertTrue(RobotCommand.deviceLabel("교실 로봇청소기"));
    assertFalse(RobotCommand.deviceLabel("다른 교실 로봇청소기"));
  }

  @Test
  public void givenSuggestionQuestionNegationOrFutureTask_whenClassifying_thenNoMovement() {
    for (String s :
        new String[] {
          "교실이 더러워",
          "청소 시작하는 법 알려줘",
          "청소 시작해 줘?",
          "교실 청소 시작하지 마",
          "내일 교실 청소 시작해 줘",
          "청소 시작해 줘 그리고 먼지통 비워 줘",
          "화면에 청소 시작해 줘라고 써 있어"
        }) assertNull(s, RobotCommand.parse(s));
  }

  @Test
  public void givenStartButton_whenWaitingForFeedback_thenOnlyReportedStatusConfirms() {
    assertFalse(RobotCommand.START.statuses.contains("청소 시작"));
    assertFalse(RobotCommand.START.statuses.contains("충전 중"));
    assertTrue(RobotCommand.START.statuses.contains("청소 중"));
  }
}
