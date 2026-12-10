package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import kr.co.feel2real.codi.DictationPolicy.Decision;
import kr.co.feel2real.codi.DictationPolicy.Kind;
import org.junit.Test;

public class DictationPolicyTest {
    private static final long LIMIT = DictationPolicy.SILENCE_LIMIT_MS;

    @Test
    public void givenNobodySpoke_whenNoMatchOrSpeechTimeout_thenRestartQuietlyWithSmallBackoff() {
        // given: a session that just became ready
        DictationPolicy policy = new DictationPolicy(0, false);
        policy.ready(100);
        // when
        Decision first = policy.onError(DictationPolicy.ERROR_NO_MATCH, 1_000);
        Decision second = policy.onError(DictationPolicy.ERROR_SPEECH_TIMEOUT, 2_000);
        Decision many = null;
        for (int i = 0; i < 10; i++) many = policy.onError(DictationPolicy.ERROR_NO_MATCH, 3_000);
        // then: the same session keeps listening; delay grows but stays small
        assertEquals(new Decision(Kind.RESTART, 0, null), first);
        assertEquals(new Decision(Kind.RESTART, 250, null), second);
        assertEquals(Kind.RESTART, many.kind());
        assertEquals(1_000, many.delayMs());
    }

    @Test
    public void givenServiceStillBusy_whenBusyClientOrNotReady_thenRecreateRecognizer() {
        // given
        DictationPolicy policy = new DictationPolicy(0, false);
        // when
        Decision busy = policy.onError(DictationPolicy.ERROR_RECOGNIZER_BUSY, 100);
        Decision client = policy.onError(DictationPolicy.ERROR_CLIENT, 200);
        Decision notReady = policy.onError(DictationPolicy.ERROR_NOT_READY, 300);
        // then
        assertEquals(new Decision(Kind.RECREATE, 200, null), busy);
        assertEquals(new Decision(Kind.RECREATE, 400, null), client);
        assertEquals(new Decision(Kind.RECREATE, 600, null), notReady);
    }

    @Test
    public void givenSpeechHeard_whenNextQuietError_thenBackoffStartsOver() {
        // given: earlier retries raised the delay
        DictationPolicy policy = new DictationPolicy(0, false);
        policy.onError(DictationPolicy.ERROR_RECOGNIZER_BUSY, 100);
        policy.onError(DictationPolicy.ERROR_RECOGNIZER_BUSY, 200);
        // when
        policy.heard(300);
        Decision decision = policy.onError(DictationPolicy.ERROR_RECOGNIZER_BUSY, 400);
        // then
        assertEquals(200, decision.delayMs());
    }

    @Test
    public void givenPermissionRevoked_whenError_thenStopWithCode() {
        // given
        DictationPolicy policy = new DictationPolicy(0, true);
        // when
        Decision decision = policy.onError(DictationPolicy.ERROR_INSUFFICIENT_PERMISSIONS, 100);
        // then
        assertEquals(Decision.stop("error:9"), decision);
    }

    @Test
    public void givenOtherServiceAvailable_whenLanguageUnavailable_thenSwitchOnceThenStop() {
        // given
        DictationPolicy policy = new DictationPolicy(0, true);
        // when
        Decision first = policy.onError(DictationPolicy.ERROR_LANGUAGE_UNAVAILABLE, 100);
        Decision second = policy.onError(DictationPolicy.ERROR_LANGUAGE_NOT_SUPPORTED, 200);
        // then
        assertEquals(Kind.SWITCH_SERVICE, first.kind());
        assertEquals(Decision.stop("error:12"), second);
    }

    @Test
    public void givenNoOtherService_whenLanguageNotSupported_thenStop() {
        // given
        DictationPolicy policy = new DictationPolicy(0, false);
        // when
        Decision decision = policy.onError(DictationPolicy.ERROR_LANGUAGE_NOT_SUPPORTED, 100);
        // then
        assertEquals(Decision.stop("error:12"), decision);
    }

    @Test
    public void givenNetworkFailures_whenThreeInARow_thenStopAfterTwoRecreates() {
        // given
        DictationPolicy policy = new DictationPolicy(0, false);
        // when
        Decision first = policy.onError(DictationPolicy.ERROR_NETWORK, 100);
        Decision second = policy.onError(DictationPolicy.ERROR_SERVER, 200);
        Decision third = policy.onError(DictationPolicy.ERROR_AUDIO, 300);
        // then
        assertEquals(new Decision(Kind.RECREATE, 500, null), first);
        assertEquals(new Decision(Kind.RECREATE, 1_000, null), second);
        assertEquals(Decision.stop("error:3"), third);
    }

    @Test
    public void givenNetworkFailureThenSpeech_whenNetworkFailsAgain_thenCountRestarts() {
        // given
        DictationPolicy policy = new DictationPolicy(0, false);
        policy.onError(DictationPolicy.ERROR_NETWORK, 100);
        policy.onError(DictationPolicy.ERROR_NETWORK, 200);
        // when
        policy.heard(300);
        Decision decision = policy.onError(DictationPolicy.ERROR_NETWORK, 400);
        // then
        assertEquals(Kind.RECREATE, decision.kind());
    }

    @Test
    public void givenSpeechWithPauses_whenEachPauseShorterThanLimit_thenNeverExpires() {
        // given: 30 seconds of speech with 5 second pauses
        DictationPolicy policy = new DictationPolicy(0, false);
        policy.ready(1_500);
        // when / then
        for (long t = 1_500; t <= 31_500; t += 5_000) {
            assertNull(policy.expired(t + 4_999));
            policy.heard(t + 5_000);
        }
    }

    @Test
    public void givenReadyAfterSlowStart_whenLimitPassesSinceReady_thenSilence() {
        // given: preparing took 3 seconds; that time is not silence
        DictationPolicy policy = new DictationPolicy(0, false);
        policy.ready(3_000);
        // when / then
        assertNull(policy.expired(3_000 + LIMIT - 1));
        assertEquals("silence", policy.expired(3_000 + LIMIT));
        assertEquals(Decision.stop("silence"), policy.onError(DictationPolicy.ERROR_NO_MATCH, 3_000 + LIMIT));
    }

    @Test
    public void givenMicNeverOpened_whenLimitPasses_thenNotReadyError() {
        // given
        DictationPolicy policy = new DictationPolicy(0, false);
        // when
        String reason = policy.expired(LIMIT);
        // then
        assertEquals("error:not_ready", reason);
    }

    @Test
    public void givenLaterSegmentReady_whenReadyAgain_thenSilenceClockNotReset() {
        // given: the first ready starts the clock; later segments must not hide silence
        DictationPolicy policy = new DictationPolicy(0, false);
        policy.ready(0);
        // when
        policy.ready(LIMIT - 1);
        // then
        assertTrue(policy.everReady());
        assertEquals("silence", policy.expired(LIMIT));
    }
}
