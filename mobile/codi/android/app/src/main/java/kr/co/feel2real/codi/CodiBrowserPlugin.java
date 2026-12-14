package kr.co.feel2real.codi;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.getcapacitor.Bridge;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONException;

/**
 * 코디 앱 안 브라우저(2026-12-14). 코디 대화 화면 위에 두 번째 WebView를 화면 가득 띄우고(맨 위 주소 줄·[닫기]), 대화 모델이 서버
 * {@code /ws/codi-browser} 중계(codi_browser_relay.js)를 거쳐 열기·읽기·누르기·쓰기·뒤로·화면 사진을 시킨다. 로그인은 사용자가 이 안에서
 * 직접 하고 쿠키는 CookieManager에 남는다. 페이지 읽기·누르기·쓰기는 assets/codi-browser.js를 넣어 한다(비밀번호 칸 값은 읽지도 쓰지도 않음).
 */
@CapacitorPlugin(name = "CodiBrowser")
public class CodiBrowserPlugin extends Plugin {
    private static final long LOAD_LIMIT_MS = 15000;
    private static final long SETTLE_MS = 800;
    private static final int SHOT_MAX_WIDTH = 1080;

    private final Handler main = new Handler(Looper.getMainLooper());
    private String origin;
    private String script;
    private FrameLayout layer;
    private WebView web;
    private TextView address;
    private boolean loading;

    @Override
    public void load() {
        origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
        try (InputStream in = getContext().getAssets().open("codi-browser.js")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            script = out.toString(StandardCharsets.UTF_8.name());
        } catch (IOException missing) {
            script = null;
        }
    }

    /** 우리 서버(코디) 화면에서 부른 것만 받는다. */
    private boolean trusted() {
        String location = getBridge().getWebView().getUrl();
        if (location == null || origin == null) return false;
        Uri uri = Uri.parse(location);
        return origin.equals(uri.getScheme() + "://" + uri.getAuthority());
    }

    @PluginMethod
    public void open(PluginCall call) {
        String url = call.getString("url", "");
        main.post(() -> {
            if (!trusted() || !BrowserScript.webUrl(url) || script == null) {
                call.reject("invalid_url");
                return;
            }
            show();
            loading = true;
            web.loadUrl(url);
            settle(call, System.currentTimeMillis() + LOAD_LIMIT_MS, () -> snapshot(call));
        });
    }

    @PluginMethod
    public void read(PluginCall call) {
        main.post(() -> {
            if (ready(call)) snapshot(call);
        });
    }

    @PluginMethod
    public void click(PluginCall call) {
        String ref = call.getString("ref", "");
        main.post(() -> {
            if (ready(call)) act(call, BrowserScript.call("click", ref));
        });
    }

    @PluginMethod
    public void type(PluginCall call) {
        String ref = call.getString("ref", "");
        String text = call.getString("text", "");
        main.post(() -> {
            if (ready(call)) act(call, BrowserScript.call("type", ref, text));
        });
    }

    @PluginMethod
    public void back(PluginCall call) {
        main.post(() -> {
            if (!ready(call)) return;
            if (web.canGoBack()) web.goBack();
            settle(call, System.currentTimeMillis() + LOAD_LIMIT_MS, () -> snapshot(call));
        });
    }

