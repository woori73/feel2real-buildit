package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class VoiceProbeLaunchTest {
    @Test
    public void givenInstalledProbe_whenOpened_thenBothSwitchesAndNativeSpeechRespond() throws Exception {
        try (var scenario = ActivityScenario.launch(MainActivity.class)) {
            String state = "";
            // Query the real WebView. UIAutomator can expose the WebView as a single node.
            String check = """
                (() => {
                  if (!document.getElementById('voiceTrace') || !document.getElementById('voiceSegmented')) return 'loading';
                  if (document.getElementById('codiWorkMic').disabled) return 'controls disabled';
                  const speech = window.Capacitor?.Plugins?.SpeechRecognition;
                  if (!speech) return 'no bridge';
                  if (!window.probeStatus) {
                    window.probeStatus = 'pending';
                    speech.available().then(info => {
                      window.probeStatus = info.codiStreaming && info.segmentedSession ? 'ready' : 'missing capability';
                    }, () => { window.probeStatus = 'bridge error'; });
                  }
                  return window.probeStatus;
                })()
                """;
            for (int i = 0; i < 80; i++) {
                var answers = new ArrayBlockingQueue<String>(1);
                scenario.onActivity(activity -> activity.getBridge().getWebView().evaluateJavascript(check, answers::offer));
                state = answers.poll(2, TimeUnit.SECONDS);
                if ("\"ready\"".equals(state)) return;
                Thread.sleep(250);
            }
            assertEquals("\"ready\"", state);
        }
    }
}
