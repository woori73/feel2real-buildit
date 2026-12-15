package kr.co.feel2real.codi;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CodiDownloadsTest {
    @Test
    public void givenOurServerFile_whenDownloadPressed_thenAllowed() {
        // given
        String origin = "https://feel2real.co.kr";
        // when / then
        assertTrue(CodiDownloads.allowed("https://feel2real.co.kr/api/codi/assistant-rooms/1/attachments/14?download=true", origin));
    }

    @Test
    public void givenOtherSiteOrLookalike_whenDownloadPressed_thenRefused() {
        // given
        String origin = "https://feel2real.co.kr";
        // when / then: 다른 곳·비슷한 이름·암호화 안 된 주소는 받지 않는다
        assertFalse(CodiDownloads.allowed("https://example.com/a.mp4", origin));
        assertFalse(CodiDownloads.allowed("https://feel2real.co.kr.evil.com/a.mp4", origin));
        assertFalse(CodiDownloads.allowed("http://feel2real.co.kr/a.mp4", "http://feel2real.co.kr"));
        assertFalse(CodiDownloads.allowed(null, origin));
        assertFalse(CodiDownloads.allowed("https://feel2real.co.kr/a.mp4", ""));
    }

    @Test
    public void givenKoreanFileName_whenServerSendsUtf8Disposition_thenKeepsName() {
        // given
        String disposition = "attachment; filename=\"1of4.mp4\"; filename*=UTF-8''%EC%98%A4%EB%8A%98%20%EC%9E%91%EC%97%85%201of4.mp4";
        // when
        String name = CodiDownloads.utf8Name(disposition);
        // then
        org.junit.Assert.assertEquals("오늘 작업 1of4.mp4", name);
        org.junit.Assert.assertNull(CodiDownloads.utf8Name("attachment; filename=\"a.mp4\""));
        org.junit.Assert.assertEquals("a_b.mp4", CodiDownloads.utf8Name("attachment; filename*=UTF-8''a%2Fb.mp4"));
    }
}
