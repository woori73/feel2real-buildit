package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.time.LocalDateTime;
import org.junit.Test;

public class DemoRecordingTest {
  private static final String ASK = "다른 비서에게 이번 주 설명회 일정 찾아 달라고 해 줘";

  @Test
  public void givenNoRecordingWord_whenApproved_thenDoesNotRecord() {
    // given: 「녹화」가 없는 시작 문장
    var r = new DemoRecording(ASK);
    // when: 위임 카드 승인
    boolean ask = r.approve();
    // then: 카드에 녹화 줄이 없고, 동의창도 녹화도 없다.
    assertEquals("", r.cardLine());
    assertFalse(ask);
    assertFalse(r.mayRequestConsent());
    assertFalse(r.recording());
    assertFalse(r.end(DemoRecording.End.REPORT));
  }

  @Test
  public void givenRefusalWording_thenNotRecording() {
    assertFalse(DemoRecording.wanted(ASK + " 녹화는 하지 마"));
    assertFalse(DemoRecording.wanted(ASK + " 녹화 없이"));
    assertTrue(DemoRecording.wanted("이번 주 설명회 일정 찾아 달라고 하고 녹화도 해 줘"));
  }

  @Test
  public void givenModelRecordFlag_thenSameStatesAsWording() {
    // given: phone_action 의 record=true (원장이 녹화를 원한다고 모델이 판단)
    var r = new DemoRecording(true);
    // then: 카드에 표시, 승인 전에는 동의창 없음
    assertEquals("화면 녹화: 함", r.cardLine());
    assertFalse(r.mayRequestConsent());
    assertTrue(r.approve());
    assertTrue(r.mayRequestConsent());
    assertEquals("", new DemoRecording(false).cardLine());
  }

  @Test
  public void givenRecordingWord_whenNotYetApproved_thenNoConsentDialog() {
    // given: 「녹화」가 있다
    var r = new DemoRecording(ASK + " 녹화도 해 줘");
    // then: 카드에 「화면 녹화: 함」, 그러나 승인 전에는 동의창을 띄울 수 없다.
    assertEquals("화면 녹화: 함", r.cardLine());
    assertFalse(r.mayRequestConsent());
    r.consent(true); // 승인 전 동의 결과는 무시된다.
    assertFalse(r.recording());
    // when: 승인
    assertTrue(r.approve());
    // then: 이제 동의창을 띄우고, 원장이 「시작」을 눌러야 녹화한다.
    assertTrue(r.mayRequestConsent());
    r.consent(true);
    assertTrue(r.recording());
  }

  @Test
  public void givenConsentDeclined_whenProceedWithout_thenRunsWithoutRecording() {
    var r = new DemoRecording("설명회 녹화도 해 줘");
    r.approve();
    r.consent(false);
    assertEquals(DemoRecording.State.DECLINED, r.state());
    r.proceedWithout();
    assertFalse(r.recording());
    assertFalse(r.end(DemoRecording.End.REPORT));
  }

  @Test
  public void givenRecording_whenAnyEndPath_thenStopsExactlyOnce() {
    for (DemoRecording.End why : DemoRecording.End.values()) {
      // given: 녹화 중
      var r = new DemoRecording("설명회 녹화도 해 줘");
      r.approve();
      r.consent(true);
      // when/then: 실패·사용자 중지·로그인 인계·시간 초과·서비스 종료·보고 — 모두 멈추고 파일을 닫는다.
      assertTrue(why.name(), r.end(why));
      assertFalse(why.name(), r.recording());
      // 두 번째 끝 신호는 아무것도 하지 않는다.
      assertFalse(why.name(), r.end(DemoRecording.End.SERVICE_GONE));
    }
  }

  @Test
  public void givenScreen_thenFileNameAndEvenSize() {
    assertEquals("20261214_093005.mp4", DemoRecording.fileName(LocalDateTime.of(2026, 12, 14, 9, 30, 5)));
    assertEquals(1812, DemoRecording.even(1812));
    assertEquals(2174, DemoRecording.even(2175));
  }
}
