package kr.co.feel2real.codi;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HandsShareTest {
  @Test
  public void givenPaused_whenAnyScreenOrActionCommand_thenBlocked() {
    // given 사용자가 멈춤 / when 읽기·조작 / then 모두 막음
    for (String method : new String[] {"state", "screenshot", "packages", "tap", "keyboard/input", "button/send_approved"})
      assertTrue(method, HandsShare.blocks(true, method));
  }

  @Test
  public void givenPaused_whenConnectionCheck_thenStillAnswers() {
    // given 멈춤 / when 연결 확인 / then 접근성이 꺼졌다고 잘못 알리지 않게 답함
    assertFalse(HandsShare.blocks(true, "codi/a11y"));
  }

  @Test
  public void givenSharing_whenCommands_thenNothingBlocked() {
    // given 공유 중(기본) / when 읽기·조작 / then 원래 기능 그대로
    assertFalse(HandsShare.blocks(false, "state"));
    assertFalse(HandsShare.blocks(false, "tap"));
  }

  @Test
  public void givenCommands_whenAskingIfScreenLeaves_thenOnlyStateAndPicture() {
    // given 명령 / when 화면을 내보내나 / then 화면 글·사진만
    assertTrue(HandsShare.reads("state"));
    assertTrue(HandsShare.reads("screenshot"));
    assertFalse(HandsShare.reads("tap"));
  }

  @Test
  public void givenRepeatedReads_whenRefreshingNotice_thenOnlyAfterInterval() {
    // given 방금 올린 알림 / when 연달아 읽음 / then 간격이 지나야 다시 올리고, 사라지기 전에 새로 고침
    assertTrue(HandsShare.due(5, 0));
    assertFalse(HandsShare.due(10_000, 9_000));
    assertTrue(HandsShare.due(9_000 + HandsShare.REFRESH_MS, 9_000));
    assertTrue(HandsShare.REFRESH_MS < HandsShare.IDLE_MS);
  }
}
