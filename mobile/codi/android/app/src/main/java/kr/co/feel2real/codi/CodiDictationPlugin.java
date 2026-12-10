package kr.co.feel2real.codi;

import android.Manifest;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import java.util.ArrayList;

/**
 * One continuous dictation session per mic tap. Android keeps listening across utterances: each final result is sent
 * to the page as a {@code text} event and the next segment starts right away, with no round trip through JavaScript.
 *
 * <p>Service choice: the standard recognition service (on Samsung phones the Google/Samsung cloud service with Korean
 * installed) is used first. The on-device recognizer (Android 12+) needs a downloaded language pack and showed cold
 * starts and busy errors on the Fold6, so it is only used when the standard service is missing, or once as a fallback
 * when the standard service reports the language as unsupported/unavailable.
 *
 * <p>Events: {@code state} {state: preparing|listening|stopped, reason?: user|silence|pause|error:&lt;code&gt;},
 * {@code text} {text}. Recognized speech is never logged.
 */
@CapacitorPlugin(name = "CodiDictation", permissions = @Permission(alias = "microphone", strings = { Manifest.permission.RECORD_AUDIO }))
public class CodiDictationPlugin extends Plugin {
    private static final long FINISH_WAIT_MS = 2_000;
    // SpeechRecognizer must be created and called on the main thread. All fields below are touched only there.
    private final Handler main = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private DictationPolicy policy;
    private String language = "ko-KR";
    private boolean active, finishing, onDevice, speaking, segmentReady;
    private int session, listen;
    private String partial = "";
    private final Runnable silenceCheck = new Runnable() {
        @Override public void run() {
            if (!active) return;
            String reason = policy.expired(SystemClock.elapsedRealtime());
            if (reason != null) end(reason);
            else main.postDelayed(this, 500);
        }
    };

    @PluginMethod
    public void available(PluginCall call) {
        main.post(() -> {
            JSObject result = new JSObject();
            result.put("available", standardAvailable() || onDeviceAvailable());
            call.resolve(result);
        });
    }

    /** Starts a session. Resolves once listening has been requested; progress arrives as events. */
    @PluginMethod
    public void start(PluginCall call) {
        if (getPermissionState("microphone") != PermissionState.GRANTED) {
            call.reject("Missing permission");
            return;
        }
        String requested = call.getString("language", "ko-KR");
        main.post(() -> {
            if (!standardAvailable() && !onDeviceAvailable()) {
                call.reject("Speech recognition unavailable");
                return;
            }
            if (active) end("user");
            begin(requested);
            call.resolve();
        });
    }

    /** Tap again: let the segment in progress deliver its last words, then end. */
    @PluginMethod
    public void finish(PluginCall call) {
        main.post(() -> {
            if (active && !finishing && (speaking || !partial.isEmpty()) && recognizer != null) {
                finishing = true;
                recognizer.stopListening();
                int current = session;
                main.postDelayed(() -> { if (active && session == current) end("user"); }, FINISH_WAIT_MS);
            } else if (active && !finishing) {
                end("user");
            }
            call.resolve();
        });
    }

    /** Ends now and drops a segment in progress (the user started typing, left the screen or reloaded). */
    @PluginMethod
    public void stop(PluginCall call) {
        main.post(() -> {
            partial = "";
            end("user");
            call.resolve();
        });
    }

    @Override
    protected void handleOnPause() {
        main.post(() -> {
            partial = "";
            end("pause");
        });
    }

    @Override
    protected void handleOnDestroy() {
        main.post(() -> {
            partial = "";
            end("pause");
        });
    }

    private void begin(String requested) {
        session++;
        language = requested;
        active = true;
        finishing = false;
        onDevice = !standardAvailable() && onDeviceAvailable();
        boolean other = onDevice ? standardAvailable() : onDeviceAvailable();
        policy = new DictationPolicy(SystemClock.elapsedRealtime(), other);
        emitState("preparing", null);
        listenNow();
        main.postDelayed(silenceCheck, 500);
    }

    private void listenNow() {
        if (!active) return;
        int token = ++listen;
        partial = "";
        speaking = false;
        segmentReady = false;
        try {
            if (recognizer == null) recognizer = create();
            recognizer.setRecognitionListener(new Segment(token));
            recognizer.startListening(intent());
        } catch (RuntimeException e) {
            failed(DictationPolicy.ERROR_CLIENT);
            return;
        }
        main.postDelayed(() -> {
            if (active && token == listen && !segmentReady) failed(DictationPolicy.ERROR_NOT_READY);
        }, DictationPolicy.READY_LIMIT_MS);
    }

