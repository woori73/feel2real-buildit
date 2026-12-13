package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class ChiefOfStaffTest {
  // 지시문은 이제 서버 모델이 정한다. 시험에는 공개 정보 검색 예시 문장만 쓴다.
  static final String INSTRUCTION =
      "[코디 위임] 이번 주에 열리는 공개 입시·교육 설명회 일정을 찾아서 날짜, 시간, 장소, 주최를 목록으로 알려 줘. 공개된 정보만 찾아 줘.";

  @Test
  public void givenPublicSearchInstruction_thenSafe() {
    assertTrue(ChiefOfStaff.safe(INSTRUCTION));
  }

  @Test
  public void givenPublicSearchWithSchoolWords_thenAllowed() {
    // 「학생」「학부모」 낱말만 있는 공개 검색은 막지 않는다.
    for (String s :
        new String[] {
          "[코디 위임] 고등학생 대상 입시 설명회 일정 찾아 줘",
          "[코디 위임] 중학생 학부모 대상 진학 설명회를 찾아 줘",
          "[코디 위임] 수능 성적 발표일이 언제인지 알려 줘"
        }) assertTrue(s, ChiefOfStaff.safe(s));
  }

  @Test
  public void givenOwnersDoNotIncludeInstruction_whenChecking_thenSafe() {
    // given: 「학생 이름·연락처는 쓰지 마세요」는 자료가 아니라 넣지 말라는 말이다(2026-12-14 원장 실사용)
    String s = "[코디 위임] 2027년 AI 비서 앱 동향을 조사해 출처 링크를 달고, 학생 이름·연락처는 쓰지 마세요.";
    // when / then
    assertTrue(ChiefOfStaff.safe(s));
    assertTrue(ChiefOfStaff.safe("[코디 위임] 출처 링크를 달고 학생 이름은 쓰지 마세요. 공개 자료만 찾아 줘"));
  }

  @Test
  public void givenNegationButRealDataStillPresent_whenChecking_thenNotSent() {
    // given / when / then: 이름이 이미 있거나 부정 뒤에 실제 자료를 요청하면 막는다
    assertFalse(ChiefOfStaff.safe("가명민수 학생 이름은 쓰지 마"));
    assertFalse(ChiefOfStaff.safe("학생 이름은 빼고 출결 기록을 정리해"));
  }

  @Test
  public void givenPrivateAcademyData_whenInInstruction_thenNotSent() {
    for (String s :
        new String[] {
          "이번 주 학생 출결 정리해 줘",
          "학부모 연락처 찾아 줘",
          "장부 매출 합계 알려 줘",
          "등원 안 한 아이 알려 줘",
          "민수의 성적 비교해 줘",
          "김예시 학생 점수 알려 줘",
          "이번 시험 85점 받은 아이 찾아 줘",
          "010-0000-1234 로 연락해 줘",
          "someone@example.com 메일 찾아 줘"
        }) assertFalse(s, ChiefOfStaff.safe(s));
  }

  @Test
  public void givenScreenTexts_whenReadingAnswer_thenOnlyTextAfterOurInstructionAndRedacted() {
    var texts =
        List.of(
            "지난 대화: 다른 이야기",
            INSTRUCTION,
            "검색 중",
            "1. 12/12(토) 14:00 예시 설명회, 예시구민회관",
            "문의 02-000-0000, info@example.com",
            "보내기");
    String answer = ChiefOfStaff.answerAfter(texts, INSTRUCTION);
    assertTrue(answer.startsWith("1. 12/12(토) 14:00 예시 설명회"));
    assertFalse(answer.contains("지난 대화"));
    assertFalse(answer.contains("검색 중"));
    assertFalse(answer.contains("보내기"));
    assertFalse(answer.contains("@"));
    assertFalse(answer.contains("02-000-0000"));
  }

  @Test
  public void givenOtherConversationOnly_whenReading_thenNoAnswer() {
    assertEquals("", ChiefOfStaff.answerAfter(List.of("다른 대화", "다른 답"), INSTRUCTION));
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
    assertTrue(ChiefOfStaff.card("알파, 베타", INSTRUCTION).contains(INSTRUCTION));
    assertTrue(ChiefOfStaff.card("알파, 베타", INSTRUCTION).contains("알파, 베타"));
    assertFalse(ChiefOfStaff.configured("x.a", ""));
    assertFalse(ChiefOfStaff.configured("x.a", "x.a"));
    assertTrue(ChiefOfStaff.configured("x.a", "x.b"));
  }
}
