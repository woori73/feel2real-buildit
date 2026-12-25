package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BrowserScriptTest {
    @Test
    public void givenUrls_whenCheckingWebUrl_thenOnlyHttpAndHttps() {
        // given / when / then
        assertTrue(BrowserScript.webUrl("https://example.com"));
        assertTrue(BrowserScript.webUrl("HTTP://example.com/a"));
        assertFalse(BrowserScript.webUrl("intent://scan#Intent;end"));
        assertFalse(BrowserScript.webUrl("javascript:alert(1)"));
        assertFalse(BrowserScript.webUrl("file:///sdcard/a"));
        assertFalse(BrowserScript.webUrl(null));
    }

    @Test
    public void givenTextWithQuotesAndNewlines_whenBuildingCall_thenArgumentsStayStrings() {
        // given
        String text = "a\"); alert(1); (\"\nb ";

        // when
        String js = BrowserScript.call("type", "e1", text);

        // then
        assertEquals("window.__codiBrowser.type(\"e1\",\"a\\\"); alert(1); (\\\"\\nb\\u2028\")", js);
    }

    @Test
    public void givenNoArguments_whenBuildingCall_thenEmptyParentheses() {
        // given / when / then
        assertEquals("window.__codiBrowser.snapshot()", BrowserScript.call("snapshot"));
    }

    @Test
    public void givenAuthAppAddress_whenUserJustTouched_thenOpensOnlyAppAddresses() {
        // given / when / then
        assertTrue(BrowserScript.appUrl("intent://auth#Intent;scheme=kakaotalk;end", 1000));
        assertTrue(BrowserScript.appUrl("kakaotalk://auth", 0));
        assertFalse("오래전에 만졌으면 열지 않는다", BrowserScript.appUrl("kakaotalk://auth", BrowserScript.APP_OPEN_WINDOW_MS + 1));
        assertFalse(BrowserScript.appUrl("https://example.com", 0));
        assertFalse(BrowserScript.appUrl("javascript:alert(1)", 0));
        assertFalse(BrowserScript.appUrl("content://sms/1", 0));
        assertFalse(BrowserScript.appUrl("tel:01000000000", 0));
        assertFalse(BrowserScript.appUrl(null, 0));
    }

    @Test
    public void givenKeyboard_whenTyping_thenPanelLeavesTheTypedPlaceVisible() {
        // given
        int total = 1767, keyboard = 672;

        // when / then
        assertEquals(1096, BrowserScript.panelHeight(total, 0, false, true));
        assertEquals(-1, BrowserScript.panelHeight(total, 0, true, false));
        assertEquals("대화에 쓰면 입력칸 자리를 비운다", 383, BrowserScript.panelHeight(total, keyboard, false, true));
        assertEquals("웹 페이지에 쓰면 자판 위를 다 쓴다", 1095, BrowserScript.panelHeight(total, keyboard, false, false));
        assertEquals(-1, BrowserScript.panelHeight(0, 0, false, false));
    }
}
