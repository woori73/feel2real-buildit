package kr.co.feel2real.codi;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (BuildConfig.PHONE_DEMO) registerPlugin(PhoneDemoPlugin.class);
        registerPlugin(CodiWidgetPlugin.class);
        registerPlugin(CodiContactsPlugin.class);
        registerPlugin(CodiKakaoSharePlugin.class);
        registerPlugin(CodiIntentsPlugin.class);
        registerPlugin(CodiSharePlugin.class);
        registerPlugin(CodiMorningPlugin.class);
        super.onCreate(savedInstanceState);
    }

    // BridgeActivity.load() also routes the launch intent here, so cold starts are covered.
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        openVoiceIfRequested(intent);
        openBriefingIfRequested(intent);
    }

    // 아침 알림을 누르면(codi://briefing) 코디 대화가 열리고 브리핑 카드가 보인다.
    private void openBriefingIfRequested(Intent intent) {
        if (intent == null || getBridge() == null || !MorningBrief.isLink(intent.getDataString())) return;
        WebView view = getBridge().getWebView();
        String origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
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
        if (view != null) view.loadUrl(CodiWidgetLines.voiceUrl(origin));
        intent.setData(null);
        intent.setAction(Intent.ACTION_MAIN);
    }

    @Override
    public void onResume() {
        super.onResume();
        syncSystemTextSize(getResources().getConfiguration());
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
