package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SpeechJoinTest {
  @Test
  public void givenLongSpeech_whenRecognizerRestartsPartialsAfterPause_thenBeginningIsKept() {
    // given
    SpeechJoin join = new SpeechJoin();
    join.partial("내일 오후 세 시");
    join.partial("내일 오후 세 시에 김 선생님 반 수업을");
    // when
    join.partial("네 시로");
    join.partial("네 시로 옮겨 줘");
    // then
    assertEquals("내일 오후 세 시에 김 선생님 반 수업을 네 시로 옮겨 줘", join.text());
  }

  @Test
  public void givenSegmentFinal_whenSamePartialRepeated_thenNotDoubled() {
    // given
    SpeechJoin join = new SpeechJoin();
    join.partial("유튜브");
    join.finalText("유튜브 열어");
    // when
    join.partial("유튜브 열어");
    join.finalText(null);
    // then
    assertEquals("유튜브 열어", join.text());
  }

  @Test
  public void givenKeptText_whenFinalRepeatsWholeSpeech_thenSingleCopy() {
    // given
    SpeechJoin join = new SpeechJoin();
    join.finalText("오늘 결석한 학생들");
    // when
    join.finalText("오늘 결석한 학생들 보강 일정 정리해 줘");
    // then
    assertEquals("오늘 결석한 학생들 보강 일정 정리해 줘", join.text());
  }

  @Test
  public void givenPartialOnly_whenSessionEndsWithoutFinal_thenPartialIsKept() {
    // given
    SpeechJoin join = new SpeechJoin();
    join.partial("유튜브 열어");
    // when
    join.finalText("");
    // then
    assertEquals("유튜브 열어", join.text());
  }

  @Test
  public void givenGrowingPartial_whenRecognizerRevisesFirstWordSameLength_thenNotTreatedAsRestart() {
    // given
    String before = "고디야 유튜브 열어";
    // when
    boolean restart = SpeechJoin.restarted(before, "코디야 유튜브 열어");
    // then
    assertFalse(restart);
    assertTrue(SpeechJoin.restarted("내일 오후 세 시에 수업을", "네 시로"));
  }

  @Test
  public void givenText_whenClear_thenEmpty() {
    // given
    SpeechJoin join = new SpeechJoin();
    join.finalText("지울 말");
    join.partial("이것도");
    // when
    join.clear();
    // then
    assertEquals("", join.text());
  }

  @Test
  public void givenLongPartial_whenFinalHoldsOnlyTail_thenBeginningIsKept() {
    // given
    SpeechJoin join = new SpeechJoin();
    join.partial("내일 오후 세 시에 김 선생님 반 수업을 네 시로 옮기고");
    // when
    join.finalText("학부모님께 알려 줘");
    // then
    assertEquals("내일 오후 세 시에 김 선생님 반 수업을 네 시로 옮기고 학부모님께 알려 줘", join.text());
  }
}
