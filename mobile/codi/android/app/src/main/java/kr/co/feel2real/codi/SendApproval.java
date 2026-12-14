package kr.co.feel2real.codi;

import java.util.regex.Pattern;

/**
 * 원장 결정 12-09: 카톡 보내기는 원장 승인 1회 후 코디가 누른다(최종 동작 원칙의 예외).
 *
 * <p>승인은 「그 방 · 그 문장 · 그 화면의 그 버튼」 한 번에만 묶인다. 방이나 문장이 달라지면 같은 승인을 쓸 수 없고 다시 승인을 받는다.
 * 이 예외는 채팅 보내기 버튼에만 적용된다. 결제·주문·신청·삭제 같은 버튼은 이름이 같이 붙어 있어도 포함하지 않는다.
 */
final class SendApproval {
  private static final Pattern SEND_LABEL = Pattern.compile("(보내기|전송|Send)");
  private static final Pattern SEND_ID = Pattern.compile(".*/(send|btn_send|send_button|button_send)");
  private static final Pattern EXCLUDED =
      Pattern.compile(
          "결제|구매|주문|신청|삭제|송금|이체|예약|탈퇴|pay|purchase|order|checkout|delete|transfer",
          Pattern.CASE_INSENSITIVE);

  private SendApproval() {}

  /** 채팅 보내기 버튼인가. 결제·주문·신청·삭제 성격의 이름이 하나라도 있으면 예외에서 뺀다. */
  static boolean sendButton(String label, String id) {
    if (EXCLUDED.matcher(label + " " + id).find()) return false;
    return SEND_LABEL.matcher(label).matches() || SEND_ID.matcher(id).matches();
  }

  static boolean excluded(String text) {
    return EXCLUDED.matcher(text).find();
  }

  /** 승인 대상: 방 + 문장 전체 + 화면 지문 + 버튼 위치. 하나라도 바뀌면 다른 대상이다. */
  static String target(String room, String draft, String screen, int button) {
    return room + "\u0000" + draft + "\u0000" + screen + "/" + button;
  }

  /** 승인 카드: 보낼 방과 문장 전체를 그대로 보여 준다(줄이지 않는다). */
  static String card(String room, String draft) {
    return "「" + room + "」에 아래 문장을 보낼까요?\n\n" + draft;
  }

  /** 보낸 뒤 기록·알림 문구. 입력칸이 비워졌을 때만 「보냄」으로 본다. */
  static String result(String room, boolean sent) {
    return sent
        ? "보냄: 「" + room + "」에 승인한 문장을 한 번 보냈습니다."
        : "실패: 「" + room + "」에 보냈는지 확인하지 못했습니다. 카톡에서 직접 확인해 주세요.";
  }
}
