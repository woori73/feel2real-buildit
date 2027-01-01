package kr.co.feel2real.codi;

import android.annotation.SuppressLint;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebBackForwardList;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 코디 손의 전용 웹 화면(원장 2027-01-01). 휴대폰 화면에 띄우지 않고 보이지 않는 화면(가상 디스플레이)에서 웹 페이지를 열어, 원장님이 휴대폰을
 * 쓰는 동안에도 뒤에서 일한다. 휴대폰에 이미 있는 안드로이드 웹뷰를 쓰므로 앱이 커지지 않는다. 읽기·누르기·쓰기는 앱 안 브라우저와 같은
 * assets/codi-browser.js로 한다(비밀번호 칸은 비서가 읽지도 쓰지도 못함). 로그인은 「화면 이어받기」에서 사람이 하고 쿠키는 이 휴대폰에만 남는다.
 */
final class HandsWeb {
  static final int WIDTH = 824, HEIGHT = 1648, DPI = 320;
  static final String PREFIX = "web/";
  private static final long LOAD_LIMIT_MS = 15_000, SETTLE_MS = 700, CHANGE_MS = 2_500, QUIET_MS = 6_000, ANSWER_MS = 10_000, IDLE_MS = 30 * 60_000;

  private final Context context;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final Runnable idle = this::closeNow;
  private String script;
  private HandlerThread frames;
  private ImageReader reader;
  private VirtualDisplay display;
  private Presentation window;
  private FrameLayout pages;
  /** 맨 위 것이 지금 화면이다(사이트가 띄운 새 창 포함). */
  private final ArrayDeque<WebView> stack = new ArrayDeque<>();
  /** 비서가 눌러서 옮겨 간 길(어느 창에서 어디 → 어디). 웹뷰는 사람이 누르지 않은 이동을 기록에 남기지 않고 덮어쓸 때가 있다. */
  private record Hop(WebView page, String from, String to) {}

  private final ArrayDeque<Hop> trail = new ArrayDeque<>();
  private Image latest;
  private volatile boolean loading;
  /** 링크를 눌러 새 주소로 떠났지만 아직 답이 오지 않았다. */
  private volatile boolean leaving;
  /** 이 명령을 마쳐야 하는 시각. 서버는 20초까지만 기다린다. */
  private long limit;
  private String notice, loadError;
  /** 사이트가 묻는 창(confirm·prompt). 답할 때까지 페이지가 멈춰 있다. */
  private JsResult asking;
  private String question;

  HandsWeb(Context context) {
    this.context = context;
  }

  static boolean handles(String method) {
    return method != null && method.startsWith(PREFIX);
  }

  /** 명령 하나. 작업 스레드에서 부른다(메인 스레드 아님). */
  Object run(String method, JSONObject params) throws Exception {
    main.removeCallbacks(idle);
    limit = SystemClock.elapsedRealtime() + LOAD_LIMIT_MS + 1_000;
    try {
      switch (method.substring(PREFIX.length())) {
        case "open":
          return open(params.getString("url"));
        case "read":
          ready();
          return read();
        case "click":
          ready();
          return click(params.getString("ref"));
        case "type":
          ready();
          return type(params.getString("ref"), params.getString("text"), params.optBoolean("enter", false));
        case "back":
          ready();
          back();
          return read();
        case "screenshot":
          ready();
          return new JSONObject().put("image", image(75));
        case "frame":
          return frame();
        case "tap":
          ready();
          return tap(params.getInt("x"), params.getInt("y"));
        case "swipe":
          ready();
          return swipe(params.getInt("startX"), params.getInt("startY"), params.getInt("endX"), params.getInt("endY"));
        case "text":
          ready();
          return HandsScript.insert(HandsWire.inputText(params), params.optBoolean("enter", false), this::eval);
        case "choose":
          ready();
          return pageCall(BrowserScript.call("type", params.getString("ref"), params.getString("text")), false);
        case "close":
          onMain(() -> { closeNow(); return null; });
          return "ok";
        default:
          throw new IllegalArgumentException("unknown_method " + method);
      }
    } finally {
      main.postDelayed(idle, IDLE_MS);
    }
  }

