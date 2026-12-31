package kr.co.feel2real.codi;

import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeWebViewClient;

/**
 * 우리 서버 화면(메인 프레임)이 실패하면 안드로이드 기본 오류 화면 대신 앱 안의 한국어 안내 화면을 연다.
 * 그 밖의 실패(다른 사이트, 화면 속 이미지·스크립트)는 Capacitor 기본 처리 그대로다.
 */
final class CodiWebViewClient extends BridgeWebViewClient {
    private final Bridge bridge;
    private final String origin;

    CodiWebViewClient(Bridge bridge, String origin) {
        super(bridge);
        this.bridge = bridge;
        this.origin = origin;
    }

    // 앱 간편 로그인 시작은 크롬에서 연다(구글·카카오가 앱 안 화면 로그인을 막음). 로그인 뒤 codi://login 으로 돌아온다.
    @Override
    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        String url = request.getUrl() == null ? null : request.getUrl().toString();
        if (request.isForMainFrame() && AppLogin.isStart(url, origin)) {
            try {
                view.getContext().startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, request.getUrl())
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                return true;
            } catch (android.content.ActivityNotFoundException ignored) {
                return false;
            }
        }
        return super.shouldOverrideUrlLoading(view, request);
    }

    // 회원 앱: 홈페이지 화면으로 이어져도 맨 위 한 줄로 앱 첫 화면에 돌아온다.
    @Override
    public void onPageFinished(WebView view, String url) {
        super.onPageFinished(view, url);
        if (BackNavigation.needsAppBar(url, origin, BuildConfig.ENTRY_PATH))
            view.evaluateJavascript("(function(){var s=document.createElement('script');s.src='/js/codi_member_back.js?app=1&v=1';"
                + "document.head.appendChild(s);})()", null);
    }

    @Override
    public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
        String url = request.getUrl().toString();
        if (!CodiErrorPage.handles(url, origin, request.isForMainFrame())) {
            super.onReceivedError(view, request, error);
            return;
        }
        showAppPage(view, url);
    }

    @Override
    public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
        String url = request.getUrl().toString();
        if (!CodiErrorPage.handles(url, origin, request.isForMainFrame())) {
            super.onReceivedHttpError(view, request, response);
            return;
        }
        switch (CodiErrorPage.onHttpError(response.getStatusCode(), response.getMimeType())) {
            case RECONNECT -> super.onReceivedHttpError(view, request, response);
            case SHOW_APP_PAGE -> showAppPage(view, url);
            case SHOW_SERVER_PAGE -> {
                // 서버 오류 화면에 「코디로 돌아가기」가 있다. 덮어쓰지 않는다.
            }
        }
    }

    // 실패한 이동의 기본 오류 화면이 그려진 뒤에 안내 화면을 연다(콜백 안에서 바로 열면 기본 화면이 덮을 수 있다).
    private void showAppPage(WebView view, String failedUrl) {
        String page = CodiErrorPage.pageUrl(bridge.getLocalUrl(), failedUrl, origin);
        view.post(() -> view.loadUrl(page));
    }
}
