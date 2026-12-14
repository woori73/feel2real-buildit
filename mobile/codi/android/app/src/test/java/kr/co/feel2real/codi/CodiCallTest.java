package kr.co.feel2real.codi;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.pm.ServiceInfo;
import android.view.View;
import org.junit.Test;

public class CodiCallTest {

    @Test
    public void givenAndroid14WithMicPermission_whenCallStarts_thenMicrophoneAndPlaybackTypes() {
        // given
        int sdk = 34;
        // when
        int types = CodiCall.serviceTypes(sdk, true, false);
        // then
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE | ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, types);
    }

    @Test
    public void givenNoMicPermissionYet_whenCallStarts_thenPlaybackOnlySoStartIsNotRefused() {
        // given
        boolean micGranted = false;
        // when
        int types = CodiCall.serviceTypes(35, micGranted, false);
        // then
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, types);
    }

    @Test
    public void givenScreenConsent_whenShowingScreen_thenMediaProjectionTypeAdded() {
        // given
        boolean projecting = true;
        // when
        int types = CodiCall.serviceTypes(34, true, projecting);
        // then
        assertTrue((types & ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) != 0);
        assertTrue((types & ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) != 0);
    }

    @Test
    public void givenOldAndroid_whenCallStarts_thenNoTypes() {
        // given
        int sdk = 28;
        // when
        int types = CodiCall.serviceTypes(sdk, true, true);
        // then
        assertEquals(0, types);
    }

    @Test
    public void givenCallActive_whenAppGoesBehindAnotherApp_thenPageStillToldVisible() {
        // given
        boolean calling = true;
        // when
        int reported = CodiCall.reportedVisibility(calling, View.GONE);
        // then
        assertEquals(View.VISIBLE, reported);
    }

    @Test
    public void givenNoCall_whenAppGoesToBackground_thenRealVisibility() {
        // given
        boolean calling = false;
        // when
        int reported = CodiCall.reportedVisibility(calling, View.GONE);
        // then
        assertEquals(View.GONE, reported);
    }

    @Test
    public void givenCallInAnotherAppWithOverlayPermission_whenSyncing_thenBubbleShown() {
        // given / when / then
        assertTrue(CodiCall.bubbleShown(true, false, true));
        assertFalse(CodiCall.bubbleShown(true, true, true));   // 코디 앱이 보이면 숨김
        assertFalse(CodiCall.bubbleShown(true, false, false)); // 권한 거부: 알림만
        assertFalse(CodiCall.bubbleShown(false, false, true)); // 통화 아님
    }

    @Test
    public void givenFoldScreen_whenScaling_thenLongEdgeCappedKeepingRatio() {
        // given
        int width = 2176, height = 1812;
        // when
        int[] out = CodiCall.scaled(width, height, CodiCall.MAX_EDGE);
        // then
        assertArrayEquals(new int[] {1600, 1332}, out);
        assertArrayEquals(new int[] {1080, 1500}, CodiCall.scaled(1080, 1500, 1600));
    }

    @Test
    public void givenOwnerWording_whenReadingLabels_thenMatchesRequest() {
        // given / when / then
        assertEquals("코디 통화 중", CodiCall.TITLE);
        assertEquals("끝내기", CodiCall.HANG_UP);
        assertEquals("말 보내기", CodiCall.SEND_TURN);
        assertEquals("화면 보여주기", CodiCall.SHOW_SCREEN);
        assertEquals("화면 1장을 코디에게 보냈어요", CodiCall.SCREEN_SENT);
    }

    @Test
    public void givenAndroid14OrLater_whenMicAndPlaybackRefused_thenShortServiceIsLastResort() {
        // given
        int sdk = 34;
        // when
        int type = CodiCall.lastResortType(sdk);
        // then
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE, type);
    }

    @Test
    public void givenAndroid13OrEarlier_whenMicAndPlaybackRefused_thenNoLastResortType() {
        // given
        int sdk = 33;
        // when
        int type = CodiCall.lastResortType(sdk);
        // then
        assertEquals(-1, type);
    }

    @Test
    public void givenFoldedFace_whenTappedOnce_thenSendsTurnAndLongPressOpensCard() {
        // given
        boolean folded = false, expanded = true;
        // when / then: 한 번 누름 = 말 보내기, 길게 누름 = 카드 펼침, 펼친 뒤 누름 = 접기, 끌기 = 아무것도 안 함
        assertEquals(CodiCall.FaceTap.SEND, CodiCall.faceTap(folded, false, 120L));
        assertEquals(CodiCall.FaceTap.TOGGLE, CodiCall.faceTap(folded, false, CodiCall.LONG_PRESS_MS));
        assertEquals(CodiCall.FaceTap.TOGGLE, CodiCall.faceTap(expanded, false, 120L));
        assertEquals(CodiCall.FaceTap.NONE, CodiCall.faceTap(folded, true, 120L));
    }

    @Test
    public void givenScreenHeight_whenPlacingFoldedBubble_thenRightEdgeBelowMiddleAndInsideScreen() {
        // given
        int height = 2000;
        // when
        int y = CodiCall.edgeY(height, 100);
        // then
        assertEquals(1100, y);
        assertEquals(50, CodiCall.edgeY(100, 50));
        assertEquals(0, CodiCall.edgeY(40, 100));
        assertTrue(CodiCall.FACE_DP < 56);
    }
}
