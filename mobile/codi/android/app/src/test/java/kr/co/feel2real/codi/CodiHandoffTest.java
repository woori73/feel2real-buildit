package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.List;
import java.util.Set;
import org.junit.Test;

/** 글 선택 메뉴 「코디에게」와 외부 AI 비서 앱으로 넘기기. 패키지는 가짜 이름만 쓴다. */
public class CodiHandoffTest {
  static final String PKG_A = "com.example.assistant.a", PKG_B = "com.example.assistant.b";
  static final String TEXT = "다음 주 설명회 일정을 정리해 주세요.";

  @Test
  public void givenSelectedText_whenProcessText_thenSelectionOrigin() {
    // given 다른 앱에서 글을 골라 「코디에게」를 눌렀다
    // when
    var in = CodiHandoff.inbound(CodiHandoff.ACTION_PROCESS_TEXT, "text/plain", null, TEXT);
    // then
    assertEquals(TEXT, in.text());
    assertEquals(CodiHandoff.Origin.SELECTION, in.origin());
  }

  @Test
  public void givenSharedText_whenSend_thenShareOrigin() {
    var in = CodiHandoff.inbound(CodiHandoff.ACTION_SEND, "text/plain", TEXT, null);
    assertEquals(CodiHandoff.Origin.SHARE, in.origin());
    assertEquals(TEXT, in.text());
  }

  @Test
  public void givenBlankTooLongOrOtherAction_whenInbound_thenNothing() {
    // given
    String tooLong = "가".repeat(CodiHandoff.MAX_TEXT + 1);
    // when / then
    assertNull(CodiHandoff.inbound(CodiHandoff.ACTION_PROCESS_TEXT, null, null, "   "));
    assertNull(CodiHandoff.inbound(CodiHandoff.ACTION_PROCESS_TEXT, null, null, tooLong));
    assertNull(CodiHandoff.inbound(CodiHandoff.ACTION_SEND, "image/png", TEXT, null));
    assertNull(CodiHandoff.inbound("android.intent.action.VIEW", "text/plain", TEXT, TEXT));
    assertNotNull(CodiHandoff.inbound(CodiHandoff.ACTION_PROCESS_TEXT, null, null, "가".repeat(CodiHandoff.MAX_TEXT)));
  }

  @Test
  public void givenBothInstalled_whenListing_thenAThenBWithLabels() {
    // given
    Set<String> installed = Set.of(PKG_A, PKG_B);
    // when
    var list = CodiHandoff.assistants(PKG_A, "예시 비서", PKG_B, "", installed::contains);
    // then
    assertEquals(2, list.size());
    assertEquals(CodiHandoff.A, list.get(0).source());
    assertEquals("예시 비서", list.get(0).label());
    assertEquals(CodiHandoff.B, list.get(1).label());
    assertEquals(PKG_B, CodiHandoff.target(CodiHandoff.B, list));
  }

  @Test
  public void givenUnsetOrMissingPackage_whenListing_thenOnlyInstalledOnes() {
    // given B 는 Secrets 에 없고 A 는 설치되지 않았다
    var none = CodiHandoff.assistants(PKG_A, "", "", "", p -> false);
    var onlyB = CodiHandoff.assistants(PKG_A, "", PKG_B, "", PKG_B::equals);
    // then
    assertTrue(none.isEmpty());
    assertEquals(List.of(CodiHandoff.B), onlyB.stream().map(CodiHandoff.Assistant::source).toList());
    assertNull(CodiHandoff.target(CodiHandoff.A, onlyB));
    assertNull(CodiHandoff.target("아무 앱", onlyB));
  }

  @Test
  public void givenSamePackageTwice_whenListing_thenOnce() {
    var list = CodiHandoff.assistants(PKG_A, "", PKG_A, "", p -> true);
    assertEquals(1, list.size());
  }

  @Test
  public void givenCurrentPage_whenShareArrives_thenOwnerOrStudentChatOpens() {
    // given / when / then — 대화 화면이면 그대로, 학생 앱 화면이면 학생 코디, 그 밖은 원장 코디
    assertNull(CodiHandoff.receivePath("/codi"));
    assertNull(CodiHandoff.receivePath("/naesintest/app/codi"));
    assertEquals("/naesintest/app/codi", CodiHandoff.receivePath("/naesintest/app"));
    assertEquals("/naesintest/app/codi", CodiHandoff.receivePath("/naesintest/app/review"));
    assertEquals("/codi", CodiHandoff.receivePath("/codi/settings"));
    assertEquals("/codi", CodiHandoff.receivePath("/naesintest/application"));
    assertEquals("/codi", CodiHandoff.receivePath(null));
  }

  @Test
  public void givenRecentHandoff_whenAnswerReturns_thenHintOnlyInWindow() {
    // given 10:00 에 비서 B 로 넘겼다
    long sent = 1_000_000L;
    // when / then
    assertEquals(CodiHandoff.B, CodiHandoff.hint(CodiHandoff.B, sent, sent + 60_000L));
    assertNull(CodiHandoff.hint(CodiHandoff.B, sent, sent + CodiHandoff.HINT_WINDOW + 1));
    assertNull(CodiHandoff.hint(null, sent, sent));
    assertNull(CodiHandoff.hint(CodiHandoff.B, -1, sent));
  }
}
