package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import org.junit.Test;

public class SendApprovalTest {
  // 시험용 가명 방·문장(실명·실번호 없음). 실제 값은 서버 모델의 phone_action 이 넘긴다.
  private static final String ROOM = "코디 시연방", TEXT = "내일 수업은 휴강입니다. 보강 일정은 따로 안내드릴게요.";

  @Test
  public void givenApproval_whenSameRoomSameTextSameButton_thenSends() {
    PhoneGuard g = new PhoneGuard();
    g.start();
    g.await(SendApproval.target(ROOM, TEXT, "screen", 7));
    assertTrue(g.approve(SendApproval.target(ROOM, TEXT, "screen", 7)));
    // 한 번 쓴 승인은 다시 쓸 수 없다.
    assertFalse(g.approve(SendApproval.target(ROOM, TEXT, "screen", 7)));
  }

  @Test
  public void givenApproval_whenTextChanges_thenDoesNotSendAndNeedsNewApproval() {
    PhoneGuard g = new PhoneGuard();
    g.start();
    g.await(SendApproval.target(ROOM, TEXT, "screen", 7));
    assertFalse(g.approve(SendApproval.target(ROOM, TEXT + " 바뀜", "screen", 7)));
    // 거절된 뒤에는 이전 승인이 남지 않는다 → 원래 문장으로 돌아와도 새 승인이 필요하다.
    assertFalse(g.approve(SendApproval.target(ROOM, TEXT, "screen", 7)));
    g.await(SendApproval.target(ROOM, TEXT + " 바뀜", "screen", 7));
    assertTrue(g.approve(SendApproval.target(ROOM, TEXT + " 바뀜", "screen", 7)));
  }

  @Test
  public void givenApproval_whenRoomOrButtonChanges_thenDoesNotSend() {
    PhoneGuard g = new PhoneGuard();
    g.start();
    g.await(SendApproval.target(ROOM, TEXT, "screen", 7));
    assertFalse(g.approve(SendApproval.target("다른 방", TEXT, "screen", 7)));
    g.await(SendApproval.target(ROOM, TEXT, "screen", 7));
    assertFalse(g.approve(SendApproval.target(ROOM, TEXT, "screen", 8)));
  }

  @Test
  public void givenPaymentOrderApplyDelete_thenNotCoveredBySendException() {
    assertTrue(SendApproval.sendButton("보내기", ""));
    assertTrue(SendApproval.sendButton("", "com.kakao.talk:id/send"));
    for (String label :
        new String[] {"결제", "결제하고 보내기", "주문", "신청", "삭제", "송금", "Send payment", "보내기 삭제"})
      assertFalse(label, SendApproval.sendButton(label, ""));
    assertFalse(SendApproval.sendButton("", "com.shop:id/order_send"));
  }

  @Test
  public void cardShowsRoomAndWholeText_andResultSaysSentOrFailed() {
    String card = SendApproval.card(ROOM, TEXT);
    assertTrue(card.contains(ROOM));
    assertTrue(card.contains(TEXT));
    assertTrue(SendApproval.result(ROOM, true).startsWith("보냄"));
    assertTrue(SendApproval.result(ROOM, false).startsWith("실패"));
  }
}
