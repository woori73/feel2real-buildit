package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class ChiefOfStaffTest {
  @Test
  public void givenOwnerRequest_whenMatched_thenDemoScenarioStarts() {
    assertTrue(ChiefOfStaff.matches("다른 비서에게 이번 주 설명회 일정 찾아 달라고 해 줘"));
    assertTrue(ChiefOfStaff.matches("설명회 일정 다른 비서한테 물어봐 줘"));
    assertFalse(ChiefOfStaff.matches("카톡 코디 시연방에 내일 휴강이라고 보내 줘"));
  }

  @Test
  public void givenFixedInstruction_thenItIsPublicSearchOnly() {
    assertTrue(ChiefOfStaff.safe(ChiefOfStaff.INSTRUCTION));
  }

  @Test
  public void givenPrivateAcademyData_whenInInstruction_thenNotSent() {
    for (String s :
        new String[] {
          "이번 주 학생 출결 정리해 줘",
          "학부모 연락처 찾아 줘",
          "장부 매출 합계 알려 줘",
          "등원 안 한 아이 알려 줘",
          "성적 비교해 줘",
          "010-0000-1234 로 연락해 줘",
          "someone@example.com 메일 찾아 줘"
        }) assertFalse(s, ChiefOfStaff.safe(s));
  }

  @Test
  public void givenScreenTexts_whenReadingAnswer_thenOnlyTextAfterOurInstructionAndRedacted() {
    var texts =
        List.of(
            "지난 대화: 다른 이야기",
            ChiefOfStaff.INSTRUCTION,
            "검색 중",
            "1. 12/12(토) 14:00 예시 설명회, 예시구민회관",
            "문의 02-000-0000, info@example.com",
            "보내기");
    String answer = ChiefOfStaff.answerAfter(texts);
    assertTrue(answer.startsWith("1. 12/12(토) 14:00 예시 설명회"));
    assertFalse(answer.contains("지난 대화"));
    assertFalse(answer.contains("검색 중"));
    assertFalse(answer.contains("보내기"));
    assertFalse(answer.contains("@"));
    assertFalse(answer.contains("02-000-0000"));
  }

  @Test
  public void givenOtherConversationOnly_whenReading_thenNoAnswer() {
    assertEquals("", ChiefOfStaff.answerAfter(List.of("다른 대화", "다른 답")));
  }

  @Test
  public void givenAssistantControls_thenOnlySendIsPressedNeverPaymentOrDelete() {
    assertTrue(ChiefOfStaff.sendControl("메시지 보내기", ""));
    assertTrue(ChiefOfStaff.sendControl("Send message", ""));
    assertTrue(ChiefOfStaff.sendControl("전송", ""));
    for (String s : new String[] {"결제", "구독 결제하기", "주문", "신청", "대화 삭제", "보내기 삭제"})
      assertFalse(s, ChiefOfStaff.sendControl(s, ""));
  }

  @Test
  public void givenBusyLabels_thenWorkingIsDetected() {
    assertTrue(ChiefOfStaff.busy(List.of("답변 생성 중…")));
    assertTrue(ChiefOfStaff.busy(List.of("중지")));
    assertFalse(ChiefOfStaff.busy(List.of("12월 설명회 목록입니다")));
  }

  @Test
  public void givenReport_whenShownOnDevice_thenGenericSourcesBecomeConfiguredLabels() {
    assertEquals(
        "알파는 3건, 베타는 2건",
        ChiefOfStaff.localize("비서 A는 3건, 비서 B는 2건", "알파", "베타"));
    assertEquals("외부 AI 비서 A", ChiefOfStaff.label("", 0));
    assertTrue(ChiefOfStaff.card("알파", "베타").contains(ChiefOfStaff.INSTRUCTION));
    assertFalse(ChiefOfStaff.configured("x.a", ""));
    assertFalse(ChiefOfStaff.configured("x.a", "x.a"));
    assertTrue(ChiefOfStaff.configured("x.a", "x.b"));
  }
}
