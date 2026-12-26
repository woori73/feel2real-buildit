package kr.co.feel2real.codi;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.text.TextUtils;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.webkit.CookieManager;
import android.webkit.JsResult;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.getcapacitor.Bridge;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import org.json.JSONException;

/**
 * 코디 앱 안 브라우저(2026-12-14). 코디 대화 화면 위쪽에 두 번째 WebView를 띄우고(맨 위 주소 줄·[다 했어요]·[크게]·[‹ 뒤로]), 아래에는
 * 대화와 승인 카드가 그대로 보이게 한다(2026-12-25 민원·신청을 함께 하기). 새 창(본인인증)은 그 위에 겹쳐 띄운다. 대화 모델이 서버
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
    private FrameLayout pages;
    private WebView web;
    /** 사이트가 띄운 새 창(본인인증 등). 맨 위 것이 지금 화면이다. */
    private final ArrayDeque<WebView> windows = new ArrayDeque<>();
    private ActivityResultLauncher<Intent> filePicker;
    private ValueCallback<Uri[]> pickedFiles;
    private String notice;
    private long touchedAt;
    private boolean full;
    /** 화면 자판이 가린 높이. 0이면 자판이 없다. */
    private int keyboard;
    private final ViewTreeObserver.OnGlobalFocusChangeListener refocused = (before, now) -> fit();
    private final View.OnLayoutChangeListener resized = (v, l, t, r, b, ol, ot, or, ob) -> { if (b - t != ob - ot) main.post(this::fit); };
    private TextView address;
    /** 정해진 순서로 함께 채울 때 아래에 보이는 「지금 할 일」 줄과 단추, 그때 감추는 위 단추들. */
    private LinearLayout guide;
    private TextView guideText;
    private Button guideNext;
    private Button done;
    private Button size;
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
        filePicker = getBridge().registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (pickedFiles != null)
                pickedFiles.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.getResultCode(), result.getData()));
            pickedFiles = null;
        });
    }

    /** 지금 보이는 창: 새 창이 있으면 그것, 없으면 처음 창. */
    private WebView active() {
        return windows.isEmpty() ? web : windows.peek();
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
            closeWindows();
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
            if (ready(call)) act(call, BrowserScript.call("click", ref), Boolean.TRUE.equals(call.getBoolean("quick")));
        });
    }

    @PluginMethod
    public void type(PluginCall call) {
        String ref = call.getString("ref", "");
        String text = call.getString("text", "");
        main.post(() -> {
            if (ready(call)) act(call, BrowserScript.call("type", ref, text), Boolean.TRUE.equals(call.getBoolean("quick")));
        });
    }

    @PluginMethod
    public void back(PluginCall call) {
        main.post(() -> {
            if (!ready(call)) return;
            goBack();
            settle(call, System.currentTimeMillis() + LOAD_LIMIT_MS, () -> snapshot(call));
        });
    }

    /**
     * 함께 채우는 동안 화면을 가득 쓰고 맨 아래에 「지금 할 일」(text)과 단추 하나(action, 비면 감춤)를 보인다. ref를 주면 그 칸으로 옮겨
     * 테두리를 둘러 준다. 단추를 누르면 guideNext를, 「막혔어요」를 누르면
     * guideHelp를 알린다. text가 비면 줄을 걷고 아래에 대화가 보이게 나눈다. AI를 부르지 않는다(원장 지시 2026-12-27).
     */
    @PluginMethod
    public void guide(PluginCall call) {
        String text = call.getString("text", ""), action = call.getString("action", ""), ref = call.getString("ref", "");
        main.post(() -> {
            if (!ready(call)) return;
            boolean guiding = !text.isEmpty();
            done.setVisibility(guiding ? View.GONE : View.VISIBLE);
            size.setVisibility(guiding ? View.GONE : View.VISIBLE);
            guideText.setText(text);
            guideNext.setText(action);
            guideNext.setEnabled(true);
            guideNext.setVisibility(action.isEmpty() ? View.GONE : View.VISIBLE);
            guide.setTag(guiding ? text : null);
            if (full != guiding) resize(guiding);
            fit();
            if (!ref.isEmpty()) active().evaluateJavascript(script + ";" + BrowserScript.call("show", ref), null);
            call.resolve();
        });
    }

    /** 브라우저를 닫고 앱 화면으로 돌아간다. */
    @PluginMethod
    public void finish(PluginCall call) {
        main.post(() -> {
            if (!trusted()) {
                call.reject("untrusted");
                return;
            }
            close();
            call.resolve();
        });
    }

    @PluginMethod
    public void screenshot(PluginCall call) {
        main.post(() -> {
            if (!ready(call)) return;
            WebView page = active();
            int width = page.getWidth(), height = page.getHeight();
            if (width <= 0 || height <= 0) {
                call.reject("no_image");
                return;
            }
            float scale = Math.min(1f, SHOT_MAX_WIDTH / (float) width);
            Bitmap bitmap = Bitmap.createBitmap(Math.round(width * scale), Math.round(height * scale), Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(bitmap);
            canvas.scale(scale, scale);
            page.draw(canvas);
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
        if (!plugin.goBack()) plugin.close();
        return true;
    }

    /** 뒤로: 그 창에서 뒤로, 새 창에서 더 갈 곳이 없으면 그 창을 닫는다. 처음 창에서 더 갈 곳이 없으면 false. */
    private boolean goBack() {
        WebView page = active();
        if (page.canGoBack()) page.goBack();
        else if (!windows.isEmpty()) closeWindow(page);
        else return false;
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

    /** 페이지 함수를 부르고(누르기·쓰기), 오류가 아니면 페이지가 가라앉은 뒤 새로 읽어 돌려준다. quick이면 읽지 않고 바로 다음 칸으로 간다. */
    private void act(PluginCall call, String expression, boolean quick) {
        active().evaluateJavascript(script + ";JSON.stringify(" + expression + ")", value -> {
            String error = errorOf(value);
            if (error != null) {
                call.reject(error);
                return;
            }
            if (quick) {
                call.resolve(new JSObject());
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
        active().evaluateJavascript(script + ";JSON.stringify(window.__codiBrowser.snapshot())", value -> {
            try {
                JSObject page = new JSObject(unquote(value));
                if (loading) page.put("loading", true);
                if (notice != null) page.put("notice", notice);
                notice = null;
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

    private void show() {
        if (layer != null) return;
        ViewGroup root = getActivity().findViewById(android.R.id.content);
        layer = new FrameLayout(getContext());
        layer.setBackgroundColor(Color.WHITE);
        // 위쪽 상태 표시줄만큼만 띄운다. 자판 높이는 빈칸으로 넣지 않고 창 높이를 줄이는 데 쓴다(fit).
        ViewCompat.setOnApplyWindowInsetsListener(layer, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, full ? bars.bottom : 0);
            keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            main.post(this::fit);
            return insets;
        });
        layer.setElevation(dp(16));
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(getContext());
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(4), dp(4), dp(4));
        // 웹 화면이 대화 위쪽을 덮으므로 대화로 돌아가는 단추를 맨 왼쪽에 둔다(원장 2026-12-27).
        bar.addView(button("‹ 뒤로", v -> close()));
        address = new TextView(getContext());
        address.setSingleLine(true);
        address.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        address.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        address.setTextColor(Color.DKGRAY);
        bar.addView(address, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        full = false;
        // 본인인증처럼 사용자가 직접 한 뒤 한 번 누르면 코디가 지금 화면을 읽고 이어 한다.
        done = button("다 했어요", v -> { resize(false); notifyListeners("userDone", new JSObject()); });
        bar.addView(done);
        size = button("크게", null);
        size.setOnClickListener(v -> { resize(!full); size.setText(full ? "나눠 보기" : "크게"); });
        bar.addView(size);
        column.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        CookieManager.getInstance().setAcceptCookie(true);
        pages = new FrameLayout(getContext());
        web = page();
        pages.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        column.addView(pages, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        column.addView(guideBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        layer.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(layer, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            BrowserScript.panelHeight(root.getHeight(), false, 0, false, false)));
        root.addOnLayoutChangeListener(resized);
        root.getViewTreeObserver().addOnGlobalFocusChangeListener(refocused);
        ViewCompat.requestApplyInsets(layer);
    }

    private View guideBar() {
        guide = new LinearLayout(getContext());
        guide.setOrientation(LinearLayout.VERTICAL);
        guide.setBackgroundColor(Color.rgb(0x1F, 0x4F, 0x75));
        guide.setPadding(dp(16), dp(12), dp(16), dp(12));
        guideText = new TextView(getContext());
        guideText.setTextColor(Color.WHITE);
        guideText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        guide.addView(guideText);
        guideNext = button("", v -> { guideNext.setEnabled(false); notifyListeners("guideNext", new JSObject()); });
        guideNext.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        guide.addView(guideNext, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Button help = button("막혔어요. 코디에게 물어보기", v -> notifyListeners("guideHelp", new JSObject()));
        help.setBackgroundColor(Color.TRANSPARENT);
        help.setTextColor(Color.WHITE);
        guide.addView(help, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        guide.setVisibility(View.GONE);
        return guide;
    }

    private Button button(String text, View.OnClickListener pressed) {
        Button button = new Button(getContext());
        button.setText(text);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setOnClickListener(pressed);
        button.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return button;
    }

    /** 브라우저를 화면 가득(글을 넣을 때) 또는 위쪽만(대화를 볼 때) 차지하게 한다. */
    private void resize(boolean whole) {
        if (layer == null) return;
        full = whole;
        ViewCompat.requestApplyInsets(layer);
        fit();
    }

    /** 자판이 올라오면 지금 글을 쓰는 쪽(대화 또는 웹 페이지)이 보이게 창 높이를 맞춘다. */
    private void fit() {
        if (layer == null || !(layer.getParent() instanceof ViewGroup)) return;
        // 글을 쓰는 동안에는 「지금 할 일」 줄을 감춰 칸이 보이는 자리를 넓힌다.
        guide.setVisibility(guide.getTag() != null && keyboard == 0 ? View.VISIBLE : View.GONE);
        ViewGroup area = (ViewGroup) layer.getParent();
        int[] at = new int[2];
        area.getLocationInWindow(at);
        int covered = BrowserScript.keyboardOver(area.getRootView().getHeight(), at[1] + area.getHeight(), keyboard);
        int height = BrowserScript.panelHeight(area.getHeight(), keyboard > 0, covered, full, getBridge().getWebView().hasFocus());
        ViewGroup.LayoutParams params = layer.getLayoutParams();
        if (params.height == height) return;
        params.height = height;
        layer.setLayoutParams(params);
    }

    /** 웹 페이지 창 하나. 처음 창과 새 창이 같은 설정을 쓴다. */
    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    private WebView page() {
        WebView page = new WebView(getContext());
        WebSettings settings = page.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        // 폭을 휴대폰에 맞춘다(기본값): PC용 폭으로 줄여 보이지 않게 한다. 작은 글은 두 손가락으로 키운다.
        settings.setUseWideViewPort(false);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(page, true);
        page.setOnTouchListener((v, event) -> {
            touchedAt = System.currentTimeMillis();
            return false;
        });
        page.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (BrowserScript.webUrl(url)) return false;
                if (request.isForMainFrame() && BrowserScript.appUrl(url, System.currentTimeMillis() - touchedAt)) openApp(view, url);
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (view != active()) return;
                loading = true;
                if (address != null) address.setText(BrowserScript.place(url));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                CookieManager.getInstance().flush();
                if (view != active()) return;
                loading = false;
                if (address != null) address.setText(BrowserScript.place(url));
            }
        });
        page.setWebChromeClient(new WebChromeClient() {
            // 안내창(alert)은 사용자에게 잠깐 보여 주고 코디에게 글로 알린다. 묻는 창(confirm)은 사용자가 직접 고른다.
            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                notice = message;
                Toast.makeText(getContext(), message, Toast.LENGTH_LONG).show();
                result.confirm();
                return true;
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, Message resultMsg) {
                WebView opened = page();
                windows.push(opened);
                pages.addView(opened, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                ((WebView.WebViewTransport) resultMsg.obj).setWebView(opened);
                resultMsg.sendToTarget();
                return true;
            }

            @Override
            public void onCloseWindow(WebView window) {
                closeWindow(window);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> files, FileChooserParams params) {
                if (pickedFiles != null) pickedFiles.onReceiveValue(null);
                pickedFiles = files;
                try {
                    filePicker.launch(params.createIntent());
                } catch (ActivityNotFoundException none) {
                    pickedFiles = null;
                    return false;
                }
                return true;
            }
        });
        return page;
    }

    /** 새 창 하나를 닫고 그 아래 창을 다시 보인다. 처음 창은 닫지 않는다. */
    private void closeWindow(WebView window) {
        if (!windows.remove(window)) return;
        pages.removeView(window);
        // 스스로 닫힌 창은 방금 누른 결과를 아직 돌려주는 중일 수 있어 잠시 뒤에 정리한다.
        main.postDelayed(window::destroy, 3000);
        loading = false;
        if (address != null) address.setText(BrowserScript.place(active().getUrl()));
    }

    private void closeWindows() {
        while (!windows.isEmpty()) closeWindow(windows.peek());
    }

    /** 본인인증 앱 열기. 앱이 없으면 그 사이트가 준 대신 주소나 설치 화면을 연다. */
    private void openApp(WebView view, String url) {
        Intent intent;
        try {
            intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
        } catch (URISyntaxException malformed) {
            return;
        }
        // 웹이 고른 화면이 아니라, 웹에서 열어도 된다고 앱이 밝힌 화면만 연다.
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        intent.setComponent(null);
        intent.setSelector(null);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            getContext().startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException missing) {
            String fallback = intent.getStringExtra("browser_fallback_url");
            if (BrowserScript.webUrl(fallback)) view.loadUrl(fallback);
            else if (intent.getPackage() != null) store(intent.getPackage());
            else Toast.makeText(getContext(), "인증 앱을 열지 못했어요. 다른 인증 방법을 골라 주세요.", Toast.LENGTH_LONG).show();
        }
    }

    private void store(String app) {
        try {
            getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + app)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException none) {
            Toast.makeText(getContext(), "인증 앱이 없어요. 다른 인증 방법을 골라 주세요.", Toast.LENGTH_LONG).show();
        }
    }

    /** 닫기: 브라우저 층을 걷고 WebView를 정리한다. 쿠키(로그인)는 남는다. */
    private void close() {
        if (layer == null) return;
        CookieManager.getInstance().flush();
        closeWindows();
        ViewGroup root = (ViewGroup) layer.getParent();
        root.removeOnLayoutChangeListener(resized);
        root.getViewTreeObserver().removeOnGlobalFocusChangeListener(refocused);
        root.removeView(layer);
        web.destroy();
        layer = null;
        web = null;
        pages = null;
        notice = null;
        address = null;
        guide = null;
        loading = false;
        keyboard = 0;
        notifyListeners("closed", new JSObject());
    }

    @Override
    protected void handleOnDestroy() {
        main.post(this::close);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getContext().getResources().getDisplayMetrics()));
    }
}
