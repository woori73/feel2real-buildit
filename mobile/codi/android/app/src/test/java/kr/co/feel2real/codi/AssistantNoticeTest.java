package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import org.junit.Test;

public class AssistantNoticeTest {
  @Test
  public void givenKnownAssistantPackage_whenAssistant_thenNamed() {
    // given
    String pkg = "com.pickle.client";
    // when
    String name = AssistantNotice.assistant(pkg, "아무 이름");
    // then
    assertEquals("피클", name);
  }

  @Test
  public void givenUnknownPackageWithAssistantLabel_whenAssistant_thenLabelUsed() {
    // given / when
    String name = AssistantNotice.assistant("com.example.bird", "버드 AI");
    // then
    assertEquals("버드 AI", name);
  }

  @Test
  public void givenPersonalChatOrCodi_whenAssistant_thenIgnored() {
    // given / when / then
    assertNull(AssistantNotice.assistant("com.kakao.talk", "카카오톡"));
    assertNull(AssistantNotice.assistant("kr.co.feel2real.codi", "코디"));
    assertNull(AssistantNotice.assistant(null, "버드"));
  }

  @Test
  public void givenCodeAndAccountNumbers_whenClean_thenMasked() {
    // given
    String raw = "인증번호 123456\n계좌 110-123-456789 확인";
    // when
    String text = AssistantNotice.clean(raw);
    // then
    assertEquals("인증번호 **** 계좌 **** 확인", text);
  }

  @Test
  public void givenLongOrEmpty_whenClean_thenClippedOrBlank() {
    // given
    String longText = "가".repeat(500);
    // when / then
    assertEquals(AssistantNotice.TEXT_LIMIT, AssistantNotice.clean(longText).length());
    assertEquals("", AssistantNotice.clean(null));
    assertEquals("3시 회의", AssistantNotice.clean("3시 회의"));
  }

  @Test
  public void givenKakaoToktokRoom_whenAssistant_thenOnlyThatRoomCaught() {
    // given / when / then
    assertEquals("톡톡박사", AssistantNotice.assistant("com.kakao.talk", "카카오톡", "카카오 톡톡박사", null));
    assertEquals("톡톡박사", AssistantNotice.assistant("com.kakao.talk", "카카오톡", "알림", "톡톡박사"));
    assertEquals("카나나", AssistantNotice.assistant("com.kakao.talk", "카카오톡", "카나나", null));
    assertEquals("카나나", AssistantNotice.assistant("com.kakao.talk", "카카오톡", "새 메시지", "카나나"));
    assertEquals("카나나", AssistantNotice.assistant("com.kakao.talk", "카카오톡", "kanana", null));
    assertEquals("하츠", AssistantNotice.assistant("com.kakao.talk", "카카오톡", "하츠", null));
    assertNull(AssistantNotice.assistant("com.kakao.talk", "카카오톡", "친구", "가족방"));
  }

  @Test
  public void givenOtherApp_whenFourArgAssistant_thenSameAsPackageRule() {
    // given / when / then
    assertEquals("뮤즈", AssistantNotice.assistant("com.facebook.aura", null, "톡톡박사", null));
    assertNull(AssistantNotice.assistant("com.example.bank", "은행", "톡톡박사", null));
  }
}