  private Object open(String url) throws Exception {
    if (!BrowserScript.webUrl(url)) throw new IllegalArgumentException("invalid_url");
    onMain(() -> {
      show();
      answer(false);
      while (stack.size() > 1) drop(stack.peek());
      loadError = null;
      loading = true;
      stack.peek().loadUrl(url);
      return null;
    });
    settle(null);
    return read();
  }

  private void ready() throws Exception {
    if (!Boolean.TRUE.equals(onMain(() -> window != null))) throw new IllegalStateException("browser_closed");
  }

  /**
   * 페이지가 열리고 글이 더 바뀌지 않을 때까지 기다린다. 묻는 창이 뜨면 바로 멈춘다. 지도처럼 열린 뒤에 내용을 채우는 사이트는 빈 화면이나 누르기
   * 전 화면을 돌려주지 않게, 글이 생기고(최대 6초) before와 달라질 때까지(최대 2.5초) 더 본다.
   */
  private void settle(String before) throws Exception {
    Thread.sleep(SETTLE_MS);
    long start = SystemClock.elapsedRealtime(), left = start;
    String last = null;
    while (question() == null && SystemClock.elapsedRealtime() < limit) {
      String now = loading ? "" : mark();
      // 떠났는데 아직 누르기 전 화면이면 사이트의 답을 더 기다린다. 주소만 바뀌는 사이트는 화면이 달라진 것으로 안다.
      boolean away = leaving && (now.isEmpty() || now.equals(before)) && SystemClock.elapsedRealtime() - left < ANSWER_MS;
      if (loading || away) {
        start = SystemClock.elapsedRealtime();
      } else {
        long waited = SystemClock.elapsedRealtime() - start;
        if (HandsScript.settled(before, last, now, waited, CHANGE_MS, QUIET_MS)) break;
        last = now;
      }
      Thread.sleep(300);
    }
    leaving = false;
  }

  /** 지금 화면의 표시. 옮겨 가는 중이라 답이 없으면 빈 글. */
  private String mark() throws Exception {
    try {
      return question() != null ? "" : String.valueOf(eval(script() + ";" + BrowserScript.call("mark"), 1_500));
    } catch (JSONException | IllegalStateException moving) {
      return "";
    }
  }

  private String question() throws Exception {
    return onMain(() -> asking == null ? null : question);
  }

  private JSONObject read() throws Exception {
    String asked = question();
    if (asked != null) {
      String at = onMain(() -> stack.peek().getUrl());
      return HandsScript.question(at == null ? "" : at, asked);
    }
    JSONObject page = new JSONObject(eval(script() + ";JSON.stringify(window.__codiBrowser.snapshot())"));
    return onMain(() -> {
      if (loading) page.put("loading", true);
      String said = notice == null ? loadError : notice;
      if (said != null) page.put("notice", said);
      notice = null;
      return page;
    });
  }

  private Object click(String ref) throws Exception {
    if (HandsScript.YES.equals(ref) || HandsScript.NO.equals(ref)) {
      if (question() == null) throw new IllegalStateException("unknown_ref");
      Hop from = here();
      onMain(() -> { answer(HandsScript.YES.equals(ref)); return null; });
      settle(null);
      went(from);
      return read();
    }
    Hop from = here();
    Object page = pageCall(BrowserScript.call("click", ref), true);
    went(from);
    return page;
  }

