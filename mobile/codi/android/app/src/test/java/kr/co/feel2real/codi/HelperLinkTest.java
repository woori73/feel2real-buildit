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

    @Test
    public void givenDownloadUrls_whenCheckingApkUrl_thenOnlyHttpsReleaseOrOwnServerApkPasses() {
        // given
        String release = "https://github.com/woori73/codi-helper/releases/latest/download/codi-helper.apk";

        // when / then
        assertTrue(HelperLink.apkUrl(release, ORIGIN));
        assertTrue(HelperLink.apkUrl("https://feel2real.co.kr/download/codi-helper.apk", ORIGIN));
        assertFalse(HelperLink.apkUrl("https://github.com/woori73/codi-helper/releases/latest", ORIGIN));
        assertFalse(HelperLink.apkUrl("https://play.google.com/store/apps/details.apk", ORIGIN));
        assertFalse(HelperLink.apkUrl("http://github.com/woori73/codi-helper/x.apk", ORIGIN));
        assertFalse(HelperLink.apkUrl("https://evil.example/codi-helper.apk", ORIGIN));
        assertFalse(HelperLink.apkUrl(null, ORIGIN));
    }

    @Test
    public void givenEnabledAccessibilityList_whenCheckingHelper_thenOnlyHelperPackageCounts() {
        // given
        String on = "com.other/.Svc:" + HelperLink.ACCESSIBILITY_SERVICE;
        String shortForm = "kr.co.feel2real.codi.helper/com.mobilerun.portal.service.MobilerunAccessibilityService";
        String upstreamOnly = "com.mobilerun.portal/com.mobilerun.portal.service.MobilerunAccessibilityService";

        // when / then
        assertTrue(HelperLink.accessibilityOn(on));
        assertTrue(HelperLink.accessibilityOn(shortForm));
        assertFalse(HelperLink.accessibilityOn(upstreamOnly));
        assertFalse(HelperLink.accessibilityOn("kr.co.feel2real.codi.helperx/.Svc"));
        assertFalse(HelperLink.accessibilityOn(""));
        assertFalse(HelperLink.accessibilityOn(null));
    }

    @Test
    public void givenLinks_whenCheckingPhoneLink_thenOnlyCodiPhoneOpensConnectScreen() {
        // given / when / then
        assertTrue(HelperLink.isPhoneLink("codi://phone"));
        assertTrue(HelperLink.isPhoneLink("codi://phone?from=helper"));
        assertFalse(HelperLink.isPhoneLink("codi://phonex"));
        assertFalse(HelperLink.isPhoneLink("codi://voice"));
        assertFalse(HelperLink.isPhoneLink(null));
        assertEquals("https://feel2real.co.kr/codi/phone", HelperLink.phoneUrl(ORIGIN));
    }

    @Test
    public void givenCurrentPage_whenReturningFromHelper_thenOnlyPhonePageIsKept() {
        // given / when / then
        assertTrue(HelperLink.onPhonePage("https://feel2real.co.kr/codi/phone", ORIGIN));
        assertTrue(HelperLink.onPhonePage("https://feel2real.co.kr/codi/phone?auto=1", ORIGIN));
        assertFalse(HelperLink.onPhonePage("https://feel2real.co.kr/codi", ORIGIN));
        assertFalse(HelperLink.onPhonePage("https://feel2real.co.kr/codi/phonebook", ORIGIN));
        assertFalse(HelperLink.onPhonePage(null, ORIGIN));
    }

    @Test
    public void givenWebViewLocations_whenCheckingTrustedPage_thenOnlyOwnCodiOrPhonePagePasses() {
        // given / when / then
        assertTrue(HelperLink.trustedPage("https://feel2real.co.kr/codi", ORIGIN));
        assertTrue(HelperLink.trustedPage("https://feel2real.co.kr/codi/phone?auto=1", ORIGIN));
        assertFalse(HelperLink.trustedPage("https://feel2real.co.kr/codi/settings", ORIGIN));
        assertFalse(HelperLink.trustedPage("https://evil.example/codi/phone", ORIGIN));
        assertFalse(HelperLink.trustedPage("https://feel2real.co.kr:8443/codi/phone", ORIGIN));
        assertFalse(HelperLink.trustedPage(null, ORIGIN));
        assertFalse(HelperLink.trustedPage("not a url", ORIGIN));
    }

    @Test
    public void givenConnectRequest_whenSomethingIsMissing_thenSpecificReasonIsGiven() {
        // given
        String url = "wss://feel2real.co.kr/ws/phone-portal";
        String token = "f2rp_" + "A".repeat(43);

        // when / then
        assertEquals(HelperLink.PAGE_UNTRUSTED, HelperLink.connectProblem(false, url, token, ORIGIN));
        assertEquals(HelperLink.NO_TOKEN, HelperLink.connectProblem(true, url, "", ORIGIN));
        assertEquals(HelperLink.NO_TOKEN, HelperLink.connectProblem(true, url, null, ORIGIN));
        assertEquals(HelperLink.BAD_URL, HelperLink.connectProblem(true, "wss://other.example/ws/phone-portal", token, ORIGIN));
        assertEquals(null, HelperLink.connectProblem(true, url, token, ORIGIN));
    }

    @Test
    public void givenInstalledHelperAndPins_whenCheckingHandoff_thenEachFailureHasItsOwnReason() {
        // given
        String pin = "AA".repeat(32);

        // when / then
        assertEquals(HelperLink.NOT_INSTALLED, HelperLink.handoffProblem(null, pin, false));
        assertEquals(HelperLink.UPSTREAM_ONLY, HelperLink.handoffProblem(HelperLink.UPSTREAM_PACKAGE, pin, false));
        assertEquals(HelperLink.NO_PIN, HelperLink.handoffProblem(HelperLink.FORK_PACKAGE, "", false));
        assertEquals(HelperLink.CERT_MISMATCH, HelperLink.handoffProblem(HelperLink.FORK_PACKAGE, pin, false));
        assertEquals(null, HelperLink.handoffProblem(HelperLink.FORK_PACKAGE, pin, true));
    }

    @Test
    public void givenReasonsFromPage_whenNormalizingBubbleReason_thenOnlyCallPassesAndEmptyMeansCall() {
        // given / when / then
        assertEquals("call", HelperLink.bubbleReason("call"));
        assertEquals("call", HelperLink.bubbleReason(" call "));
        assertEquals("call", HelperLink.bubbleReason(null));
        assertEquals("call", HelperLink.bubbleReason(""));
        assertEquals(null, HelperLink.bubbleReason("ad"));
        assertEquals(null, HelperLink.bubbleReason("CALL"));
    }

    @Test
    public void givenProviderOwner_whenAskingBubble_thenOnlyHelperForkWithMatchingPinIsAsked() {
        // given
        String pin = "AB".repeat(32);
        // when / then
        assertTrue(HelperLink.canAskBubble(HelperLink.FORK_PACKAGE, pin, true));
        assertFalse(HelperLink.canAskBubble(HelperLink.FORK_PACKAGE, pin, false));
        assertTrue(HelperLink.canAskBubble(HelperLink.FORK_PACKAGE, "", false)); // 지문 없는 시험 빌드
        assertFalse(HelperLink.canAskBubble("com.evil.app", "", true));
        assertFalse(HelperLink.canAskBubble(HelperLink.UPSTREAM_PACKAGE, pin, true));
        assertFalse(HelperLink.canAskBubble(null, pin, true));
    }

    @Test
    public void givenHelperProviderContract_whenReading_thenMatchesHelperPr7() {
        // given / when / then
        assertEquals("content://kr.co.feel2real.codi.helper.bubble", HelperLink.BUBBLE_URI);
        assertEquals("SHOW_CODI_BUBBLE", HelperLink.METHOD_SHOW_BUBBLE);
        assertEquals("HIDE_CODI_BUBBLE", HelperLink.METHOD_HIDE_BUBBLE);
        assertEquals("reason", HelperLink.EXTRA_REASON);
    }

    @Test
    public void givenHelperAnswers_whenReadingResult_thenOkIsNullAndOthersKeepErrorCode() {
        // given / when / then
        assertEquals(null, HelperLink.bubbleError("ok", null));
        assertEquals("untrusted_caller", HelperLink.bubbleError("error", "untrusted_caller"));
        assertEquals("accessibility_off", HelperLink.bubbleError("error", "accessibility_off"));
        assertEquals("error", HelperLink.bubbleError(null, null));
        assertEquals("error", HelperLink.bubbleError("error", ""));
    }

    @Test
    public void givenUpdateAddress_whenChecking_thenFixedHelperReleaseIsTheFirstHop() {
        // given
        String fixed = HelperLink.UPDATE_URL;

        // when / then
        assertEquals("https://github.com/woori73/codi-helper/releases/latest/download/codi-helper.apk", fixed);
        assertTrue(HelperLink.updateHop(fixed));
        assertTrue(HelperLink.updateHop("https://github.com/woori73/codi-helper/releases/download/v0.8.10/codi-helper.apk"));
    }

    @Test
    public void givenRedirectHops_whenChecking_thenOnlyHelperReleaseAndGithubAssetHostsPass() {
        // given / when / then
        assertTrue(HelperLink.updateHop("https://objects.githubusercontent.com/github-production-release-asset/1/2?X-Amz=1"));
        assertTrue(HelperLink.updateHop("https://release-assets.githubusercontent.com/github-production-release-asset/1/2"));
        assertFalse(HelperLink.updateHop("https://github.com/someone/else/releases/latest/download/codi-helper.apk"));
        assertFalse(HelperLink.updateHop("https://github.com/woori73/codi-helper/archive/main.zip"));
        assertFalse(HelperLink.updateHop("http://github.com/woori73/codi-helper/releases/latest/download/codi-helper.apk"));
        assertFalse(HelperLink.updateHop("https://objects.githubusercontent.com.evil.example/x.apk"));
        assertFalse(HelperLink.updateHop("https://raw.githubusercontent.com/woori73/codi-helper/main/x.apk"));
        assertFalse(HelperLink.updateHop("https://user@objects.githubusercontent.com/x.apk"));
        assertFalse(HelperLink.updateHop("https://objects.githubusercontent.com:8443/x.apk"));
        assertFalse(HelperLink.updateHop("https://feel2real.co.kr/codi-helper.apk"));
        assertFalse(HelperLink.updateHop(null));
    }

    @Test
    public void givenRedirectLocation_whenResolving_thenAbsoluteAddressAgainstCurrent() {
        // given
        String current = "https://github.com/woori73/codi-helper/releases/latest/download/codi-helper.apk";

        // when / then
        assertEquals("https://github.com/woori73/codi-helper/releases/download/v0.8.10/codi-helper.apk",
            HelperLink.redirectTarget(current, "/woori73/codi-helper/releases/download/v0.8.10/codi-helper.apk"));
        assertEquals("https://objects.githubusercontent.com/a?b=1",
            HelperLink.redirectTarget(current, "https://objects.githubusercontent.com/a?b=1"));
        assertEquals(null, HelperLink.redirectTarget(current, ""));
        assertEquals(null, HelperLink.redirectTarget(current, null));
    }
}
