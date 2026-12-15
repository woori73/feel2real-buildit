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
}
