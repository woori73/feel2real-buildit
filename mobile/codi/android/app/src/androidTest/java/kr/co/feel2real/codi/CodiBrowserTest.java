package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;

import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;

/** 앱 안 브라우저를 연습 민원 사이트(휴대폰 안 작은 서버)에서 실제로 움직인다: 안내창, 고르는 칸, 본인인증 새 창. */
@RunWith(AndroidJUnit4.class)
public class CodiBrowserTest {
    private static final String FORM = "<!doctype html><meta charset=utf-8><title>form</title>"
        + "<button type=button onclick=\"alert('필수 항목입니다')\">안내</button>"
        + "<select aria-label=회사><option value=''>선택</option><option value=c>카드</option></select>"
        + "<button type=button onclick=\"window.open('/auth')\">본인인증</button>";
    private static final String AUTH = "<!doctype html><meta charset=utf-8><title>auth</title>"
        + "<button type=button onclick=\"opener.document.title='done';window.close()\">마침</button>";

    private static void serve(ServerSocket server) {
        while (!server.isClosed()) {
            try (var socket = server.accept()) {
                String line = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)).readLine();
                byte[] body = (line != null && line.contains("/auth") ? AUTH : FORM).getBytes(StandardCharsets.UTF_8);
                socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\nContent-Length: "
                    + body.length + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                socket.getOutputStream().write(body);
            } catch (IOException closed) {
                // 시험이 끝나 서버를 닫았거나 브라우저가 먼저 끊었다.
            }
        }
    }

    @Test
    public void givenComplaintSite_whenCodiClicksThroughAuthWindow_thenNoticeChoiceAndReturnAreSeen() throws Exception {
        // given
        try (var server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
            new Thread(() -> serve(server)).start();
            String site = "http://localhost:" + server.getLocalPort() + "/";
            var titles = new ArrayBlockingQueue<String>(1);
            String html = "<!doctype html><title>loading</title><script>(async () => {"
                + "const b = window.Capacitor.Plugins.CodiBrowser; const at = (p, n) => p.elements.find(e => e.name === n).ref;"
                + "try { let p = await b.open({ url: '" + site + "' }); const out = [p.title];"
                + "p = await b.click({ ref: at(p, '안내') }); out.push(p.notice);"
                + "p = await b.type({ ref: at(p, '회사'), text: '카드' }); out.push(p.elements.find(e => e.name === '회사').value);"
                + "p = await b.click({ ref: at(p, '본인인증') }); out.push(p.title);"
                + "await b.click({ ref: at(p, '마침') }); p = await b.read(); out.push(p.title);"
                + "document.title = 'probe:' + out.join(','); }"
                + "catch (e) { document.title = 'probe:error ' + (e.message || e); }"
                + "})();</script>";
            try (var scenario = ActivityScenario.launch(MainActivity.class)) {
                scenario.onActivity(activity -> {
                    WebView view = activity.getBridge().getWebView();
                    view.stopLoading();
                    view.setWebViewClient(new WebViewClient() {
                        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest request) {
                            return new WebResourceResponse("text/html", "UTF-8", new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
                        }
                    });
                    view.setWebChromeClient(new WebChromeClient() {
                        @Override public void onReceivedTitle(WebView v, String title) {
                            if (title != null && title.startsWith("probe:")) titles.offer(title);
                        }
                    });
                    // when
                    view.loadUrl("https://feel2real.co.kr/codi");
                });
                // then
                assertEquals("probe:form,필수 항목입니다,카드,auth,done", titles.poll(60, TimeUnit.SECONDS));
            }
        }
    }
}
