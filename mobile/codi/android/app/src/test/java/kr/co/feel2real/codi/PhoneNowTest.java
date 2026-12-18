package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import org.junit.Test;

public class PhoneNowTest {
    @Test
    public void givenStates_whenLook_thenHideWatchOrYourTurn() {
        // given / when / then
        assertEquals(PhoneNow.Look.HIDE, PhoneNow.look(false, true));
        assertEquals(PhoneNow.Look.WATCHING, PhoneNow.look(true, false));
        assertEquals(PhoneNow.Look.YOUR_TURN, PhoneNow.look(true, true));
    }

    @Test
    public void givenNoTask_whenKeepPolling_thenStopsAfterShownOrFewTries() {
        // given / when / then
        assertTrue(PhoneNow.keepPolling(true, true, 9));
        assertFalse(PhoneNow.keepPolling(false, true, 0));
        assertTrue(PhoneNow.keepPolling(false, false, 2));
        assertFalse(PhoneNow.keepPolling(false, false, PhoneNow.IDLE_POLLS));
    }

    @Test
    public void givenLongLine_whenClip_thenOneShortLine() {
        // given
        String line = "원장님 차례:\n로그인·인증 " + "가".repeat(100);
        // when
        String clipped = PhoneNow.clip(line);
        // then
        assertEquals(PhoneNow.MAX_CHARS, clipped.length());
        assertTrue(clipped.startsWith("원장님 차례: 로그인·인증"));
        assertTrue(clipped.endsWith("…"));
        assertEquals("", PhoneNow.clip(null));
    }

    @Test
    public void givenLooks_whenAskingTouchAndStop_thenOnlyOwnerTurnAndFinishedAreTouchable() {
        // given / when / then: 코디가 하는 중엔 손이 닿지 않고, 원장님 차례·끝 표시는 누를 수 있다. [멈추기]는 원장님 차례에만
        assertFalse(PhoneNow.touchable(PhoneNow.Look.HIDE));
        assertFalse(PhoneNow.touchable(PhoneNow.Look.WATCHING));
        assertTrue(PhoneNow.touchable(PhoneNow.Look.YOUR_TURN));
        assertTrue(PhoneNow.touchable(PhoneNow.Look.FINISHED));
        assertTrue(PhoneNow.showsStop(PhoneNow.Look.YOUR_TURN));
        assertFalse(PhoneNow.showsStop(PhoneNow.Look.FINISHED));
    }

    @Test
    public void givenTaskEnded_whenShowingDone_thenShortThenBackToCodi() {
        // given / when / then: 읽을 만큼 잠깐 보이고 코디 화면으로 간다(누르면 펼쳐 보고 머문다)
        assertTrue(PhoneNow.DONE_MS >= 3000 && PhoneNow.DONE_MS <= 8000);
        assertTrue(PhoneNow.DONE.contains("코디 화면으로 갑니다"));
        assertTrue(PhoneNow.OPEN_LINES > PhoneNow.FOLDED_LINES);
    }

    @Test
    public void givenQuestion_whenLook_thenYesNoOrTypingAndTouchable() {
        // given / when / then
        assertEquals(PhoneNow.Look.ASK, PhoneNow.look(true, true, "「보내기」 누를까요?", false));
        assertEquals(PhoneNow.Look.ASK_TEXT, PhoneNow.look(true, true, "어느 방에 보낼까요?", true));
        assertEquals(PhoneNow.Look.YOUR_TURN, PhoneNow.look(true, true, "", false));
        assertEquals(PhoneNow.Look.HIDE, PhoneNow.look(false, false, "남은 질문", true));
        assertTrue(PhoneNow.touchable(PhoneNow.Look.ASK));
        assertTrue(PhoneNow.typing(PhoneNow.Look.ASK_TEXT));
        assertFalse(PhoneNow.typing(PhoneNow.Look.ASK));
        assertFalse(PhoneNow.showsStop(PhoneNow.Look.ASK));
    }

    @Test
    public void givenAnswers_whenPaths_thenServerAddresses() {
        // given / when / then
        assertEquals("/api/codi/phone/now/answer?yes=true", PhoneNow.answerPath(true));
        assertEquals("/api/codi/phone/now/answer?yes=false", PhoneNow.answerPath(false));
        assertEquals("/api/codi/phone/now/reply?text=%EC%97%84%EB%A7%88+%EB%B0%A9", PhoneNow.replyPath(" 엄마 방 "));
    }

    @Test
    public void givenResult_whenFinished_thenDoneLineThenWholeResult() {
        // given
        String longResult = "가".repeat(500);
        // when / then: 결과가 없으면 끝 줄만, 있으면 끝 줄 다음에 줄바꿈을 살린 전체 결과
        assertEquals(PhoneNow.DONE, PhoneNow.finished(null));
        assertEquals(PhoneNow.DONE + "\n코디: 엄마 방에\n보냈어요", PhoneNow.finished("엄마  방에 \n 보냈어요"));
        assertTrue(PhoneNow.finished(longResult).endsWith(longResult));
        assertTrue(PhoneNow.finished("가".repeat(2000)).endsWith("…"));
    }

    @Test
    public void givenBubbleStopped_whenDoneLineArrives_thenNotShownAgain() {
        // given: 코디 앱이 보여 줄을 이미 거둠
        // when / then: 끝 표시라도 다시 띄우지 않는다
        assertFalse(PhoneNow.mayShow(true));
        assertTrue(PhoneNow.mayShow(false));
    }
}
