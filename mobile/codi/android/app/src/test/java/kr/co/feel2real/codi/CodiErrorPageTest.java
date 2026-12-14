package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CodiErrorPageTest {
    private static final String ORIGIN = "https://feel2real.co.kr";
    private static final String LOCAL = "https://localhost";

    @Test
    public void givenOurScreenFailsAsWholePage_whenDeciding_thenCodiHandlesIt() {
        // given
        String url = ORIGIN + "/academy/enrolled-approvals";
        // when
        boolean handled = CodiErrorPage.handles(url, ORIGIN, true);
        // then
        assertTrue(handled);
    }

    @Test
    public void givenImageOrOtherSiteFails_whenDeciding_thenDefaultHandlingStays() {
        // given / when / then
        assertFalse("화면 속 이미지·스크립트 실패", CodiErrorPage.handles(ORIGIN + "/img/a.png", ORIGIN, false));
        assertFalse("다른 사이트", CodiErrorPage.handles("https://example.com/x", ORIGIN, true));
        assertFalse("비슷한 이름의 다른 사이트", CodiErrorPage.handles("https://feel2real.co.kr.example.com/x", ORIGIN, true));
        assertFalse("암호화 안 된 주소", CodiErrorPage.handles("http://feel2real.co.kr/x", ORIGIN, true));
        assertFalse("다른 포트", CodiErrorPage.handles("https://feel2real.co.kr:8443/x", ORIGIN, true));
    }

    @Test
    public void givenEmptyOrNonHtmlErrorResponse_whenDeciding_thenAppPageIsShown() {
        // given: 운영의 빈 본문 403(Content-Type 없음)이 net::ERR_INVALID_RESPONSE가 됐다.
        // when / then
        assertEquals(CodiErrorPage.HttpAction.SHOW_APP_PAGE, CodiErrorPage.onHttpError(403, null));
        assertEquals(CodiErrorPage.HttpAction.SHOW_APP_PAGE, CodiErrorPage.onHttpError(500, "application/json"));
    }

    @Test
    public void givenServerErrorPageInHtml_whenDeciding_thenServerPageWithWayBackIsKept() {
        // given / when
        CodiErrorPage.HttpAction action = CodiErrorPage.onHttpError(403, "text/html");
        // then
        assertEquals(CodiErrorPage.HttpAction.SHOW_SERVER_PAGE, action);
    }

    @Test
    public void givenDeployRestartGatewayError_whenDeciding_thenExistingAutoReconnectIsUsed() {
        // given / when / then
        for (int status : new int[] {502, 503, 504}) {
            assertEquals(CodiErrorPage.HttpAction.RECONNECT, CodiErrorPage.onHttpError(status, "text/html"));
        }
    }

    @Test
    public void givenFailedScreen_whenBuildingAppPageUrl_thenRetryCarriesOnlyOurAddress() {
        // given
        String failed = ORIGIN + "/academy/enrolled-approvals?business=3";
        // when
        String page = CodiErrorPage.pageUrl(LOCAL, failed, ORIGIN);
        String foreign = CodiErrorPage.pageUrl(LOCAL, "https://example.com/x", ORIGIN);
        // then
        assertEquals(LOCAL + "/load-error.html?retry=https%3A%2F%2Ffeel2real.co.kr%2Facademy%2Fenrolled-approvals%3Fbusiness%3D3", page);
        assertEquals(LOCAL + "/load-error.html", foreign);
    }

    @Test
    public void givenCurrentUrl_whenCheckingErrorPage_thenOnlyTheAppPageCounts() {
        // given / when / then
        assertTrue(CodiErrorPage.isShowing(LOCAL + "/load-error.html?retry=x", LOCAL));
        assertTrue(CodiErrorPage.isShowing(LOCAL + "/load-error.html", LOCAL));
        assertFalse(CodiErrorPage.isShowing(ORIGIN + "/codi", LOCAL));
        assertFalse(CodiErrorPage.isShowing(null, LOCAL));
    }
}
