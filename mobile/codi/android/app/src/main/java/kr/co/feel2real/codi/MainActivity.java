package kr.co.feel2real.codi;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.community.speechrecognition.SpeechRecognition;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (BuildConfig.PHONE_DEMO) registerPlugin(PhoneDemoPlugin.class);
        registerPlugin(CodiWidgetPlugin.class);
        registerPlugin(CodiContactsPlugin.class);
        registerPlugin(CodiKakaoSharePlugin.class);
        registerPlugin(CodiIntentsPlugin.class);
        if (BuildConfig.HANDS_APP) registerPlugin(CodiHelperPlugin.class);
        registerPlugin(CodiSharePlugin.class);
        registerPlugin(CodiMorningPlugin.class);
        registerPlugin(CodiCallPlugin.class);
        registerPlugin(CodiAssistantsPlugin.class);
        registerPlugin(CodiLoginPlugin.class);
        registerPlugin(CodiBrowserPlugin.class);
        registerPlugin(CodiPhoneSurveyPlugin.class);
        registerPlugin(CodiExamWatchPlugin.class);
        super.onCreate(savedInstanceState);
        // 우리 서버 화면 열기가 실패하면 기본 오류 화면 대신 「다시 시도」·「코디로 돌아가기」 안내를 연다.
        if (getBridge() != null) getBridge().setWebViewClient(new CodiWebViewClient(getBridge(), codiOrigin()));
        // 서버가 앱 간편 로그인(크롬 로그인 → 앱으로 돌아오기)을 쓸 수 있는 새 앱인지 알도록 표시를 붙인다.
        if (getBridge() != null) {
            WebSettings web = getBridge().getWebView().getSettings();
            web.setUserAgentString(AppLogin.userAgent(web.getUserAgentString(), memberApp()));
        }
        // 「내려받기」 단추: 우리 서버 파일을 휴대폰 「다운로드」 폴더로 받는다(CodiDownloads).
        if (getBridge() != null) getBridge().getWebView().setDownloadListener((url, userAgent, disposition, mime, length) ->
            CodiDownloads.start(this, codiOrigin(), url, userAgent, disposition, mime));
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                goBackOrBackground();
            }
        });
        // 받아쓰기 동안 인식기 알림음(삐 소리)을 끈다. 끝나면 코디가 끈 소리만 되돌린다.
        // 화면을 다시 만들 때도 같은 기록을 써야 끈 소리를 빠짐없이 되돌린다.
        if (SpeechRecognition.sessionAudio == null) SpeechRecognition.sessionAudio = new SpeechEarcons();
        // 받아쓰기 녹음(Android 13+): 인식기와 같은 소리를 메모리에 모아, 마치면 서버가 정확한 글로 다시 받아쓴다.
        if (SpeechRecognition.audioTap == null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU)
            SpeechRecognition.audioTap = new DictationRecorder();
    }

    // 뒤로 가기: WebView 앞 화면(예: 학원 관리 홈 → 코디 대화)이 있으면 돌아가고, 없을 때만 앱을 뒤로 보낸다(종료하지 않음).
    // 화면 열기 실패 안내에서는 실패한 화면으로 되돌아가지 않고 코디 대화를 연다.
    private void goBackOrBackground() {
        // 앱 안 브라우저가 떠 있으면 그 안에서 뒤로(더 갈 곳이 없으면 닫기).
        if (CodiBrowserPlugin.onBack(getBridge())) return;
        WebView view = getBridge() == null ? null : getBridge().getWebView();
        boolean onError = view != null && CodiErrorPage.isShowing(view.getUrl(), getBridge().getLocalUrl());
        BackNavigation.Action action = BackNavigation.onBack(view != null && view.canGoBack(), onError);
        if (action == BackNavigation.Action.TO_CODI) view.loadUrl(codiOrigin() + BuildConfig.ENTRY_PATH);
        else if (action == BackNavigation.Action.GO_BACK) view.goBack();
        else moveTaskToBack(true);
    }

    private static boolean memberApp() {
        return !"/codi".equals(BuildConfig.ENTRY_PATH);
    }

    private String codiOrigin() {
        return CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
    }

    // BridgeActivity.load() also routes the launch intent here, so cold starts are covered.
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        SelfUpdate.opened(intent);
        openVoiceIfRequested(intent);
        openBriefingIfRequested(intent);
        openPhoneIfRequested(intent);
        openLoginIfRequested(intent);
    }

    // 크롬에서 로그인을 마치면 서버가 codi://login?code=… 로 돌려보낸다 → 그 코드로 앱 화면에 로그인 쿠키를 받는다.
    private void openLoginIfRequested(Intent intent) {
        if (intent == null || getBridge() == null) return;
        String url = AppLogin.exchangeUrl(intent.getDataString(), codiOrigin(), memberApp());
        if (url == null) return;
        WebView view = getBridge().getWebView();
        if (view != null) view.loadUrl(url);
        intent.setData(null);
        intent.setAction(Intent.ACTION_MAIN);
    }

    // 「코디 도우미」의 「코디에서 연결하기」·접근성을 켠 뒤 돌아오기(codi://phone) → 코디의 「내 폰 연결」 화면.
    // 이미 그 화면이면 새로 읽지 않고 앞으로만 가져온다(화면이 이어서 연결을 확인한다).
    private void openPhoneIfRequested(Intent intent) {
        if (intent == null || getBridge() == null || !HelperLink.isPhoneLink(intent.getDataString())) return;
        WebView view = getBridge().getWebView();
        String origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
        if (view != null && !HelperLink.onPhonePage(view.getUrl(), origin)) {
            CodiCallService.stop();
            view.loadUrl(HelperLink.phoneUrl(origin));
        }
        intent.setData(null);
        intent.setAction(Intent.ACTION_MAIN);
    }

    // 아침 알림을 누르면(codi://briefing) 코디 대화가 열리고 브리핑 카드가 보인다.
    private void openBriefingIfRequested(Intent intent) {
        if (intent == null || getBridge() == null || !MorningBrief.isLink(intent.getDataString())) return;
        WebView view = getBridge().getWebView();
        String origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
        // 페이지를 새로 열면 웹 화면의 통화 루프가 사라진다. 통화 알림도 함께 끝낸다.
        CodiCallService.stop();
        if (view != null) view.loadUrl(MorningBrief.briefingUrl(origin));
        intent.setData(null);
        intent.setAction(Intent.ACTION_MAIN);
    }

    // Home-screen widget tap or app shortcut (codi://voice), or the default digital assistant gesture (ACTION_ASSIST),
    // goes straight to the voice conversation on the build-time host.
    private void openVoiceIfRequested(Intent intent) {
        if (intent == null || getBridge() == null || !CodiWidgetLines.opensVoice(intent.getAction(), intent.getDataString())) return;
        WebView view = getBridge().getWebView();
        String origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
        CodiCallService.stop();
        if (view != null) view.loadUrl(CodiWidgetLines.voiceUrl(origin));
        intent.setData(null);
        intent.setAction(Intent.ACTION_MAIN);
    }

    // 코디 통화 중 떠 있는 코디: 앱이 보이면 숨기고, 다른 앱으로 가면 띄운다.
    @Override
    public void onStart() {
        super.onStart();
        CodiCallService.appVisible(true);
        TaskBubble.stop();
        FloatingCodi.appShown();
        HandsGuideWatch.stop();
    }

    @Override
    public void onStop() {
        super.onStop();
        CodiCallService.appVisible(false);
        // 휴대폰 작업이 다른 앱에서 돌아가면 그 화면 위에 코디가 하는 일·원장님 차례를 보인다.
        TaskBubble.watch(this);
        // 다른 앱을 보는 동안 떠 있는 코디: 누르고 말하면 그 화면에서 답을 본다(원장 2026-12-16).
        FloatingCodi.appHidden(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        syncSystemTextSize(getResources().getConfiguration());
        SelfUpdate.resumed(this);
    }

    @Override
    public void onDestroy() {
        SelfUpdate.destroyed(this);
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        syncSystemTextSize(configuration);
    }

    private void syncSystemTextSize(Configuration configuration) {
        if (getBridge() == null) return;
        WebView view = getBridge().getWebView();
        if (view != null) applySystemTextSize(view.getSettings(), configuration.fontScale);
    }

    static void applySystemTextSize(WebSettings settings, float fontScale) {
        // Modern Android WebView already computes this absolute value from Configuration.
        // Update only a stale value (e.g. after resuming an older WebView).
        int systemPercent = (int) (fontScale * 100);
        if (systemPercent > 0 && settings.getTextZoom() != systemPercent) {
            settings.setTextZoom(systemPercent);
        }
    }
}
