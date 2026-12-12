package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HelperLinkTest {
    private static final String ORIGIN = "https://feel2real.co.kr";

    @Test
    public void givenStoreOrReleaseOrOwnServer_whenCheckingInstallUrl_thenOnlyThoseHttpsHostsPass() {
        // given / when / then
        assertTrue(HelperLink.installUrl("https://play.google.com/store/apps/details?id=x", ORIGIN));
        assertTrue(HelperLink.installUrl("https://github.com/owner/repo/releases/latest", ORIGIN));
        assertTrue(HelperLink.installUrl("https://feel2real.co.kr/download/helper", ORIGIN));
        assertFalse(HelperLink.installUrl("http://github.com/owner/repo", ORIGIN));
        assertFalse(HelperLink.installUrl("https://evil.example/apk", ORIGIN));
        assertFalse(HelperLink.installUrl("https://github.com.evil.example/apk", ORIGIN));
        assertFalse(HelperLink.installUrl(null, ORIGIN));
    }

    @Test
    public void givenSocketUrls_whenChecking_thenOnlyOwnServerPhonePortalPathPasses() {
        // given / when / then
        assertTrue(HelperLink.socketUrl("wss://feel2real.co.kr/ws/phone-portal", ORIGIN));
        assertFalse(HelperLink.socketUrl("ws://feel2real.co.kr/ws/phone-portal", ORIGIN));
        assertFalse(HelperLink.socketUrl("wss://other.example/ws/phone-portal", ORIGIN));
        assertFalse(HelperLink.socketUrl("wss://feel2real.co.kr/ws/other", ORIGIN));
        assertFalse(HelperLink.socketUrl("wss://user@feel2real.co.kr/ws/phone-portal", ORIGIN));
    }

    @Test
    public void givenTokens_whenChecking_thenOnlyServerFormatPasses() {
        // given / when / then
        assertTrue(HelperLink.token("f2rp_" + "A".repeat(43)));
        assertFalse(HelperLink.token("A".repeat(48)));
        assertFalse(HelperLink.token("f2rp_short"));
        assertFalse(HelperLink.token(null));
    }

    @Test
    public void givenPinnedDigest_whenComparing_thenColonsAndCaseIgnoredAndEmptyNeverTrusted() {
        // given
        String actual = HelperLink.certDigest(new byte[] {1, 2, 3});
        StringBuilder colons = new StringBuilder();
        for (int i = 0; i < actual.length(); i += 2) colons.append(i == 0 ? "" : ":").append(actual, i, i + 2);

        // when / then
        assertEquals(64, actual.length());
        assertTrue(HelperLink.trustedCert(colons.toString().toLowerCase(), actual));
        assertFalse(HelperLink.trustedCert("", actual));
        assertFalse(HelperLink.trustedCert(colons.toString(), HelperLink.certDigest(new byte[] {9})));
    }
}