    private void failed(int code) {
        if (!active) return;
        listen++; // late callbacks from the failed segment are ignored
        if (!partial.isEmpty()) emitText(partial); // keep words already heard in a segment that then failed
        if (finishing) {
            end("user");
            return;
        }
        DictationPolicy.Decision decision = policy.onError(code, SystemClock.elapsedRealtime());
        switch (decision.kind()) {
            case STOP -> end(decision.reason());
            case RESTART -> later(decision.delayMs());
            case RECREATE -> {
                release();
                later(decision.delayMs());
            }
            case SWITCH_SERVICE -> {
                release();
                onDevice = !onDevice;
                later(decision.delayMs());
            }
        }
    }

    private void later(long delayMs) {
        int current = session;
        main.postDelayed(() -> { if (active && session == current) listenNow(); }, delayMs);
    }

    private void end(String reason) {
        if (!active) return;
        if (!partial.isEmpty() && !"pause".equals(reason)) emitText(partial);
        active = false;
        finishing = false;
        listen++;
        main.removeCallbacks(silenceCheck);
        release();
        emitState("stopped", reason);
    }

    private void release() {
        if (recognizer == null) return;
        try { recognizer.cancel(); } catch (RuntimeException ignored) { }
        try { recognizer.destroy(); } catch (RuntimeException ignored) { }
        recognizer = null;
    }

    private SpeechRecognizer create() {
        if (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            return SpeechRecognizer.createOnDeviceSpeechRecognizer(getContext());
        return SpeechRecognizer.createSpeechRecognizer(getContext());
    }

    private Intent intent() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getContext().getPackageName());
        return intent;
    }

    private boolean standardAvailable() {
        return SpeechRecognizer.isRecognitionAvailable(getContext());
    }

    private boolean onDeviceAvailable() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(getContext());
    }

    private void emitState(String state, String reason) {
        JSObject event = new JSObject();
        event.put("state", state);
        if (reason != null) event.put("reason", reason);
        notifyListeners("state", event);
    }

    private void emitText(String text) {
        partial = "";
        JSObject event = new JSObject();
        event.put("text", text);
        notifyListeners("text", event);
    }

    private static String first(Bundle bundle) {
        if (bundle == null) return "";
        ArrayList<String> matches = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return matches == null || matches.isEmpty() || matches.get(0) == null ? "" : matches.get(0).trim();
    }

    /** Callbacks for one startListening call. A later segment or the end of the session makes it stale. */
    private final class Segment implements RecognitionListener {
        private final int token;

        Segment(int token) { this.token = token; }

        private boolean current() { return active && token == listen; }

        @Override public void onReadyForSpeech(Bundle params) {
            if (!current()) return;
            segmentReady = true;
            boolean first = !policy.everReady();
            policy.ready(SystemClock.elapsedRealtime());
            if (first) emitState("listening", null);
        }

        @Override public void onBeginningOfSpeech() {
            if (!current()) return;
            speaking = true;
            policy.heard(SystemClock.elapsedRealtime());
        }

        @Override public void onPartialResults(Bundle partialResults) {
            if (!current()) return;
            String text = first(partialResults);
            if (text.isEmpty()) return;
            partial = text;
            policy.heard(SystemClock.elapsedRealtime());
        }

        @Override public void onResults(Bundle results) {
            if (!current()) return;
            String text = first(results);
            if (text.isEmpty()) text = partial;
            if (!text.isEmpty()) {
                policy.heard(SystemClock.elapsedRealtime());
                emitText(text);
            }
            if (finishing) {
                end("user");
                return;
            }
            String reason = policy.expired(SystemClock.elapsedRealtime());
            if (reason != null) end(reason);
            else listenNow();
        }

        @Override public void onError(int error) {
            if (current()) failed(error);
        }

        @Override public void onEndOfSpeech() {
            if (current()) speaking = false;
        }

        @Override public void onRmsChanged(float rmsdB) { }
        @Override public void onBufferReceived(byte[] buffer) { }
        @Override public void onEvent(int eventType, Bundle params) { }
    }
}