  /** 글을 넣고 정말 들어갔는지 본다. 누르면 다른 검색 화면이 열리는 칸이면 눌러서 나온 진짜 칸에 넣는다. enter면 그 칸에서 검색을 실행한다. */
  private Object type(String ref, String text, boolean enter) throws Exception {
    Hop from = here();
    Object typed = pageCall(BrowserScript.call("type", ref, text), true);
    if (question() != null || (text.isEmpty() && !enter)) return typed;
    boolean in = ok(BrowserScript.call("landed", ref, text));
    if (!in && question() == null) {
      String before = mark();
      eval(script() + ";JSON.stringify(" + BrowserScript.call("click", ref) + ")");
      settle(before);
      in = ok(BrowserScript.call("typeHere", text));
      settle(null);
    }
    boolean entered = false;
    if (in && enter && question() == null) {
      String before = mark();
      entered = ok(BrowserScript.call("enter"));
      settle(before);
    }
    went(from);
    JSONObject page = read();
    if (!in) page.put("notice", "이 칸에 글이 들어가지 않았어요. 화면을 다시 읽고 글을 넣을 칸을 골라 주세요.");
    if (entered) page.put("entered", true);
    return page;
  }

  private boolean ok(String expression) throws Exception {
    if (question() != null) return false;
    String result = eval(script() + ";JSON.stringify(" + expression + ")");
    return result != null && new JSONObject(result).optBoolean("ok", false);
  }

  private Object pageCall(String expression, boolean thenRead) throws Exception {
    if (question() != null) return read();
    String before = expression.contains(".click(") ? mark() : null;
    // 누른 순간 묻는 창(confirm)이 뜨면 답할 때까지 결과가 오지 않는다 → 그 창을 돌려준다.
    String result = eval(script() + ";JSON.stringify(" + expression + ")");
    if (result != null) {
      String error = new JSONObject(result).optString("error", "");
      if (!error.isEmpty()) throw new IllegalStateException(error);
    }
    if (!thenRead) return "ok";
    settle(before);
    return read();
  }

  // ---------- 사람이 직접(화면 이어받기) ----------

  private JSONObject frame() throws Exception {
    JSONObject out = new JSONObject().put("width", WIDTH).put("height", HEIGHT);
    if (!Boolean.TRUE.equals(onMain(() -> window != null))) return out.put("state", "closed");
    String asked = question(), url = onMain(() -> stack.peek().getUrl());
    if (asked != null) out.put("question", asked);
    return out.put("state", "on").put("url", BrowserScript.place(url)).put("loading", loading).put("image", image(60));
  }

  private Object tap(int x, int y) throws Exception {
    if (question() != null) return "question";
    // 고르는 칸(select)은 휴대폰 창을 띄울 수 없는 화면이라 고를 항목을 돌려주어 이어받기 화면이 보여 준다.
    float scale = DPI / 160f;
    String hit = eval(script() + ";JSON.stringify(window.__codiBrowser.choicesAt(" + x / scale + "," + y / scale + "))");
    if (hit != null) {
      JSONObject choices = new JSONObject(hit);
      if (choices.has("options")) return choices;
    }
    long down = SystemClock.uptimeMillis();
    touch(down, 0, MotionEvent.ACTION_DOWN, x, y);
    touch(down, 60, MotionEvent.ACTION_UP, x, y);
    return "ok";
  }

  private Object swipe(int x1, int y1, int x2, int y2) throws Exception {
    long down = SystemClock.uptimeMillis();
    touch(down, 0, MotionEvent.ACTION_DOWN, x1, y1);
    for (int i = 1; i <= 10; i++) {
      Thread.sleep(16);
      touch(down, 16L * i, MotionEvent.ACTION_MOVE, x1 + (x2 - x1) * i / 10, y1 + (y2 - y1) * i / 10);
    }
    touch(down, 180, MotionEvent.ACTION_UP, x2, y2);
    return "ok";
  }

  private void touch(long down, long after, int action, int x, int y) throws Exception {
    onMain(() -> {
      MotionEvent event = MotionEvent.obtain(down, down + after, action, x, y, 0);
      event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
      window.getWindow().getDecorView().dispatchTouchEvent(event);
      event.recycle();
      return null;
    });
  }

