package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import org.junit.Test;

public class NativeLoginTest {
    @Test
    public void givenKakaoTalkAndKey_whenRoute_thenTalkOnlyWhenBoth() {
        // given / when / then
        assertTrue(NativeLogin.kakaoTalk(true, "key"));
        assertFalse(NativeLogin.kakaoTalk(false, "key"));
        assertFalse(NativeLogin.kakaoTalk(true, " "));
        assertFalse(NativeLogin.kakaoTalk(true, null));
    }

    @Test
    public void givenFailures_whenErrorCode_thenCancelledUnavailableOrFailed() {
        // given / when / then
        assertEquals(NativeLogin.CANCELLED, NativeLogin.errorCode("GetCredentialCancellationException x"));
        assertEquals(NativeLogin.CANCELLED, NativeLogin.errorCode("ClientError Cancelled"));
        assertEquals(NativeLogin.UNAVAILABLE, NativeLogin.errorCode("NoCredentialException"));
        assertEquals(NativeLogin.UNAVAILABLE, NativeLogin.errorCode("GetCredentialProviderConfigurationException"));
        assertEquals(NativeLogin.FAILED, NativeLogin.errorCode("IOException"));
        assertEquals(NativeLogin.FAILED, NativeLogin.errorCode(null));
    }
}