    @PluginMethod
    public void screenshot(PluginCall call) {
        main.post(() -> {
            if (!ready(call)) return;
            int width = web.getWidth(), height = web.getHeight();
            if (width <= 0 || height <= 0) {
                call.reject("no_image");
                return;
            }
            float scale = Math.min(1f, SHOT_MAX_WIDTH / (float) width);
            Bitmap bitmap = Bitmap.createBitmap(Math.round(width * scale), Math.round(height * scale), Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(bitmap);
            canvas.scale(scale, scale);
            web.draw(canvas);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out);
            bitmap.recycle();
            JSObject result = new JSObject();
            result.put("image", Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP));
            call.resolve(result);
        });
    }

    /** 뒤로 단추: 브라우저가 떠 있으면 그 안에서 뒤로, 더 갈 곳이 없으면 닫는다. 처리했으면 true. */
    public static boolean onBack(Bridge bridge) {
        if (bridge == null || bridge.getPlugin("CodiBrowser") == null) return false;
        CodiBrowserPlugin plugin = (CodiBrowserPlugin) bridge.getPlugin("CodiBrowser").getInstance();
        if (plugin.layer == null) return false;
        if (plugin.web.canGoBack()) plugin.web.goBack();
        else plugin.close();
        return true;
    }

    private boolean ready(PluginCall call) {
        if (!trusted()) {
            call.reject("untrusted");
            return false;
        }
        if (layer == null) {
            call.reject("browser_closed");
            return false;
        }
        return true;
    }

    /** 페이지 함수를 부르고(누르기·쓰기), 오류가 아니면 페이지가 가라앉은 뒤 새로 읽어 돌려준다. */
    private void act(PluginCall call, String expression) {
        web.evaluateJavascript(script + ";JSON.stringify(" + expression + ")", value -> {
            String error = errorOf(value);
            if (error != null) {
                call.reject(error);
                return;
            }
            main.postDelayed(() -> settle(call, System.currentTimeMillis() + LOAD_LIMIT_MS, () -> snapshot(call)), SETTLE_MS);
        });
    }

    /** 읽기 중이면 끝나기를(최대 deadline) 기다렸다가 next. */
    private void settle(PluginCall call, long deadline, Runnable next) {
        if (layer == null) {
            call.reject("browser_closed");
            return;
        }
        if (loading && System.currentTimeMillis() < deadline) {
            main.postDelayed(() -> settle(call, deadline, next), 200);
            return;
        }
        next.run();
    }

    private void snapshot(PluginCall call) {
        if (layer == null) {
            call.reject("browser_closed");
            return;
        }
        web.evaluateJavascript(script + ";JSON.stringify(window.__codiBrowser.snapshot())", value -> {
            try {
                JSObject page = new JSObject(unquote(value));
                if (loading) page.put("loading", true);
                call.resolve(page);
            } catch (JSONException | RuntimeException broken) {
                call.reject("read_failed");
            }
        });
    }

    /** evaluateJavascript는 결과 문자열을 JSON 글로 한 번 더 감싸 준다. 그 껍질을 벗긴다. */
    private static String unquote(String value) throws JSONException {
        if (value == null || "null".equals(value)) throw new JSONException("empty");
        return new org.json.JSONArray("[" + value + "]").getString(0);
    }

    private static String errorOf(String value) {
        try {
            return new JSObject(unquote(value)).optString("error", null);
        } catch (JSONException | RuntimeException broken) {
            return "script_failed";
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void show() {
        if (layer != null) return;
        ViewGroup root = getActivity().findViewById(android.R.id.content);
        layer = new FrameLayout(getContext());
        layer.setBackgroundColor(Color.WHITE);
        layer.setFitsSystemWindows(true);
        layer.setElevation(dp(16));
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(getContext());
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(4), dp(4), dp(4));
        address = new TextView(getContext());
        address.setSingleLine(true);
        address.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        address.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        address.setTextColor(Color.DKGRAY);
        bar.addView(address, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button close = new Button(getContext());
        close.setText("닫기");
        close.setOnClickListener(v -> close());
        bar.addView(close, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        web = new WebView(getContext());
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // http·https만 이 안에서 따라간다. 앱 열기(intent:·market: 등)는 따라가지 않는다.
                return !BrowserScript.webUrl(request.getUrl().toString());
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                loading = true;
                if (address != null) address.setText(url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                loading = false;
                if (address != null) address.setText(url);
                CookieManager.getInstance().flush();
            }
        });
        column.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        layer.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(layer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** 닫기: 브라우저 층을 걷고 WebView를 정리한다. 쿠키(로그인)는 남는다. */
    private void close() {
        if (layer == null) return;
        CookieManager.getInstance().flush();
        ((ViewGroup) layer.getParent()).removeView(layer);
        web.destroy();
        layer = null;
        web = null;
        address = null;
        loading = false;
    }

    @Override
    protected void handleOnDestroy() {
        main.post(this::close);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getContext().getResources().getDisplayMetrics()));
    }
}
