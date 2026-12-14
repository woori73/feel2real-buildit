package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.webkit.WebViewFeature;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class CodiSpeechBridgeTest {
    // Serve synthetic HTML locally at the requested origin. Keep the actual Activity's
    // document-start script, native message listener and registered Android plugin.
    private String probe(String origin) throws InterruptedException {
        var titles = new ArrayBlockingQueue<String>(1);
        String html = "<!doctype html><title>loading</title><script>(async () => {"
            + "const speech = window.Capacitor?.Plugins?.SpeechRecognition;"
            + "if (!speech || !window.Capacitor?.Plugins?.Camera?.getPhoto) { document.title = 'probe:absent'; return; }"
            + "try { await speech.stop(); await speech.stop(); const result = await speech.available();"
            + "document.title = 'probe:' + window.Capacitor.getPlatform() + ':' + typeof result.available"
            + " + ':segmented=' + result.segmentedSession; }"
            + "catch { document.title = 'probe:error'; }"
            + "})();</script>";
        try (var scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                assertTrue(WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT));
                WebView view = activity.getBridge().getWebView();
                view.stopLoading();
                view.setWebViewClient(new WebViewClient() {
                    @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest request) {
                        return new WebResourceResponse("text/html", "UTF-8",
                            new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
                    }
                });
                view.setWebChromeClient(new WebChromeClient() {
                    @Override public void onReceivedTitle(WebView v, String title) {
                        if (title != null && title.startsWith("probe:") && (origin + "/codi").equals(v.getUrl())) titles.offer(title);
                    }
                });
                view.loadUrl(origin + "/codi");
            });
            return titles.poll(20, TimeUnit.SECONDS);
        }
    }

    // The test emulator runs Android 15 (API 35), so the bridge must offer the continuous (segmented) session.
    @Test public void givenProductionOrigin_whenDocumentStarts_thenNativeSpeechAvailableResponds() throws Exception {
        assertEquals("probe:android:boolean:segmented=true", probe("https://feel2real.co.kr"));
    }

    @Test public void givenUnlistedOrigin_whenDocumentStarts_thenSpeechProxyIsAbsent() throws Exception {
        assertEquals("probe:absent", probe("https://outside.invalid"));
    }
}
