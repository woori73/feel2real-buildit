package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import android.Manifest;
import android.app.Instrumentation;
import android.content.Intent;
import android.webkit.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class LessonRecordingTest {
  private final Instrumentation device = InstrumentationRegistry.getInstrumentation();

  public static final class Probe {
    final BlockingQueue<String> states = new LinkedBlockingQueue<>();

    @JavascriptInterface
    public void report(String value) {
      states.offer(value);
    }
  }

  private void shell(String command) throws Exception {
    try (var fd = device.getUiAutomation().executeShellCommand(command);
        var in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(fd)) {
      while (in.read() != -1) {
        /* wait until command completes */
      }
    }
  }

  private void checkInterruption(boolean lock) throws Exception {
    var context = device.getTargetContext();
    device
        .getUiAutomation()
        .grantRuntimePermission(context.getPackageName(), Manifest.permission.RECORD_AUDIO);
    String recorder;
    try (var in = device.getContext().getAssets().open("codi_lesson_capture.js")) {
      recorder = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    var probe = new Probe();
    String html =
        "<!doctype html><body><script>"
            + recorder
            + "</script><script>"
            + "let bytes=0; const capture=CodiLessonCapture({tick:()=>{},"
            + "upload:async(n,b)=>{const h=new Uint8Array(await b.arrayBuffer());"
            + "if(n===0 && h[0]===26 && h[1]===69 && h[2]===223 && h[3]===163)bytes=h.length},"
            + "finished:async(reason)=>Probe.report('ended:'+bytes+':'+reason)});"
            + "capture.start().then(ok=>Probe.report(ok?'recording':'unavailable'));"
            + "</script></body>";
    try (var scenario = ActivityScenario.launch(MainActivity.class)) {
      scenario.onActivity(
          activity -> {
            WebView web = activity.getBridge().getWebView();
            web.stopLoading();
            web.addJavascriptInterface(probe, "Probe");
            web.setWebViewClient(
                new WebViewClient() {
                  @Override
                  public WebResourceResponse shouldInterceptRequest(
                      WebView w, WebResourceRequest r) {
                    return new WebResourceResponse(
                        "text/html",
                        "UTF-8",
                        new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
                  }
                });
            web.loadUrl("https://feel2real.co.kr/codi/lesson");
          });
      assertEquals("recording", probe.states.poll(35, TimeUnit.SECONDS));
      android.os.SystemClock.sleep(1600);
      shell(lock ? "input keyevent KEYCODE_SLEEP" : "input keyevent KEYCODE_HOME");
      android.os.SystemClock.sleep(800);
      if (lock) {
        shell("input keyevent KEYCODE_WAKEUP");
        shell("wm dismiss-keyguard");
      }
      context.startActivity(
          new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      String result = probe.states.poll(30, TimeUnit.SECONDS);
      assertNotNull("recorder did not finish after returning", result);
      assertTrue(
          "expected one complete WebM and an interruption notice: " + result,
          result.matches("ended:[1-9][0-9]*:.*화면.*"));
    } finally {
      if (lock) {
        shell("input keyevent KEYCODE_WAKEUP");
        shell("wm dismiss-keyguard");
      }
    }
  }

  @Test
  public void givenRecording_whenHomeAndReturn_thenWebmIsSealed() throws Exception {
    checkInterruption(false);
  }

  @Test
  public void givenRecording_whenSleepAndWake_thenWebmIsSealed() throws Exception {
    checkInterruption(true);
  }
}
