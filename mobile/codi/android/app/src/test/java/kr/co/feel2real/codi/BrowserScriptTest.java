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
}
