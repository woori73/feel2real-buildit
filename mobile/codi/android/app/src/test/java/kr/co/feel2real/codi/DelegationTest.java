package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class DelegationTest {
  // 시험용 가짜 패키지. 실제 외부 앱 이름은 저장소에 두지 않는다.
  private static final String A = "test.assistant.alpha", B = "test.assistant.beta";
  private static final String I = ChiefOfStaffTest.INSTRUCTION;

  private static Delegation.View view(
      String pkg, boolean editor, String text, boolean send, boolean busy, String answer) {
    return new Delegation.View(pkg, false, editor, text, send, busy, answer);
  }

  @Test
  public void givenApprovedCard_whenBothAssistantsAnswer_thenTypesSendsReadsAndCompares() {
    var d = new Delegation(List.of(A, B), I, 0);
    assertEquals(Delegation.Act.WAIT, d.next(view("other.app", false, "", false, false, ""), 100).act());
    var type = d.next(view(A, true, "", false, false, ""), 500);
    assertEquals(Delegation.Act.TYPE, type.act());
    assertEquals(I, type.message());
    assertEquals(Delegation.Act.SEND, d.next(view(A, true, I, true, false, ""), 900).act());
    // 작업 중 표시가 있는 동안은 기다린다.
    assertEquals(Delegation.Act.WAIT, d.next(view(A, true, "", false, true, "찾는 중"), 3000).act());
    assertEquals(Delegation.Act.WAIT, d.next(view(A, true, "", true, false, "12월 둘째 주 설명회"), 5000).act());
    // 같은 답이 4초 이상 그대로면 완료로 보고 다음 비서로 넘어간다.
    var next = d.next(view(A, true, "", true, false, "12월 둘째 주 설명회"), 9500);
    assertEquals(Delegation.Act.OPEN_NEXT, next.act());
    assertEquals(B, next.message());
    assertEquals(Delegation.Act.TYPE, d.next(view(B, true, "", false, false, ""), 10000).act());
    assertEquals(Delegation.Act.SEND, d.next(view(B, true, I, true, false, ""), 10400).act());
    d.next(view(B, true, "", true, false, "목록"), 12000);
    assertEquals(Delegation.Act.COMPARE, d.next(view(B, true, "", true, false, "목록"), 16500).act());
    var r = d.results();
    assertEquals("비서 A", r.get(0).source());
    assertTrue(r.get(0).ok());
    assertEquals("12월 둘째 주 설명회", r.get(0).answer());
    assertEquals("비서 B", r.get(1).source());
  }

  @Test
  public void givenFullRun_whenFinished_thenEachStageTimeIsRecordedForTheFold6Table() {
    // given: 승인된 위임, 앱 A 를 0초에 열었다.
    var d = new Delegation(List.of(A, B), I, 0);
    // when: 0.5초 입력칸 → 0.9초 입력 확인·보내기 → 3초 작업 중 → 5초 답 → 9.5초 완료
    d.next(view(A, true, "", false, false, ""), 500);
    d.next(view(A, true, I, true, false, ""), 900);
    d.next(view(A, true, "", false, true, "찾는 중"), 3000);
    d.next(view(A, true, "", true, false, "목록"), 5000);
    d.next(view(A, true, "", true, false, "목록"), 9500);
    // then: 단계별 시각과 답 글자 수만 남는다(화면 글은 담지 않는다).
    var m = d.results().get(0).measure();
    assertEquals(500L, m.editor());
    assertEquals(900L, m.typed());
    assertEquals(900L, m.sent());
    assertEquals(3000L, m.busy());
    assertEquals(9500L, m.done());
    assertEquals(2, m.answerChars());
    assertEquals("입력칸 ✓ 0.5초 · 입력 ✓ 0.9초 · 보내기 ✓ 0.9초 · 작업 중 ✓ 3.0초 · 완료 ✓ 9.5초 · 답 2자", m.line());
  }

  @Test
  public void givenEditorNeverFound_whenTimedOut_thenTableShowsWhereItStopped() {
    // given/when: 입력칸을 끝내 못 찾았다.
    var d = new Delegation(List.of(A), I, 0);
    d.next(view(A, false, "", false, false, ""), 1000);
    d.next(view(A, false, "", false, false, ""), Delegation.OPEN_TIMEOUT + 1);
    // then: 실패로 기록되고 모든 단계가 ✗ 로 남는다. 다음 앱은 새로 잰다.
    var r = d.results().get(0);
    assertFalse(r.ok());
    assertEquals("입력칸 ✗ · 입력 ✗ · 보내기 ✗ · 작업 중 ✗ · 완료 ✗ · 답 0자", r.measure().line());
  }

  @Test
  public void givenInstructionChangedInEditor_whenSendIsPossible_thenDoesNotSend() {
    var d = new Delegation(List.of(A, B), I, 0);
    d.next(view(A, true, "", false, false, ""), 100);
    var step = d.next(view(A, true, I + " 그리고 학생 명단도", true, false, ""), 400);
    assertNotEquals(Delegation.Act.SEND, step.act());
    // 시간이 지나면 이 비서는 실패로 기록하고 보내지 않은 채 다음으로 간다.
    var later = d.next(view(A, true, I + " 그리고 학생 명단도", true, false, ""), 5000);
    assertEquals(Delegation.Act.OPEN_NEXT, later.act());
    assertFalse(d.results().get(0).ok());
  }

  @Test
  public void givenUnapprovedApp_whenReadyToSend_thenDoesNotSend() {
    // 승인은 A 하나에만 있다. 다른 앱 화면에서는 보내지 않는다.
    var d = new Delegation(List.of(A), I, 0);
    assertEquals(Delegation.Act.WAIT, d.next(view(B, true, I, true, false, ""), 100).act());
  }

  @Test
  public void givenLoginScreen_whenObserved_thenHandsOffToOwner() {
    var d = new Delegation(List.of(A, B), I, 0);
    var step = d.next(new Delegation.View(A, true, false, "", false, false, ""), 100);
    assertEquals(Delegation.Act.HANDOFF, step.act());
  }

  @Test
  public void givenNoAnswer_whenTimeoutPasses_thenRecordsFailureAndMovesOn() {
    var d = new Delegation(List.of(A, B), I, 0);
    d.next(view(A, true, "", false, false, ""), 100);
    d.next(view(A, true, I, true, false, ""), 200);
    var step = d.next(view(A, true, "", false, true, ""), 200 + Delegation.ANSWER_TIMEOUT + 1);
    assertEquals(Delegation.Act.OPEN_NEXT, step.act());
    assertFalse(d.results().get(0).ok());
  }
}
