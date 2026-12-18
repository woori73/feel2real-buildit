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
        // given / when / then: 읽을 만큼만 잠깐 보이고 코디 화면으로 간다
        assertTrue(PhoneNow.DONE_MS >= 2000 && PhoneNow.DONE_MS <= 4000);
        assertTrue(PhoneNow.DONE.contains("코디 화면으로 갑니다"));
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
    public void givenResult_whenFinished_thenShortDoneLineOnly() {
        // given / when / then: 결과 글은 코디 화면에서 보고, 그 앱 화면에는 짧은 끝 표시만
        assertEquals(PhoneNow.DONE, PhoneNow.finished(null));
        assertEquals(PhoneNow.DONE, PhoneNow.finished("엄마 방에\n보냈어요"));
    }
}