  // ---------- 보이지 않는 화면 ----------

  private void show() {
    if (window != null) return;
    frames = new HandlerThread("codi-web-frames");
    frames.start();
    reader = ImageReader.newInstance(WIDTH, HEIGHT, PixelFormat.RGBA_8888, 3);
    // 새 그림이 올 때마다 마지막 것만 쥔다. 비우지 않으면 화면이 옛 그림에서 멈춘다.
    reader.setOnImageAvailableListener(from -> {
      synchronized (HandsWeb.this) {
        Image next;
        try {
          next = from.acquireLatestImage();
        } catch (IllegalStateException closed) {
          return;
        }
        if (next == null) return;
        if (latest != null) latest.close();
        latest = next;
      }
    }, new Handler(frames.getLooper()));
    DisplayManager displays = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
    display = displays.createVirtualDisplay("codi-web", WIDTH, HEIGHT, DPI, reader.getSurface(),
        DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY);
    window = new Presentation(context, display.getDisplay());
    // 자판이 휴대폰 화면에 올라오거나 원장님이 쓰던 입력칸의 커서를 빼앗지 않게 한다.
    window.getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);
    pages = new FrameLayout(window.getContext());
    pages.setBackgroundColor(Color.WHITE);
    window.setContentView(pages, new ViewGroup.LayoutParams(WIDTH, HEIGHT));
    push();
    try {
      window.show();
    } catch (RuntimeException refused) {
      closeNow();
      throw new IllegalStateException("web_display_refused");
    }
  }

  private WebView push() {
    WebView page = page();
    stack.push(page);
    pages.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    return page;
  }

  private void drop(WebView page) {
    if (stack.size() < 2 || !stack.remove(page)) return;
    pages.removeView(page);
    main.postDelayed(page::destroy, 3000);
    loading = false;
  }

  /**
   * 한 쪽 뒤로. 웹뷰의 goBack·goBackOrForward는 사람이 누르지 않고 지나간 페이지 앞에서 움직이지 않는다(2027-01-01 안드로이드 15 확인).
   * 그래서 페이지의 history.back()으로 가고, 그래도 그대로면 앞 페이지 주소를 바로 연다.
   */
  private void back() throws Exception {
    String from = mark(), at = onMain(() -> { answer(false); return String.valueOf(stack.peek().getUrl()); });
    boolean[] kept = new boolean[1];
    String target = onMain(() -> previous(kept));
    if (target == null) {
      onMain(() -> { drop(stack.peek()); return null; });
      settle(null);
      return;
    }
    if (kept[0]) {
      eval("history.back();'ok'");
      settle(from);
      if (!at.equals(onMain(() -> stack.peek().getUrl()))) return;
    }
    eval("location.replace(" + BrowserScript.quote(target) + ");'ok'");
    settle(from);
  }

  /** 바로 앞 페이지 주소(없으면 null). kept[0]은 웹뷰 기록에도 그 페이지가 바로 앞에 있는지. */
  private String previous(boolean[] kept) {
    WebView page = stack.peek();
    WebBackForwardList list = page.copyBackForwardList();
    String before = list.getCurrentIndex() > 0 ? list.getItemAtIndex(list.getCurrentIndex() - 1).getUrl() : null;
    Hop last = trail.peek();
    String target = before;
    if (last != null && last.page() == page && last.to().equals(page.getUrl())) {
      trail.pop();
      target = last.from();
    }
    kept[0] = target != null && target.equals(before);
    return target;
  }

  /** 시험이 실패했을 때 볼 방문 기록. */
  String history() throws Exception {
    return onMain(() -> {
      StringBuilder out = new StringBuilder("창 " + stack.size());
      if (stack.isEmpty()) return out.toString();
      WebBackForwardList kept = stack.peek().copyBackForwardList();
      for (int i = 0; i < kept.getSize(); i++) out.append(i == kept.getCurrentIndex() ? " *" : " ").append(kept.getItemAtIndex(i).getUrl());
      for (Hop hop : trail) out.append(" | ").append(hop.from()).append(" → ").append(hop.to());
      return out.append(" | 지금 ").append(stack.peek().getUrl()).append(" loading=").append(loading).append(" leaving=").append(leaving).toString();
    });
  }

  private Hop here() throws Exception {
    return onMain(() -> new Hop(stack.peek(), String.valueOf(stack.peek().getUrl()), ""));
  }

  /** 비서가 누른 뒤 같은 창의 주소가 바뀌었으면 길에 남긴다. */
  private void went(Hop from) throws Exception {
    onMain(() -> {
      WebView page = stack.peek();
      String now = page == null ? null : page.getUrl();
      if (page == from.page() && now != null && !now.equals(from.from()) && BrowserScript.webUrl(from.from())) trail.push(new Hop(page, from.from(), now));
      while (trail.size() > 50) trail.removeLast();
      return null;
    });
  }

  private void answer(boolean yes) {
    JsResult held = asking;
    asking = null;
    question = null;
    if (held == null) return;
    if (yes) held.confirm();
    else held.cancel();
  }

  void close() {
    main.removeCallbacks(idle);
    main.post(this::closeNow);
  }

  private void closeNow() {
    answer(false);
    CookieManager.getInstance().flush();
    if (pages != null) pages.removeAllViews();
    while (!stack.isEmpty()) stack.pop().destroy();
    if (window != null) window.dismiss();
    if (display != null) display.release();
    synchronized (this) {
      if (latest != null) latest.close();
      latest = null;
      if (reader != null) reader.close();
      reader = null;
    }
    if (frames != null) frames.quitSafely();
    window = null;
    display = null;
    pages = null;
    frames = null;
    loading = false;
    trail.clear();
  }

  private String image(int quality) throws Exception {
    for (int waited = 0; ; waited += 100) {
      synchronized (this) {
        if (latest != null) {
          Image.Plane plane = latest.getPlanes()[0];
          int row = plane.getRowStride() / plane.getPixelStride();
          Bitmap all = Bitmap.createBitmap(row, HEIGHT, Bitmap.Config.ARGB_8888);
          plane.getBuffer().rewind();
          all.copyPixelsFromBuffer(plane.getBuffer());
          Bitmap view = row == WIDTH ? all : Bitmap.createBitmap(all, 0, 0, WIDTH, HEIGHT);
          return HandsTake.jpeg(view, quality);
        }
      }
      if (waited >= 3000) throw new IllegalStateException("no_image");
      Thread.sleep(100);
    }
  }

  @SuppressLint("SetJavaScriptEnabled")
  private WebView page() {
    WebView page = new WebView(window.getContext());
    WebSettings settings = page.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setUseWideViewPort(true);
    settings.setLoadWithOverviewMode(true);
    // 휴대폰의 큰 글자 설정이 여기까지 오면 글자가 겹쳐 비서도 사진을 읽기 어렵다. 이어받기 화면은 사람이 키워 본다.
    settings.setTextZoom(100);
    settings.setSupportMultipleWindows(true);
    settings.setJavaScriptCanOpenWindowsAutomatically(true);
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(false);
    CookieManager.getInstance().setAcceptCookie(true);
    CookieManager.getInstance().setAcceptThirdPartyCookies(page, true);
    page.setWebViewClient(new WebViewClient() {
      @Override
      public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        if (BrowserScript.webUrl(request.getUrl().toString())) {
          if (request.isForMainFrame() && view == stack.peek()) leaving = true;
          return false;
        }
        // 원장님 화면을 가로채지 않게 다른 앱은 열지 않는다.
        if (request.isForMainFrame()) notice = "이 사이트가 휴대폰의 다른 앱을 열려고 했어요. 여기서는 열지 않았어요.";
        return true;
      }

      @Override
      public void onPageStarted(WebView view, String url, Bitmap favicon) {
        if (view != stack.peek()) return;
        leaving = false;
        loading = true;
      }

      @Override
      public void onPageFinished(WebView view, String url) {
        CookieManager.getInstance().flush();
        if (view != stack.peek()) return;
        leaving = false;
        loading = false;
      }

      @Override
      public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
        if (request.isForMainFrame()) loadError = "페이지를 열지 못했어요: " + error.getDescription();
      }

      /** 웹 화면만 죽었을 때 코디 손까지 함께 죽지 않게 한다. */
      @Override
      public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
        main.post(HandsWeb.this::closeNow);
        return true;
      }
    });
    page.setWebChromeClient(new WebChromeClient() {
      @Override
      public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
        notice = message;
        result.confirm();
        return true;
      }

      @Override
      public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
        return ask(message, result);
      }

      @Override
      public boolean onJsPrompt(WebView view, String url, String message, String value, JsPromptResult result) {
        return ask(message, result);
      }

      @Override
      public boolean onJsBeforeUnload(WebView view, String url, String message, JsResult result) {
        return ask(message == null || message.isEmpty() ? "이 페이지를 나갈까요? 쓰던 글이 사라질 수 있어요." : message, result);
      }

      @Override
      public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, Message message) {
        ((WebView.WebViewTransport) message.obj).setWebView(push());
        message.sendToTarget();
        return true;
      }

      @Override
      public void onCloseWindow(WebView closed) {
        drop(closed);
      }

      @Override
      public boolean onShowFileChooser(WebView view, ValueCallback<android.net.Uri[]> files, FileChooserParams params) {
        notice = "파일 올리기는 이 화면에서 할 수 없어요.";
        files.onReceiveValue(null);
        return true;
      }
    });
    return page;
  }

  private boolean ask(String message, JsResult result) {
    answer(false);
    asking = result;
    question = message == null ? "" : message;
    return true;
  }

  // ---------- 도우미 ----------

  private String script() throws IOException {
    if (script == null) {
      try (InputStream in = context.getAssets().open("codi-browser.js")) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        script = out.toString(StandardCharsets.UTF_8.name());
      }
    }
    return script;
  }

  /** 페이지에서 글(JSON 문자열)을 돌려주는 식 하나. 묻는 창이 떠서 멈추면 null. */
  private String eval(String expression) throws Exception {
    return eval(expression, LOAD_LIMIT_MS);
  }

  private String eval(String expression, long wait) throws Exception {
    AtomicReference<String> value = new AtomicReference<>();
    CountDownLatch done = new CountDownLatch(1);
    onMain(() -> {
      if (stack.isEmpty()) throw new IllegalStateException("browser_closed");
      stack.peek().evaluateJavascript(expression, result -> {
        value.set(result);
        done.countDown();
      });
      return null;
    });
    long until = SystemClock.elapsedRealtime() + wait;
    while (!done.await(150, TimeUnit.MILLISECONDS)) {
      if (question() != null) return null;
      if (SystemClock.elapsedRealtime() > until) throw new IllegalStateException("page_no_answer");
    }
    return HandsScript.unquote(value.get());
  }

  private interface Step<T> {
    T run() throws Exception;
  }

  private <T> T onMain(Step<T> step) throws Exception {
    AtomicReference<T> value = new AtomicReference<>();
    AtomicReference<Exception> failed = new AtomicReference<>();
    CountDownLatch done = new CountDownLatch(1);
    main.post(() -> {
      try {
        value.set(step.run());
      } catch (Exception problem) {
        failed.set(problem);
      } finally {
        done.countDown();
      }
    });
    if (!done.await(20, TimeUnit.SECONDS)) throw new IllegalStateException("web_busy");
    if (failed.get() != null) throw failed.get();
    return value.get();
  }
}
