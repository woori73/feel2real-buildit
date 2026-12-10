package kr.co.feel2real.codi;

/**
 * Decisions for one continuous dictation session (one mic tap). No Android types, so it runs as a JVM unit test.
 *
 * <p>The session keeps listening across utterances. Every error that only means "nothing was said" or "the service
 * tripped on a restart" is retried quietly. The session ends only on stop from the app, an app pause, a denied
 * permission, repeated network/audio failures, or {@link #SILENCE_LIMIT_MS} without hearing anything.
 */
final class DictationPolicy {
    /** Ten seconds since the last heard speech: long enough to think between sentences, short enough to free the mic. */
    static final long SILENCE_LIMIT_MS = 10_000;
    /** A segment whose microphone did not open within this time is recreated. */
    static final long READY_LIMIT_MS = 4_000;
    /** Network, audio or server failures in a row before giving up. */
    static final int MAX_HARD_FAILURES = 3;

    // android.speech.SpeechRecognizer.ERROR_* (public API constants, copied to keep this class free of Android).
    static final int ERROR_NETWORK_TIMEOUT = 1, ERROR_NETWORK = 2, ERROR_AUDIO = 3, ERROR_SERVER = 4, ERROR_CLIENT = 5,
        ERROR_SPEECH_TIMEOUT = 6, ERROR_NO_MATCH = 7, ERROR_RECOGNIZER_BUSY = 8, ERROR_INSUFFICIENT_PERMISSIONS = 9,
        ERROR_TOO_MANY_REQUESTS = 10, ERROR_SERVER_DISCONNECTED = 11, ERROR_LANGUAGE_NOT_SUPPORTED = 12,
        ERROR_LANGUAGE_UNAVAILABLE = 13;
    /** Ours, not Android's: the service never called onReadyForSpeech within {@link #READY_LIMIT_MS}. */
    static final int ERROR_NOT_READY = -1;

    enum Kind { RESTART, RECREATE, SWITCH_SERVICE, STOP }

    record Decision(Kind kind, long delayMs, String reason) {
        static Decision stop(String reason) { return new Decision(Kind.STOP, 0, reason); }
    }

    private final boolean otherServiceAvailable;
    private long lastHeardAt;
    private boolean everReady, switched;
    private int quietRetries, hardFailures;

    DictationPolicy(long now, boolean otherServiceAvailable) {
        this.lastHeardAt = now;
        this.otherServiceAvailable = otherServiceAvailable;
    }

    /** The microphone opened. The first time this happens the silence clock starts over: preparing is not silence. */
    void ready(long now) {
        if (!everReady) lastHeardAt = now;
        everReady = true;
    }

    /** Speech, a partial result or a final text arrived. */
    void heard(long now) {
        lastHeardAt = now;
        quietRetries = 0;
        hardFailures = 0;
    }

    boolean everReady() { return everReady; }

    /** Null while the session may keep listening; otherwise the stop reason. */
    String expired(long now) {
        if (now - lastHeardAt < SILENCE_LIMIT_MS) return null;
        return everReady ? "silence" : "error:not_ready";
    }

    Decision onError(int code, long now) {
        if (code == ERROR_INSUFFICIENT_PERMISSIONS) return Decision.stop("error:" + code);
        String reason = expired(now);
        if (reason != null) return Decision.stop(reason);
        switch (code) {
            case ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE -> {
                if (otherServiceAvailable && !switched) {
                    switched = true;
                    return new Decision(Kind.SWITCH_SERVICE, 0, null);
                }
                return Decision.stop("error:" + code);
            }
            case ERROR_NO_MATCH, ERROR_SPEECH_TIMEOUT -> {
                // Nobody spoke in this segment. Listen again; the silence clock decides when to stop.
                quietRetries++;
                return new Decision(Kind.RESTART, Math.min(250L * (quietRetries - 1), 1_000), null);
            }
            case ERROR_RECOGNIZER_BUSY, ERROR_CLIENT, ERROR_NOT_READY -> {
                // The service is still releasing the last segment or a cold start stalled. A fresh instance fixes it.
                quietRetries++;
                return new Decision(Kind.RECREATE, Math.min(200L * quietRetries, 1_000), null);
            }
            default -> {
                if (++hardFailures >= MAX_HARD_FAILURES) return Decision.stop("error:" + code);
                return new Decision(Kind.RECREATE, 500L * hardFailures, null);
            }
        }
    }
}
